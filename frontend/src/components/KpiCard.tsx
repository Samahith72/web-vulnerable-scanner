import type { LucideIcon } from 'lucide-react';

interface KpiCardProps {
  label: string;
  value: string;
  hint?: string;
  Icon: LucideIcon;
  tone?: 'default' | 'danger';
}

export function KpiCard({ label, value, hint, Icon, tone = 'default' }: KpiCardProps) {
  return (
    <div
      role="group"
      aria-label={label}
      className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900/60"
    >
      <div className="flex items-center justify-between">
        <p className="text-sm font-medium text-slate-500 dark:text-slate-400">{label}</p>
        <Icon
          className={`size-5 ${tone === 'danger' ? 'text-red-500' : 'text-emerald-500'}`}
          aria-hidden="true"
        />
      </div>
      <p className="mt-2 font-mono text-3xl font-semibold tabular-nums">{value}</p>
      {hint && <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">{hint}</p>}
    </div>
  );
}
