import { Link } from 'react-router';
import type { ScanSummary } from '../api/types';
import { formatDateTime, formatDuration, shortId } from '../lib/format';
import { StatusBadge } from './Badges';

const TH =
  'px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400';
const TD = 'px-3 py-2.5 align-middle';

/** Scans with status, counts and a link to each one. */
export function ScanTable({ scans, caption }: { scans: ScanSummary[]; caption: string }) {
  return (
    <div className="overflow-x-auto">
      <table className="w-full min-w-[640px] text-sm">
        <caption className="sr-only">{caption}</caption>
        <thead className="border-b border-slate-200 dark:border-slate-800">
          <tr>
            <th scope="col" className={TH}>
              Scan
            </th>
            <th scope="col" className={TH}>
              Target
            </th>
            <th scope="col" className={TH}>
              Status
            </th>
            <th scope="col" className={TH}>
              Started
            </th>
            <th scope="col" className={TH}>
              Duration
            </th>
            <th scope="col" className={`${TH} text-right`}>
              High
            </th>
            <th scope="col" className={`${TH} text-right`}>
              Findings
            </th>
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100 dark:divide-slate-800/70">
          {scans.map((s) => (
            <tr key={s.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/40">
              <td className={TD}>
                <Link
                  to={`/scans/${s.id}`}
                  className="rounded font-mono text-emerald-700 hover:underline focus-visible:outline-2 focus-visible:outline-emerald-500 dark:text-emerald-400"
                  aria-label={`Open scan ${shortId(s.id)} of ${s.targetName}`}
                >
                  {shortId(s.id)}
                </Link>
              </td>
              <td className={TD}>{s.targetName}</td>
              <td className={TD}>
                <StatusBadge status={s.status} />
              </td>
              <td className={`${TD} whitespace-nowrap text-slate-500 dark:text-slate-400`}>
                {formatDateTime(s.startedAt ?? s.queuedAt)}
              </td>
              <td className={`${TD} font-mono tabular-nums`}>{formatDuration(s.durationMillis)}</td>
              <td
                className={`${TD} text-right font-mono tabular-nums ${s.severityCounts.high > 0 ? 'text-red-600 dark:text-red-400' : ''}`}
              >
                {s.severityCounts.high}
              </td>
              <td className={`${TD} text-right font-mono tabular-nums`}>{s.totalFindings}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
