import { Check, Loader2 } from 'lucide-react';
import type { ScanPhase, ScanStatus } from '../api/types';
import { PHASE_DESCRIPTIONS, PHASE_LABELS } from '../lib/phases';

type StepState = 'done' | 'current' | 'pending';

/** Login › Headers › Crawl › XSS › CSRF › JS, showing which phase a scan is in. */
export function PhaseStepper({
  phases,
  current,
  status,
}: {
  phases: ScanPhase[];
  current: ScanPhase | null;
  status: ScanStatus;
}) {
  const currentIndex = current ? phases.indexOf(current) : -1;
  const allDone = status === 'COMPLETED';

  function stateOf(index: number): StepState {
    if (allDone || index < currentIndex) return 'done';
    if (index === currentIndex && status === 'RUNNING') return 'current';
    return 'pending';
  }

  return (
    <ol className="flex flex-wrap items-center gap-x-2 gap-y-3" aria-label="Scan phases">
      {phases.map((phase, i) => {
        const state = stateOf(i);
        return (
          <li
            key={phase}
            className="flex items-center gap-2"
            aria-current={state === 'current' ? 'step' : undefined}
          >
            <span
              className={`flex size-8 items-center justify-center rounded-full border-2 text-xs font-semibold ${
                state === 'done'
                  ? 'border-emerald-700 bg-emerald-700 text-white'
                  : state === 'current'
                    ? 'border-sky-500 text-sky-600 dark:text-sky-400'
                    : 'border-slate-300 text-slate-400 dark:border-slate-700'
              }`}
            >
              {state === 'done' ? (
                <Check className="size-4" aria-hidden="true" />
              ) : state === 'current' ? (
                <Loader2 className="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />
              ) : (
                i + 1
              )}
            </span>
            <span
              className={`text-sm font-medium ${state === 'pending' ? 'text-slate-500 dark:text-slate-400' : ''}`}
              title={PHASE_DESCRIPTIONS[phase]}
            >
              {PHASE_LABELS[phase]}
              <span className="sr-only">
                {state === 'done' ? ' (done)' : state === 'current' ? ' (in progress)' : ' (pending)'}
              </span>
            </span>
            {i < phases.length - 1 && (
              <span className="text-slate-300 dark:text-slate-600" aria-hidden="true">
                ›
              </span>
            )}
          </li>
        );
      })}
    </ol>
  );
}
