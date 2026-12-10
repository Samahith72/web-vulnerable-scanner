import { useId, type ReactNode } from 'react';

const ALIGN = {
  center: 'left-1/2 -translate-x-1/2',
  end: 'right-0',
} as const;

/**
 * A tooltip that also works for disabled controls and keyboard users: the wrapper is
 * focusable and the text is linked with aria-describedby (which reads hidden text too).
 * Pure CSS, no inline styles. Hidden with display:none so it never widens the page; use
 * align="end" for controls at the right edge.
 */
export function Tooltip({
  text,
  align = 'center',
  children,
}: {
  text: string;
  align?: keyof typeof ALIGN;
  children: ReactNode;
}) {
  const id = useId();
  return (
    <span className="group relative inline-flex" tabIndex={0} aria-describedby={id}>
      {children}
      <span
        id={id}
        role="tooltip"
        className={`pointer-events-none absolute bottom-full z-20 mb-2 hidden w-max max-w-56 rounded-md bg-slate-900 px-2.5 py-1.5 text-xs text-white shadow-lg group-hover:block group-focus-within:block dark:bg-slate-700 ${ALIGN[align]}`}
      >
        {text}
      </span>
    </span>
  );
}
