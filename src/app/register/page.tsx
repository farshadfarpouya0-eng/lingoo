import AuthForm from "@/components/AuthForm";
import { getT } from "@/lib/i18n";
import StudentJourney from "@/components/StudentJourney";

export const dynamic = "force-dynamic";

export default async function Page({ searchParams }: { searchParams: Promise<{ role?: string; ref?: string }> }) {
  const { t, lang } = await getT();
  const { role, ref } = await searchParams;
  return <div className="mx-auto max-w-md px-4 py-10"><StudentJourney current="account" lang={lang} /><AuthForm mode="register" t={t} defaultRole={role} referralCode={ref || ""} /></div>;
}
