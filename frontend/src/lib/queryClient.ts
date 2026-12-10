import { QueryClient, type DefaultOptions } from '@tanstack/react-query';

/** Cache behaviour of the app; the tests use the same values (minus retries). */
export const QUERY_DEFAULTS = {
  queries: { staleTime: 2000, refetchOnWindowFocus: true, retry: 1 },
  mutations: { retry: false },
} satisfies DefaultOptions;

export function createQueryClient(): QueryClient {
  return new QueryClient({ defaultOptions: QUERY_DEFAULTS });
}
