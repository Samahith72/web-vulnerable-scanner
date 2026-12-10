import { useEffect, useState } from 'react';

/**
 * Milliseconds since `startedAt`, ticking every second while `running`; once stopped it
 * returns `finalMillis` (the server's duration) when known.
 */
export function useElapsed(
  startedAt: string | null,
  running: boolean,
  finalMillis: number | null,
): number | null {
  const [now, setNow] = useState(() => Date.now());

  useEffect(() => {
    if (!running) return;
    const timer = window.setInterval(() => {
      setNow(Date.now());
    }, 1000);
    return () => {
      window.clearInterval(timer);
    };
  }, [running]);

  if (!running) return finalMillis;
  if (!startedAt) return null;
  return Math.max(0, now - Date.parse(startedAt));
}
