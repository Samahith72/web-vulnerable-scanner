import { CheckCircle2, Clock, Loader2, TimerOff, XCircle } from 'lucide-react';
import type { ScanStatus, Severity } from '../api/types';
import { SEVERITY_CLASSES } from '../lib/severity';

export function SeverityBadge({ severity }: { severity: Severity }) {
  return (
    <span
      className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ring-inset ${SEVERITY_CLASSES[severity]}`}
    >
      {severity}
    </span>
  );
}

const STATUS: Record<ScanStatus, { label: string; className: string; Icon: typeof Clock; spin?: boolean }> = {
  QUEUED: { label: 'Queued', className: 'text-slate-600 dark:text-slate-300', Icon: Clock },
  RUNNING: { label: 'Running', className: 'text-sky-600 dark:text-sky-400', Icon: Loader2, spin: true },
  COMPLETED: { label: 'Completed', className: 'text-emerald-600 dark:text-emerald-400', Icon: CheckCircle2 },
  FAILED: { label: 'Failed', className: 'text-red-600 dark:text-red-400', Icon: XCircle },
  TIMED_OUT: { label: 'Timed out', className: 'text-amber-600 dark:text-amber-400', Icon: TimerOff },
};

export function StatusBadge({ status }: { status: ScanStatus }) {
  const { label, className, Icon, spin } = STATUS[status];
  return (
    <span className={`inline-flex items-center gap-1.5 text-sm font-medium ${className}`}>
      <Icon
        className={`size-4 ${spin ? 'animate-spin motion-reduce:animate-none' : ''}`}
        aria-hidden="true"
      />
      {label}
    </span>
  );
}
