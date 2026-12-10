import type { Severity, SeverityCounts } from '../api/types';

export const SEVERITIES: readonly Severity[] = ['High', 'Medium', 'Low', 'Error'];

/** Chart colours; readable on both the dark and the light background. */
export const SEVERITY_COLORS: Record<Severity, string> = {
  High: '#ef4444',
  Medium: '#f59e0b',
  Low: '#38bdf8',
  Error: '#94a3b8',
};

/** Tailwind classes for badges and chips (static strings, so Tailwind can see them). */
export const SEVERITY_CLASSES: Record<Severity, string> = {
  High: 'bg-red-500/15 text-red-700 ring-red-500/40 dark:text-red-300',
  Medium: 'bg-amber-500/15 text-amber-800 ring-amber-500/40 dark:text-amber-300',
  Low: 'bg-sky-500/15 text-sky-800 ring-sky-500/40 dark:text-sky-300',
  Error: 'bg-slate-500/15 text-slate-700 ring-slate-500/40 dark:text-slate-300',
};

export function severityRank(severity: Severity): number {
  return SEVERITIES.indexOf(severity);
}

export function countFor(counts: SeverityCounts, severity: Severity): number {
  switch (severity) {
    case 'High':
      return counts.high;
    case 'Medium':
      return counts.medium;
    case 'Low':
      return counts.low;
    case 'Error':
      return counts.error;
  }
}

export function isSeverity(value: string): value is Severity {
  return (SEVERITIES as readonly string[]).includes(value);
}
