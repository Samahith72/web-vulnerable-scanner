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
    children: [
      {
        index: true,
        lazy: async () => ({ Component: (await import('./pages/DashboardPage')).DashboardPage }),
      },
      {
        path: 'scans/new',
        lazy: async () => ({ Component: (await import('./pages/NewScanPage')).NewScanPage }),
      },
      {
        path: 'scans/:scanId',
        lazy: async () => ({ Component: (await import('./pages/ScanPage')).ScanPage }),
      },
      {
        path: 'scans/:scanId/findings/:findingId',
        lazy: async () => ({ Component: (await import('./pages/FindingPage')).FindingPage }),
      },
      {
        path: 'history',
        lazy: async () => ({ Component: (await import('./pages/HistoryPage')).HistoryPage }),
      },
      {
        path: 'about',
        lazy: async () => ({ Component: (await import('./pages/AboutPage')).AboutPage }),
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];
