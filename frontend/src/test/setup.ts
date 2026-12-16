import '@testing-library/jest-dom/vitest';
import { cleanup, configure } from '@testing-library/react';
import { afterAll, afterEach, beforeAll } from 'vitest';
import { db, server } from './server';

// Pages are lazy-loaded routes; on a cold run their first import can take over a second,
// which is Testing Library's default wait. Allow more before failing a findBy*/waitFor.
configure({ asyncUtilTimeout: 3000 });

// jsdom lacks these; Recharts' ResponsiveContainer and the theme hook need them.
if (!('ResizeObserver' in globalThis)) {
  globalThis.ResizeObserver = class {
    observe() {}
    unobserve() {}
    disconnect() {}
  };
}
if (!('matchMedia' in window)) {
  const noop = () => undefined;
  Object.defineProperty(window, 'matchMedia', {
    value: (query: string) =>
      ({
        matches: false,
        media: query,
        onchange: null,
        addEventListener: noop,
        removeEventListener: noop,
        dispatchEvent: () => false,
      }) as unknown as MediaQueryList,
  });
}

// Every request must be answered by an MSW handler.
beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
afterEach(() => {
  cleanup();
  server.resetHandlers();
  db.reset();
  localStorage.clear();
});
afterAll(() => {
  server.close();
});
