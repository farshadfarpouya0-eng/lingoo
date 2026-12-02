import type { Lang } from "@/lib/i18n";

type Stage = "account" | "assessment" | "teacher" | "payment" | "classroom";

const COPY: Record<Lang, string[]> = {
  en: ["Account", "Level test", "Choose teacher", "Payment", "First lesson"],
  zh: ["创建账户", "水平测试", "选择老师", "付款", "开始上课"],
  ja: ["アカウント", "レベルテスト", "講師を選ぶ", "お支払い", "初回レッスン"],
};

const ORDER: Stage[] = ["account", "assessment", "teacher", "payment", "classroom"];

export default function StudentJourney({ current, lang }: { current: Stage; lang: Lang }) {
  const active = ORDER.indexOf(current);
  const labels = COPY[lang] ?? COPY.en;

  return (
    <nav aria-label="Learning journey" className="mb-7 rounded-2xl border border-slate-200 bg-white px-4 py-4 sm:px-6">
      <ol className="grid grid-cols-5 gap-1 sm:gap-3">
        {ORDER.map((stage, index) => {
          const complete = index < active;
          const selected = index === active;
          return (
            <li key={stage} aria-current={selected ? "step" : undefined} className="min-w-0">
              <div className="flex items-center gap-1.5 sm:gap-2">
                <span className={`grid h-7 w-7 shrink-0 place-items-center rounded-full text-[11px] font-bold ${complete ? "bg-teal-700 text-white" : selected ? "bg-teal-50 text-teal-800 ring-1 ring-teal-600" : "bg-slate-100 text-slate-400"}`}>
                  {complete ? "✓" : index + 1}
                </span>
                <span className={`hidden truncate text-[11px] font-semibold sm:block ${selected ? "text-teal-900" : complete ? "text-teal-700" : "text-slate-400"}`}>{labels[index]}</span>
              </div>
              <span className={`mt-2 block h-1 rounded-full ${complete || selected ? "bg-teal-600" : "bg-slate-100"}`} />
              <span className={`mt-1 block truncate text-center text-[9px] font-semibold sm:hidden ${selected ? "text-teal-900" : complete ? "text-teal-700" : "text-slate-400"}`}>{labels[index]}</span>
            </li>
          );
        })}
      </ol>
    </nav>
  );
}
