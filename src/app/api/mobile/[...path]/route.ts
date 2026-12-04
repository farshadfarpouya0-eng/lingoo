import { NextRequest, NextResponse } from "next/server";
import { randomBytes } from "node:crypto";
import { and, desc, eq, gt, inArray, lte, ne, or, sql } from "drizzle-orm";
import { db } from "@/db";
import {
  assessments, lessonPackages, lessons, lessonParticipants, reviews, teacherBlockedSlots,
  teacherProfiles, teacherWeeklySlots, users, messages, transactions, payouts, teacherDocuments,
} from "@/db/schema";
import { createSession, destroySession, getUser, hashPassword, verifyPassword } from "@/lib/auth";
import { hit, clientIp } from "@/lib/ratelimit";
import { getSignupConfig } from "@/lib/signup-config";
import { sendVerificationForNewUser } from "@/lib/auth-flows";
import { DEFAULT_TIME_ZONE, isValidTimeZone, buildSlots, isBookingLeadTimeOpen, nowMs } from "@/lib/time";
import { teacherQuery } from "@/lib/queries";
import {
  GOALS, getPlacementQuestions, gradePlacement, recommendTeachers,
  getLatestAssessment, getLatestCompletedAssessment, getTeachersByIds,
  rankTeachers, shortlistIds, selectedPlacementTutor, confirmPlacementTutor,
} from "@/lib/placement";
import { publicSlotInstants } from "@/lib/student-schedule";
import { getPricingConfig } from "@/lib/pricing-config";
import { PACKAGE_PLANS, quotePackage } from "@/lib/package-pricing";
import { purchaseLessonPackage } from "@/lib/package-service";
import { reserveLesson, changeLessonStatus } from "@/lib/lesson-service";
import { getIntegrationConfig } from "@/lib/integration-config";
import { demoPaymentsEnabled } from "@/lib/runtime-policy";
import { ledger, MIN_PAYOUT } from "@/lib/money";
import { encryptPayoutAccount, isEncryptedPayoutAccount } from "@/lib/payout-crypto";
import { isAccountSuspended } from "@/lib/account-status";
import { normalizeWeeklySlots } from "@/lib/timetable";
import { validateUploadedPrivateFile, TEACHER_VIDEO_FOLDER } from "@/lib/private-storage";

export const dynamic = "force-dynamic";
export const runtime = "nodejs";

type Ctx = { params: Promise<{ path: string[] }> };
const json = (data: unknown, status = 200) => NextResponse.json(data, { status, headers: { "Cache-Control": "no-store" } });
const emailPattern = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;
const safeUser = (u: Awaited<ReturnType<typeof getUser>>) => u ? ({
  id: u.id, name: u.name, email: u.email, role: u.role, avatar: u.avatar,
  nativeLang: u.nativeLang, level: u.level, balance: u.balance, timeZone: u.timeZone,
}) : null;
async function student() {
  const u = await getUser();
  if (!u) return { user: null, response: json({ error: "unauthorized" }, 401) };
  if (u.role !== "student") return { user: null, response: json({ error: "student_only" }, 403) };
  return { user: u, response: null };
}
function errorStatus(message: string) {
  if (message === "balance") return 402;
  if (message === "unauthorized" || message === "forbidden") return 401;
  if (message === "placement_required") return 409;
  if (message === "slot" || message === "credit" || message === "trial" || message.startsWith("group_")) return 409;
  return 400;
}

export async function GET(_req: NextRequest, { params }: Ctx) {
  const path = (await params).path || [];
  const key = path.join("/");
  if (key === "me") return json({ user: safeUser(await getUser()) });
  if (key === "teachers") {
    const rows = await teacherQuery()
      .where(and(eq(users.role, "teacher"), eq(teacherProfiles.active, true),
        or(eq(users.suspended, false), lte(users.suspendedUntil, new Date()))))
      .orderBy(desc(teacherProfiles.rating), desc(teacherProfiles.reviewsCount)).limit(60);
    return json({ teachers: rows });
  }
  if (path[0] === "teachers" && path.length === 2) {
    const id = Number(path[1]);
    if (!Number.isSafeInteger(id) || id < 1) return json({ error: "not_found" }, 404);
    const [teacher] = await teacherQuery().where(and(
      eq(users.role, "teacher"), eq(teacherProfiles.userId, id), eq(teacherProfiles.active, true),
      or(eq(users.suspended, false), lte(users.suspendedUntil, new Date())),
    )).limit(1);
    if (!teacher) return json({ error: "not_found" }, 404);
    const me = await getUser();
    const [weekly, blocked, booked, teacherReviews, credits, match, previous, groupLessons] = await Promise.all([
      db.select({ weekday: teacherWeeklySlots.weekday, startMinute: teacherWeeklySlots.startMinute, endMinute: teacherWeeklySlots.endMinute })
        .from(teacherWeeklySlots).where(eq(teacherWeeklySlots.teacherId, id)),
      db.select({ startAt: teacherBlockedSlots.startAt, endAt: teacherBlockedSlots.endAt }).from(teacherBlockedSlots)
        .where(and(eq(teacherBlockedSlots.teacherId, id), gt(teacherBlockedSlots.endAt, new Date()))),
      db.select({ startAt: lessons.startAt, duration: lessons.duration }).from(lessons).where(and(
        me ? or(eq(lessons.teacherId, id), eq(lessons.studentId, me.id)) : eq(lessons.teacherId, id),
        ne(lessons.status, "cancelled"), gt(lessons.startAt, new Date(nowMs() - 3600_000)),
      )),
      db.select({ rating: reviews.rating, comment: reviews.comment, name: users.name, avatar: users.avatar })
        .from(reviews).innerJoin(users, eq(users.id, reviews.studentId))
        .where(eq(reviews.teacherId, id)).orderBy(desc(reviews.createdAt)).limit(10),
      me?.role === "student" ? db.select({
        id: lessonPackages.id, duration: lessonPackages.duration,
        remainingLessons: lessonPackages.remainingLessons, unitPrice: lessonPackages.unitPrice,
      }).from(lessonPackages).where(and(
        eq(lessonPackages.studentId, me.id), eq(lessonPackages.teacherId, id), gt(lessonPackages.remainingLessons, 0),
      )) : Promise.resolve([]),
      me?.role === "student" ? getLatestCompletedAssessment(me.id) : Promise.resolve(null),
      me?.role === "student" ? db.select({ id: lessons.id }).from(lessons).where(and(eq(lessons.studentId, me.id), eq(lessons.teacherId, id), ne(lessons.status, "cancelled"))).limit(1) : Promise.resolve([]),
      db.select({ id: lessons.id, startAt: lessons.startAt, duration: lessons.duration, capacity: lessons.capacity }).from(lessons).where(and(
        eq(lessons.teacherId, id), eq(lessons.classType, "semi_private"), inArray(lessons.status, ["pending", "confirmed"]), gt(lessons.startAt, new Date()),
      )),
    ]);
    const avail = {
      ...teacher,
      weeklySlots: weekly.length ? weekly : null,
      blocked: [
        ...blocked.map(x => ({ start: x.startAt.getTime(), end: x.endAt.getTime() })),
        ...booked.map(x => ({ start: x.startAt.getTime(), end: x.startAt.getTime() + x.duration * 60_000 })),
      ],
    };
    const slots25 = publicSlotInstants(buildSlots("en", avail, new Set<number>(), 25));
    const slots50 = publicSlotInstants(buildSlots("en", avail, new Set<number>(), 50));
    const isChosen = !!me && selectedPlacementTutor(match) === id;
    const canBook = !!me && me.role === "student" && (match?.method !== "written" || isChosen || credits.length > 0);
    return json({
      teacher, slots25, slots50, reviews: teacherReviews, credits,
      canBook, requiresTeacherChoice: !!me && match?.method === "written" && !isChosen && !credits.length,
      studentTimeZone: me?.timeZone || null, serverNowMs: Date.now(),
      pricing: await getPricingConfig(),
    });
  }
  if (key === "assessment/questions") {
    const goal = _req.nextUrl.searchParams.get("goal") || "";
    return json({ goals: GOALS, questions: getPlacementQuestions(goal), goal });
  }
  if (key === "assessment") {
    const { user, response } = await student();
    if (response) return response;
    const latest = await getLatestAssessment(user!.id);
    if (latest?.status === "completed" && latest.level) {
      const ids = shortlistIds(latest);
      const teachers = await getTeachersByIds(ids);
      const ranked = rankTeachers(teachers, {
        level: latest.level as "A1" | "A2" | "B1" | "B2" | "C1",
        goal: latest.goal, audience: latest.audience, nativeLang: user!.nativeLang,
      });
      return json({ assessment: latest, teachers: ranked.map(r => ({
        ...teachers.find(t => t.id === r.id), matchReasons: r.reasons, score: r.score,
      })) });
    }
    return json({ assessment: latest, teachers: [] });
  }
  if (key === "packages") {
    const { user, response } = await student();
    if (response) return response;
    const [current, owned, pricing] = await Promise.all([
      getLatestAssessment(user!.id),
      db.select({
        id: lessonPackages.id, teacherId: lessonPackages.teacherId, teacherName: users.name, avatar: users.avatar,
        duration: lessonPackages.duration, totalLessons: lessonPackages.totalLessons,
        remainingLessons: lessonPackages.remainingLessons, unitPrice: lessonPackages.unitPrice,
        discountPercent: lessonPackages.discountPercent,
      }).from(lessonPackages).innerJoin(users, eq(users.id, lessonPackages.teacherId))
        .where(eq(lessonPackages.studentId, user!.id)).orderBy(desc(lessonPackages.createdAt)),
      getPricingConfig(),
    ]);
    const selectedId = current?.method === "written" && current.status === "completed" ? selectedPlacementTutor(current) : null;
    const [assignedTeacher] = selectedId ? await teacherQuery().where(and(
      eq(users.id, selectedId), eq(users.role, "teacher"), eq(teacherProfiles.active, true),
      or(eq(users.suspended, false), lte(users.suspendedUntil, new Date())),
    )).limit(1) : [];
    return json({
      balance: user!.balance, owned, currentAssessment: current,
      assignedTeacher: assignedTeacher ? { ...assignedTeacher, price: pricing.student50, price25: pricing.student25 } : null,
      plans: PACKAGE_PLANS, pricing,
      nextStep: current?.method === "written" && current.status === "completed" ? "choose_teacher" : "browse_teachers",
    });
  }
  if (key === "dashboard") {
    const current = await getUser();
    if (!current) return json({ error: "unauthorized" }, 401);
    if (current.role === "teacher") {
      const [profile] = await db.select().from(teacherProfiles).where(eq(teacherProfiles.userId, current.id)).limit(1);
      const [lessonRows, weeklySlots, blockedSlots, summary, teacherDocs] = await Promise.all([
        db.select({
          id: lessons.id, studentId: lessons.studentId, studentName: users.name, studentAvatar: users.avatar,
          startAt: lessons.startAt, duration: lessons.duration, status: lessons.status, price: lessons.price,
          topic: lessons.topic, trial: lessons.trial, classType: lessons.classType, platform: lessons.platform,
          teacherNotes: lessons.teacherNotes,
        }).from(lessons).innerJoin(users, eq(users.id, lessons.studentId))
          .where(eq(lessons.teacherId, current.id)).orderBy(desc(lessons.startAt)).limit(60),
        db.select({ weekday: teacherWeeklySlots.weekday, startMinute: teacherWeeklySlots.startMinute, endMinute: teacherWeeklySlots.endMinute })
          .from(teacherWeeklySlots).where(eq(teacherWeeklySlots.teacherId, current.id)),
        db.select({ id: teacherBlockedSlots.id, startAt: teacherBlockedSlots.startAt, endAt: teacherBlockedSlots.endAt, reason: teacherBlockedSlots.reason })
          .from(teacherBlockedSlots).where(and(eq(teacherBlockedSlots.teacherId, current.id), gt(teacherBlockedSlots.endAt, new Date())))
          .orderBy(desc(teacherBlockedSlots.startAt)).limit(60),
        db.select({
          completedLessons: sql<number>`count(*) filter (where ${lessons.status} = 'completed')::int`,
          students: sql<number>`count(distinct ${lessons.studentId})::int`,
          upcomingLessons: sql<number>`count(*) filter (where ${lessons.status} in ('pending','confirmed') and ${lessons.startAt} >= now())::int`,
        }).from(lessons).where(eq(lessons.teacherId, current.id)),
        db.select({
          id: teacherDocuments.id, documentType: teacherDocuments.documentType,
          status: teacherDocuments.status, optionalCredential: teacherDocuments.optionalCredential,
          createdAt: teacherDocuments.createdAt,
        }).from(teacherDocuments).where(eq(teacherDocuments.teacherId, current.id)).orderBy(desc(teacherDocuments.createdAt)).limit(50),
      ]);
      return json({ user: safeUser(current), teacher: profile || null, teacherDocs, lessons: lessonRows, weeklySlots, blockedSlots, summary: summary || { completedLessons: 0, students: 0, upcomingLessons: 0 } });
    }
    if (current.role !== "student") return json({ error: "forbidden" }, 403);
    const user = current;
    const groupSeatRows = await db.select({ lessonId: lessonParticipants.lessonId }).from(lessonParticipants)
      .where(and(eq(lessonParticipants.studentId, user.id), inArray(lessonParticipants.status, ["booked", "attended"])));
    const groupLessonIds = [...new Set(groupSeatRows.map(row => row.lessonId))];
    const lessonScope = groupLessonIds.length
      ? or(eq(lessons.studentId, user.id), inArray(lessons.id, groupLessonIds))
      : eq(lessons.studentId, user.id);
    const [packageRows, lessonRows, latest] = await Promise.all([
      db.select({
        id: lessonPackages.id, teacherId: lessonPackages.teacherId, teacherName: users.name,
        avatar: users.avatar, duration: lessonPackages.duration, totalLessons: lessonPackages.totalLessons,
        remainingLessons: lessonPackages.remainingLessons, unitPrice: lessonPackages.unitPrice,
      }).from(lessonPackages).innerJoin(users, eq(users.id, lessonPackages.teacherId))
        .where(eq(lessonPackages.studentId, user.id)).orderBy(desc(lessonPackages.createdAt)),
      db.select({
        id: lessons.id, teacherId: lessons.teacherId, teacherName: users.name, teacherAvatar: users.avatar,
        startAt: lessons.startAt, duration: lessons.duration, status: lessons.status, price: lessons.price,
        topic: lessons.topic, trial: lessons.trial, classType: lessons.classType,
      }).from(lessons).innerJoin(users, eq(users.id, lessons.teacherId))
        .where(lessonScope).orderBy(desc(lessons.startAt)).limit(50),
      getLatestAssessment(user.id),
    ]);
    return json({ user: safeUser(user), packages: packageRows, lessons: lessonRows, assessment: latest });
  }
  if (key === "messages") {
    const current = await getUser();
    if (!current || !["student", "teacher"].includes(current.role)) return json({ error: "unauthorized" }, 401);
    const rows = await db.select({
      id: messages.id, fromId: messages.fromId, toId: messages.toId,
      body: messages.body, createdAt: messages.createdAt,
    }).from(messages).where(or(eq(messages.fromId, current.id), eq(messages.toId, current.id)))
      .orderBy(desc(messages.createdAt)).limit(300);
    const contactsSet = new Set<number>();
    for (const row of rows) contactsSet.add(row.fromId === current.id ? row.toId : row.fromId);
    const lessonContacts = current.role === "teacher"
      ? await db.select({ id: lessons.studentId }).from(lessons).where(eq(lessons.teacherId, current.id)).orderBy(desc(lessons.startAt)).limit(60)
      : await db.select({ id: lessons.teacherId }).from(lessons).where(eq(lessons.studentId, current.id)).orderBy(desc(lessons.startAt)).limit(60);
    lessonContacts.forEach(row => contactsSet.add(row.id));
    const contacts = contactsSet.size ? await db.select({
      id: users.id, name: users.name, avatar: users.avatar, role: users.role,
    }).from(users).where(inArray(users.id, [...contactsSet])) : [];
    const selected = Number(_req.nextUrl.searchParams.get("with") || 0);
    const selectedId = contacts.some(c => c.id === selected) ? selected : (contacts[0]?.id || 0);
    const thread = selectedId ? rows.filter(row =>
      (row.fromId === current.id && row.toId === selectedId) ||
      (row.fromId === selectedId && row.toId === current.id)
    ).reverse() : [];
    return json({ contacts, messages: thread, selectedId });
  }
  if (key === "wallet") {
    const current = await getUser();
    if (!current || !["student", "teacher"].includes(current.role)) return json({ error: "unauthorized" }, 401);
    const [txRows, payoutsRows, earnedRows] = await Promise.all([
      db.select({
        id: transactions.id, type: transactions.type, amount: transactions.amount,
        note: transactions.note, createdAt: transactions.createdAt,
      }).from(transactions).where(eq(transactions.userId, current.id))
        .orderBy(desc(transactions.createdAt), desc(transactions.id)).limit(50),
      current.role === "teacher" ? db.select({
        id: payouts.id, amount: payouts.amount, method: payouts.method, status: payouts.status,
        providerReference: payouts.providerReference, reviewedAt: payouts.reviewedAt, createdAt: payouts.createdAt,
      }).from(payouts).where(eq(payouts.teacherId, current.id)).orderBy(desc(payouts.createdAt)).limit(20) : Promise.resolve([]),
      current.role === "teacher" ? db.select({
        total: sql<number>`coalesce(sum(${transactions.amount}),0)::int`,
      }).from(transactions).where(and(eq(transactions.userId, current.id), eq(transactions.type, "earning"))) : Promise.resolve([{ total: 0 }]),
    ]);
    return json({ user: safeUser(current), transactions: txRows, payouts: payoutsRows, earned: Number(earnedRows[0]?.total || 0) });
  }
  return json({ error: "not_found" }, 404);
}

export async function POST(req: NextRequest, { params }: Ctx) {
  const path = (await params).path || [];
  const key = path.join("/");
  const body = await req.json().catch(() => ({})) as Record<string, unknown>;

  if (key === "auth/login") {
    const email = String(body.email || "").trim().toLowerCase().slice(0, 254);
    const password = String(body.password || "").slice(0, 200);
    const ip = await clientIp();
    if ((ip !== "untrusted-proxy-disabled" && !await hit(`login:ip:${ip}`, 30, 600_000))
      || !await hit(`login:email:${email}`, 8, 600_000)) return json({ error: "rate" }, 429);
    const [account] = await db.select().from(users).where(eq(users.email, email)).limit(1);
    if (!account || !verifyPassword(password, account.passwordHash)) return json({ error: "invalid" }, 401);
    if (!account.emailVerified && (await getSignupConfig()).requireEmailVerification) return json({ error: "verify" }, 403);
    if (isAccountSuspended(account.suspended, account.suspendedUntil)) return json({ error: "suspended" }, 403);
    await createSession(account.id);
    return json({ user: safeUser(account) });
  }

  if (key === "auth/register") {
    const ip = await clientIp();
    if (ip !== "untrusted-proxy-disabled" && !await hit(`reg:ip:${ip}`, 10, 3600_000)) return json({ error: "rate" }, 429);
    const name = String(body.name || "").trim().slice(0, 60);
    const email = String(body.email || "").trim().toLowerCase().slice(0, 254);
    const password = String(body.password || "").slice(0, 200);
    const nativeLang = ["en", "ja", "zh"].includes(String(body.nativeLang)) ? String(body.nativeLang) : "en";
    const role = body.role === "teacher" ? "teacher" : "student";
    if (!emailPattern.test(email) || name.length < 2 || password.length < 12) return json({ error: "fill" }, 400);
    if (!await hit(`reg:email:${email}`, 5, 3600_000)) return json({ error: "rate" }, 429);
    const [existing] = await db.select({ id: users.id }).from(users).where(eq(users.email, email)).limit(1);
    if (existing) return json({ error: "exists" }, 409);
    const { requireEmailVerification } = await getSignupConfig();
    const requestedZone = String(body.timeZone || "");
    const timeZone = isValidTimeZone(requestedZone) ? requestedZone : DEFAULT_TIME_ZONE[nativeLang as "en" | "ja" | "zh"];
    let account;
    try {
      [account] = await db.insert(users).values({
        email, name, passwordHash: hashPassword(password), role, nativeLang,
        emailVerified: !requireEmailVerification, timeZone,
        referralCode: randomBytes(6).toString("hex").toUpperCase(),
        avatar: `https://api.dicebear.com/9.x/notionists/svg?seed=${encodeURIComponent(name)}`,
      }).returning();
      if (role === "teacher") {
        await db.insert(teacherProfiles).values({ userId: account.id, headline: "New English tutor", timeZone, active: false });
      }
    } catch { return json({ error: "exists" }, 409); }
    if (requireEmailVerification) {
      try { await sendVerificationForNewUser(account.id); }
      catch { return json({ error: "email_setup_needed" }, 503); }
      return json({ verificationRequired: true });
    }
    await createSession(account.id);
    return json({ user: safeUser(account) }, 201);
  }

  if (key === "auth/logout") {
    await destroySession();
    return json({ ok: true });
  }

  if (key === "profile/update") {
    const current = await getUser();
    if (!current) return json({ error: "unauthorized" }, 401);
    const name = String(body.name || "").trim().slice(0, 60);
    if (name.length < 2) return json({ error: "name" }, 400);
    const requestedZone = String(body.timeZone || "");
    const timeZone = isValidTimeZone(requestedZone) ? requestedZone : current.timeZone;
    if (current.role === "teacher") {
      const priceValue = Number(body.price);
      const [existing] = await db.select().from(teacherProfiles).where(eq(teacherProfiles.userId, current.id)).limit(1);
      await db.update(users).set({ name, timeZone }).where(eq(users.id, current.id));
      await db.update(teacherProfiles).set({
        headline: String(body.headline ?? existing?.headline ?? "").trim().slice(0, 120),
        bio: String(body.bio ?? existing?.bio ?? "").trim().slice(0, 4000),
        country: String(body.country ?? existing?.country ?? "").trim().slice(0, 80),
        accent: String(body.accent ?? existing?.accent ?? "").trim().slice(0, 80),
        speaks: String(body.speaks ?? existing?.speaks ?? "").trim().slice(0, 200),
        tags: String(body.tags ?? existing?.tags ?? "").trim().slice(0, 500),
        levels: String(body.levels ?? existing?.levels ?? "").trim().slice(0, 200),
        price: Number.isFinite(priceValue) && priceValue >= 500 && priceValue <= 1000000 ? Math.round(priceValue) : (existing?.price ?? 0),
        timeZone,
      }).where(eq(teacherProfiles.userId, current.id));
      const [updated] = await db.select().from(users).where(eq(users.id, current.id)).limit(1);
      const [teacher] = await db.select().from(teacherProfiles).where(eq(teacherProfiles.userId, current.id)).limit(1);
      return json({ ok: true, user: safeUser(updated as Awaited<ReturnType<typeof getUser>>), teacher: teacher || null });
    }
    if (current.role !== "student") return json({ error: "forbidden" }, 403);
    const level = ["A1", "A2", "B1", "B2", "C1", "C2"].includes(String(body.level)) ? String(body.level) : current.level;
    const nativeLang = ["en", "ja", "zh"].includes(String(body.nativeLang)) ? String(body.nativeLang) : current.nativeLang;
    await db.update(users).set({ name, level, nativeLang, timeZone }).where(eq(users.id, current.id));
    const [updated] = await db.select().from(users).where(eq(users.id, current.id)).limit(1);
    return json({ ok: true, user: safeUser(updated as Awaited<ReturnType<typeof getUser>>) });
  }

  if (key === "assessment") {
    const { user, response } = await student();
    if (response) return response;
    if (!await hit(`placement:${user!.id}`, 10, 3600_000)) return json({ error: "rate" }, 429);
    const goal = GOALS.includes(String(body.goal || "") as (typeof GOALS)[number]) ? String(body.goal) : "";
    const audience = body.audience === "kids" ? "kids" : "adults";
    const answers = body.answers;
    const questions = getPlacementQuestions(goal);
    if (!Array.isArray(answers) || answers.length !== questions.length ||
      !answers.every(v => Number.isInteger(v) && Number(v) >= 0 && Number(v) < 4)) return json({ error: "answers" }, 400);
    const normalized = answers as number[];
    const { score, level } = gradePlacement(normalized, goal);
    const matches = await recommendTeachers({ level, goal, audience, nativeLang: user!.nativeLang });
    const [assessment] = await db.transaction(async tx => {
      await tx.update(users).set({ level }).where(eq(users.id, user!.id));
      return tx.insert(assessments).values({
        studentId: user!.id, method: "written", status: "completed", goal, audience,
        score, level, answers: normalized, recommendedIds: matches.map(m => m.id),
      }).returning();
    });
    const teachers = await getTeachersByIds(matches.map(m => m.id));
    const ranked = rankTeachers(teachers, { level, goal, audience, nativeLang: user!.nativeLang });
    return json({ assessment, teachers: ranked.map(r => ({
      ...teachers.find(t => t.id === r.id), matchReasons: r.reasons, score: r.score,
    })) }, 201);
  }

  if (key === "assessment/choose-teacher") {
    const { user, response } = await student();
    if (response) return response;
    const assessmentId = Number(body.assessmentId), teacherId = Number(body.teacherId);
    if (!await confirmPlacementTutor(user!.id, assessmentId, teacherId)) return json({ error: "choose" }, 409);
    return json({ ok: true, teacherId });
  }

  if (key === "booking") {
    const { user, response } = await student();
    if (response) return response;
    if (!await hit(`book:${user!.id}`, 30, 3600_000)) return json({ error: "rate" }, 429);
    try {
      const startAt = new Date(String(body.startAt || ""));
      const result = await reserveLesson(user!.id, {
        teacherId: Number(body.teacherId), startAt, duration: Number(body.duration || 50),
        trial: body.trial === true, packageId: Number(body.packageId) || undefined,
        topic: String(body.topic || "").slice(0, 200),
        classType: body.classType === "semi_private" ? "semi_private" : "private",
        groupLessonId: Number(body.groupLessonId) || undefined,
      });
      return json({ ok: true, booking: result }, 201);
    } catch (error) {
      const message = error instanceof Error ? error.message : "generic";
      const allowed = ["placement_required", "balance", "slot", "credit", "trial", "group_unavailable", "group_full", "group_already_joined", "group_payment"];
      return json({ error: allowed.includes(message) ? message : "generic" }, errorStatus(message));
    }
  }

  if (key === "wallet/topup") {
    const { user, response } = await student();
    if (response) return response;
    const amount = Number(body.amount);
    if (![2000, 5000, 10000, 20000].includes(amount)) return json({ error: "amount" }, 400);
    if (!await hit(`topup:${user!.id}`, 10, 3600_000)) return json({ error: "rate" }, 429);
    const integration = await getIntegrationConfig();
    const secret = integration.payments.secretKey;
    if (secret) {
      const form = new URLSearchParams({
        mode: "payment",
        "line_items[0][price_data][currency]": "usd",
        "line_items[0][price_data][unit_amount]": String(amount),
        "line_items[0][price_data][product_data][name]": "Lingorain wallet top-up",
        "line_items[0][quantity]": "1",
        "metadata[user_id]": String(user!.id),
        "metadata[amount]": String(amount),
        success_url: `${req.nextUrl.origin}/dashboard?tab=wallet&ok=paid`,
        cancel_url: `${req.nextUrl.origin}/dashboard?tab=wallet`,
      });
      const stripe = await fetch("https://api.stripe.com/v1/checkout/sessions", {
        method: "POST",
        headers: { Authorization: `Bearer ${secret}`, "Content-Type": "application/x-www-form-urlencoded" },
        body: form,
        cache: "no-store",
      });
      const payload = await stripe.json() as { url?: string };
      if (!stripe.ok || !payload.url) return json({ error: "payment_provider" }, 502);
      return json({ checkoutUrl: payload.url });
    }
    if (!demoPaymentsEnabled()) return json({ error: "payments_unavailable" }, 503);
    await db.transaction(async tx => {
      await tx.update(users).set({ balance: sql`${users.balance} + ${amount}` }).where(eq(users.id, user!.id));
      await ledger(tx, user!.id, "topup", amount, "Demo top-up");
    });
    const [updated] = await db.select({ balance: users.balance }).from(users).where(eq(users.id, user!.id));
    return json({ ok: true, balance: updated.balance });
  }

  if (key === "packages/purchase") {
    const { user, response } = await student();
    if (response) return response;
    try {
      const pack = await purchaseLessonPackage(user!.id, {
        teacherId: Number(body.teacherId), duration: Number(body.duration), count: Number(body.count),
        purchaseKey: String(body.purchaseKey || ""), expectedTotal: Number(body.expectedTotal),
      });
      return json({ ok: true, package: {
        id: pack.id, teacherId: pack.teacherId, duration: pack.duration,
        totalLessons: pack.totalLessons, remainingLessons: pack.remainingLessons, totalPrice: pack.totalPrice,
      } }, 201);
    } catch (error) {
      const message = error instanceof Error ? error.message : "generic";
      return json({ error: ["plan", "balance", "placement_required", "forbidden"].includes(message) ? message : "generic" }, errorStatus(message));
    }
  }

  if (key === "messages") {
    const current = await getUser();
    if (!current || !["student", "teacher"].includes(current.role)) return json({ error: "unauthorized" }, 401);
    const to = Number(body.to);
    const messageBody = String(body.body || "").trim();
    if (!Number.isSafeInteger(to) || to < 1 || to === current.id || messageBody.length < 1 || messageBody.length > 2000) {
      return json({ error: "message" }, 400);
    }
    if (!await hit(`msg:${current.id}`, 40, 60_000)) return json({ error: "rate" }, 429);
    const [recipient] = await db.select({ id: users.id, role: users.role }).from(users).where(eq(users.id, to)).limit(1);
    if (!recipient || !["student", "teacher"].includes(recipient.role)) return json({ error: "recipient" }, 404);
    const [lessonConnection] = await db.select({ id: lessons.id }).from(lessons).where(or(
      and(eq(lessons.studentId, current.id), eq(lessons.teacherId, to)),
      and(eq(lessons.studentId, to), eq(lessons.teacherId, current.id)),
    )).limit(1);
    if (!lessonConnection) return json({ error: "not_allowed" }, 403);
    const [created] = await db.insert(messages).values({ fromId: current.id, toId: to, body: messageBody })
      .returning({ id: messages.id, fromId: messages.fromId, toId: messages.toId, body: messages.body, createdAt: messages.createdAt });
    return json({ message: created }, 201);
  }
  if (key === "lessons/update") {
    const current = await getUser();
    if (!current || !["student", "teacher"].includes(current.role)) return json({ error: "unauthorized" }, 401);
    const id = Number(body.id);
    const action = String(body.action || "");
    const notes = String(body.notes || "").slice(0, 1000);
    if (!Number.isSafeInteger(id) || id < 1 || !["confirm", "cancel", "complete"].includes(action)) return json({ error: "input" }, 400);
    try {
      const changed = await changeLessonStatus(current.id, id, action, notes);
      if (!changed) return json({ error: "not_allowed" }, 409);
      return json({ ok: true });
    } catch (error) {
      const message = error instanceof Error ? error.message : "generic";
      return json({ error: ["forbidden", "unauthorized"].includes(message) ? "forbidden" : "generic" }, message === "forbidden" ? 403 : 400);
    }
  }
  if (key === "schedule/weekly") {
    const current = await getUser();
    if (!current || current.role !== "teacher") return json({ error: "teacher_only" }, 403);
    if (!await hit(`timetable:${current.id}`, 30, 3_600_000)) return json({ error: "rate" }, 429);
    let slots;
    try { slots = normalizeWeeklySlots(body.slots); }
    catch { return json({ error: "slots" }, 400); }
    const requestedZone = String(body.timeZone || "");
    const timeZone = isValidTimeZone(requestedZone) ? requestedZone : (current.timeZone || "UTC");
    await db.transaction(async tx => {
      await tx.delete(teacherWeeklySlots).where(eq(teacherWeeklySlots.teacherId, current.id));
      if (slots.length) await tx.insert(teacherWeeklySlots).values(slots.map((slot: {weekday:number;startMinute:number;endMinute:number}) => ({ teacherId: current.id, ...slot })));
      const days = [...new Set(slots.map((slot: {weekday:number}) => slot.weekday))].sort((a: number,b: number) => a-b);
      const starts = slots.map((slot: {startMinute:number}) => slot.startMinute);
      const ends = slots.map((slot: {endMinute:number}) => slot.endMinute);
      await tx.update(teacherProfiles).set({
        timeZone, workDays: days.join(","),
        startHour: starts.length ? Math.floor(Math.min(...starts) / 60) : 9,
        endHour: ends.length ? Math.ceil(Math.max(...ends) / 60) : 18,
      }).where(eq(teacherProfiles.userId, current.id));
      await tx.update(users).set({ timeZone }).where(eq(users.id, current.id));
    });
    return json({ ok: true, weeklySlots: slots, timeZone });
  }
  if (key === "schedule/block") {
    const current = await getUser();
    if (!current || current.role !== "teacher") return json({ error: "teacher_only" }, 403);
    if (!await hit(`block:${current.id}`, 30, 3_600_000)) return json({ error: "rate" }, 429);
    const startAt = new Date(String(body.startAt || ""));
    const endAt = new Date(String(body.endAt || ""));
    const reason = String(body.reason || "Unavailable").trim().slice(0, 120);
    if (!Number.isFinite(startAt.getTime()) || !Number.isFinite(endAt.getTime()) ||
      endAt.getTime() <= startAt.getTime() || endAt.getTime() - startAt.getTime() > 24 * 3_600_000 ||
      startAt.getTime() < Date.now() - 3_600_000) return json({ error: "slot" }, 400);
    const [clash] = await db.select({ id: lessons.id }).from(lessons).where(and(
      eq(lessons.teacherId, current.id), ne(lessons.status, "cancelled"),
      sql`${lessons.startAt} < ${endAt}`,
      sql`${lessons.startAt} + ${lessons.duration} * interval '1 minute' > ${startAt}`,
    )).limit(1);
    if (clash) return json({ error: "clash" }, 409);
    const [created] = await db.insert(teacherBlockedSlots).values({
      teacherId: current.id, startAt, endAt, reason,
    }).returning({ id: teacherBlockedSlots.id, startAt: teacherBlockedSlots.startAt, endAt: teacherBlockedSlots.endAt, reason: teacherBlockedSlots.reason });
    return json({ ok: true, blockedSlot: created }, 201);
  }
  if (key === "schedule/unblock") {
    const current = await getUser();
    if (!current || current.role !== "teacher") return json({ error: "teacher_only" }, 403);
    const id = Number(body.id);
    if (!Number.isSafeInteger(id) || id < 1) return json({ error: "input" }, 400);
    await db.delete(teacherBlockedSlots).where(and(eq(teacherBlockedSlots.id, id), eq(teacherBlockedSlots.teacherId, current.id)));
    return json({ ok: true });
  }
  if (key === "wallet/payout") {
    const current = await getUser();
    if (!current || current.role !== "teacher") return json({ error: "teacher_only" }, 403);
    const amount = Number(body.amount);
    const method = String(body.method || "");
    const accountInput = String(body.account || "").trim();
    if (!Number.isSafeInteger(amount) || amount < MIN_PAYOUT ||
      !["Bank", "PayPal", "Alipay", "Wise", "PayPay"].includes(method) ||
      (accountInput.length > 0 && accountInput.length < 4) || accountInput.length > 200) return json({ error: "payout" }, 400);
    if (!await hit(`payout:${current.id}`, 5, 3_600_000)) return json({ error: "rate" }, 429);
    try {
      const outcome = await db.transaction(async tx => {
        const [profile] = await tx.select({ payoutAccount: teacherProfiles.payoutAccount })
          .from(teacherProfiles).where(eq(teacherProfiles.userId, current.id)).for("update");
        let account = accountInput ? encryptPayoutAccount(accountInput) : (profile?.payoutAccount || "");
        if (account && !isEncryptedPayoutAccount(account)) account = encryptPayoutAccount(account);
        if (!account) throw new Error("payout_account_required");
        const [debited] = await tx.update(users).set({ balance: sql`${users.balance} - ${amount}` })
          .where(and(eq(users.id, current.id), sql`${users.balance} >= ${amount}`)).returning({ balance: users.balance });
        if (!debited) throw new Error("balance");
        const [payout] = await tx.insert(payouts).values({ teacherId: current.id, amount, method, account })
          .returning({ id: payouts.id, amount: payouts.amount, method: payouts.method, status: payouts.status, createdAt: payouts.createdAt });
        await ledger(tx, current.id, "payout", -amount, `${method} withdrawal`);
        await tx.update(teacherProfiles).set({ payoutMethod: method, payoutAccount: account }).where(eq(teacherProfiles.userId, current.id));
        return { payout, balance: debited.balance };
      });
      return json({ ok: true, ...outcome }, 201);
    } catch (error) {
      const message = error instanceof Error ? error.message : "generic";
      return json({ error: message === "balance" ? "balance" : message.includes("PAYOUT_ENCRYPTION_KEY") ? "payout_config" : "payout" }, message === "balance" ? 402 : 400);
    }
  }
  if (key === "profile/avatar") {
    const current = await getUser();
    if (!current || !["student", "teacher"].includes(current.role)) return json({ error: "unauthorized" }, 401);
    const fileRef = String(body.fileRef || "");
    try {
      await validateUploadedPrivateFile(fileRef, "avatars", current.id, "avatar");
    } catch (error) {
      return json({ error: error instanceof Error ? error.message : "avatar" }, 400);
    }
    const avatar = `/api/avatars/${current.id}`;
    await db.update(users).set({ avatar, avatarStorageRef: fileRef }).where(eq(users.id, current.id));
    return json({ ok: true, avatar });
  }

  if (key === "profile/document") {
    const current = await getUser();
    if (!current || current.role !== "teacher") return json({ error: "teacher_only" }, 403);
    const fileRef = String(body.fileRef || "");
    const documentType = String(body.documentType || "");
    if (!["identity", "university", "teaching", "other"].includes(documentType)) return json({ error: "document_type" }, 400);
    try {
      await validateUploadedPrivateFile(fileRef, "teacher-documents", current.id, "document");
    } catch (error) {
      return json({ error: error instanceof Error ? error.message : "document" }, 400);
    }
    try {
      const [created] = await db.insert(teacherDocuments).values({
        teacherId: current.id, documentType, fileUrl: fileRef, optionalCredential: documentType !== "identity",
      }).returning({
        id: teacherDocuments.id, documentType: teacherDocuments.documentType,
        status: teacherDocuments.status, optionalCredential: teacherDocuments.optionalCredential,
        createdAt: teacherDocuments.createdAt,
      });
      return json({ ok: true, document: created }, 201);
    } catch {
      return json({ error: "document_save" }, 400);
    }
  }

  if (key === "profile/video") {
    const current = await getUser();
    if (!current || current.role !== "teacher") return json({ error: "teacher_only" }, 403);
    const kind = String(body.kind || "");
    if (!["intro", "sample"].includes(kind)) return json({ error: "video_kind" }, 400);
    const remove = body.remove === true;
    const fileRef = String(body.fileRef || "");
    if (!remove) {
      try {
        await validateUploadedPrivateFile(fileRef, TEACHER_VIDEO_FOLDER, current.id, "video");
      } catch (error) {
        return json({ error: error instanceof Error ? error.message : "video" }, 400);
      }
    }
    const update = kind === "intro" ? { introVideoUrl: remove ? "" : fileRef } : { sampleVideoUrl: remove ? "" : fileRef };
    await db.update(teacherProfiles).set(update).where(eq(teacherProfiles.userId, current.id));
    return json({ ok: true, kind, url: remove ? "" : fileRef });
  }

  return json({ error: "not_found" }, 404);
}
