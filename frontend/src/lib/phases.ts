import type { ScanPhase } from '../api/types';

export const PHASE_LABELS: Record<ScanPhase, string> = {
  LOGIN: 'Login',
  HEADERS: 'Headers',
  CRAWL: 'Crawl',
  XSS: 'XSS',
  CSRF: 'CSRF',
  JS: 'JS',
};

export const PHASE_DESCRIPTIONS: Record<ScanPhase, string> = {
  LOGIN: 'Logging in to the target',
  HEADERS: 'Checking HTTP security headers',
  CRAWL: 'Crawling pages and collecting forms',
  XSS: 'Testing forms for reflected XSS',
  CSRF: 'Checking POST forms for CSRF tokens',
  JS: 'Looking for outdated JavaScript libraries',
};
