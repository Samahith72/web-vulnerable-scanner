import { ArrowDown, ArrowUp, ArrowUpDown } from 'lucide-react';
import { useMemo, useState } from 'react';
import { Link } from 'react-router';
import type { Finding } from '../api/types';
import { owaspShortId } from '../lib/owasp';
import { severityRank } from '../lib/severity';
import { SeverityBadge } from './Badges';

type SortKey = 'severity' | 'check' | 'owasp' | 'url';
type Direction = 'asc' | 'desc';

const COLUMNS: { key: SortKey; label: string }[] = [
  { key: 'severity', label: 'Severity' },
  { key: 'check', label: 'Check' },
  { key: 'owasp', label: 'OWASP' },
  { key: 'url', label: 'URL' },
];

function compare(a: Finding, b: Finding, key: SortKey): number {
  switch (key) {
    case 'severity':
      return severityRank(a.severity) - severityRank(b.severity);
    case 'check':
      return a.check.localeCompare(b.check);
    case 'owasp':
      return (a.owasp?.id ?? '~').localeCompare(b.owasp?.id ?? '~');
    case 'url':
      return (a.displayUrl ?? '').localeCompare(b.displayUrl ?? '');
  }
}

/**
 * Sortable findings table. Every value is rendered as text; the affected URL is shown but
 * never linked, so nobody is sent to the scanned site from here.
 */
export function FindingsTable({ scanId, findings }: { scanId: string; findings: Finding[] }) {
  const [sort, setSort] = useState<{ key: SortKey; direction: Direction }>({
    key: 'severity',
    direction: 'asc',
  });

  const rows = useMemo(() => {
    const sign = sort.direction === 'asc' ? 1 : -1;
    return [...findings].sort((a, b) => sign * compare(a, b, sort.key) || a.id - b.id);
  }, [findings, sort]);

  function toggle(key: SortKey) {
    setSort((s) =>
      s.key === key ? { key, direction: s.direction === 'asc' ? 'desc' : 'asc' } : { key, direction: 'asc' },
    );
  }

  return (
    <div className="overflow-x-auto">
      <table className="w-full min-w-[720px] text-sm">
        <caption className="sr-only">
          Findings, sorted by {sort.key} {sort.direction === 'asc' ? 'ascending' : 'descending'}
        </caption>
        <thead className="border-b border-slate-200 dark:border-slate-800">
          <tr>
            {COLUMNS.map(({ key, label }) => {
              const active = sort.key === key;
              const Icon = !active ? ArrowUpDown : sort.direction === 'asc' ? ArrowUp : ArrowDown;
              return (
                <th
                  key={key}
                  scope="col"
                  aria-sort={active ? (sort.direction === 'asc' ? 'ascending' : 'descending') : 'none'}
                  className="px-3 py-2 text-left"
                >
                  <button
                    type="button"
                    onClick={() => {
                      toggle(key);
                    }}
                    className="inline-flex items-center gap-1 rounded text-xs font-semibold tracking-wide text-slate-500 uppercase hover:text-slate-900 focus-visible:outline-2 focus-visible:outline-emerald-500 dark:text-slate-400 dark:hover:text-white"
                  >
                    {label}
                    <Icon className="size-3.5" aria-hidden="true" />
                  </button>
                </th>
              );
            })}
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100 dark:divide-slate-800/70">
          {rows.map((f) => (
            <tr key={f.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/40">
              <td className="px-3 py-2.5">
                <SeverityBadge severity={f.severity} />
              </td>
              <td className="px-3 py-2.5">
                <Link
                  to={`/scans/${scanId}/findings/${f.id}`}
                  className="rounded font-medium text-slate-900 hover:text-emerald-600 hover:underline focus-visible:outline-2 focus-visible:outline-emerald-500 dark:text-slate-100 dark:hover:text-emerald-400"
                >
                  {f.check}
                </Link>
              </td>
              <td className="px-3 py-2.5 whitespace-nowrap text-slate-600 dark:text-slate-300">
                {f.owasp ? <abbr title={f.owasp.name}>{owaspShortId(f.owasp.id)}</abbr> : '—'}
              </td>
              <td className="max-w-md px-3 py-2.5">
                <span
                  className="block truncate font-mono text-xs text-slate-600 dark:text-slate-400"
                  title={f.displayUrl ?? ''}
                >
                  {f.displayUrl ?? '—'}
                </span>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
