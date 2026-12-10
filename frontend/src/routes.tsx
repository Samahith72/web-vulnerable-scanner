import type { RouteObject } from 'react-router';
import { Layout } from './components/Layout';
import { LoadingState } from './components/States';
import { NotFoundPage, RouteErrorPage } from './pages/NotFoundPage';

/**
 * Client-side routes. The server sends index.html for all of them (SpaController).
 * Pages are loaded on demand so the charting library is only fetched where it is used.
 */
export const routes: RouteObject[] = [
  {
    element: <Layout />,
    errorElement: <RouteErrorPage />,
    hydrateFallbackElement: <LoadingState />,
    children: [{ path: '*', element: <NotFoundPage /> }],
  },
];
