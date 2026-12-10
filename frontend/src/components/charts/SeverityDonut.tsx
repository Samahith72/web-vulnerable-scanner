import { Pie, PieChart, ResponsiveContainer, Tooltip } from 'recharts';
import type { SeverityCounts } from '../../api/types';
import { SEVERITIES, SEVERITY_COLORS, countFor } from '../../lib/severity';

/** Findings of one scan by severity. The chart is decorative; the legend holds the numbers. */
export function SeverityDonut({ counts }: { counts: SeverityCounts }) {
  const data = SEVERITIES.map((s) => ({ name: s, value: countFor(counts, s), fill: SEVERITY_COLORS[s] }));
  const total = data.reduce((sum, d) => sum + d.value, 0);
  return (
    <figure className="flex flex-col items-center gap-4 sm:flex-row">
      <div className="relative h-44 w-44 shrink-0" aria-hidden="true">
        <ResponsiveContainer width="100%" height="100%">
          <PieChart accessibilityLayer={false} tabIndex={-1}>
            <Pie
              rootTabIndex={-1}
              data={total > 0 ? data : [{ name: 'None', value: 1, fill: '#64748b33' }]}
              dataKey="value"
              nameKey="name"
              innerRadius="62%"
              outerRadius="100%"
              stroke="none"
              isAnimationActive={false}
            />
            {total > 0 && <Tooltip />}
          </PieChart>
        </ResponsiveContainer>
        <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center">
          <span className="font-mono text-3xl font-semibold">{total}</span>
          <span className="text-xs text-slate-500 dark:text-slate-400">findings</span>
        </div>
      </div>
      <figcaption className="sr-only">Findings by severity</figcaption>
      <ul className="grid w-full grid-cols-2 gap-2 sm:grid-cols-1">
        {data.map((d) => (
          <li key={d.name} className="flex items-center justify-between gap-4 text-sm">
            <span className="flex items-center gap-2">
              <svg className="size-3" viewBox="0 0 12 12" aria-hidden="true">
                <circle cx="6" cy="6" r="6" fill={SEVERITY_COLORS[d.name]} />
              </svg>
              {d.name}
            </span>
            <span className="font-mono tabular-nums">{d.value}</span>
          </li>
        ))}
      </ul>
    </figure>
  );
}
