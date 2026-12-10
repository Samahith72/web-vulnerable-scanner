/** OWASP Top 10 (2021), for the About page and chart labels. */
export interface OwaspCategory {
  id: string;
  name: string;
  url: string;
  /** What this scanner checks in the category, if anything. */
  coverage: string | null;
}

export const OWASP_TOP_10: readonly OwaspCategory[] = [
  {
    id: 'A01:2021',
    name: 'Broken Access Control',
    url: 'https://owasp.org/Top10/A01_2021-Broken_Access_Control/',
    coverage: 'POST forms without a CSRF token',
  },
  {
    id: 'A02:2021',
    name: 'Cryptographic Failures',
    url: 'https://owasp.org/Top10/A02_2021-Cryptographic_Failures/',
    coverage: null,
  },
  {
    id: 'A03:2021',
    name: 'Injection',
    url: 'https://owasp.org/Top10/A03_2021-Injection/',
    coverage: 'Reflected XSS in forms',
  },
  {
    id: 'A04:2021',
    name: 'Insecure Design',
    url: 'https://owasp.org/Top10/A04_2021-Insecure_Design/',
    coverage: null,
  },
  {
    id: 'A05:2021',
    name: 'Security Misconfiguration',
    url: 'https://owasp.org/Top10/A05_2021-Security_Misconfiguration/',
    coverage: 'Missing HTTP security headers',
  },
  {
    id: 'A06:2021',
    name: 'Vulnerable and Outdated Components',
    url: 'https://owasp.org/Top10/A06_2021-Vulnerable_and_Outdated_Components/',
    coverage: 'Outdated and end-of-life JavaScript libraries',
  },
  {
    id: 'A07:2021',
    name: 'Identification and Authentication Failures',
    url: 'https://owasp.org/Top10/A07_2021-Identification_and_Authentication_Failures/',
    coverage: null,
  },
  {
    id: 'A08:2021',
    name: 'Software and Data Integrity Failures',
    url: 'https://owasp.org/Top10/A08_2021-Software_and_Data_Integrity_Failures/',
    coverage: null,
  },
  {
    id: 'A09:2021',
    name: 'Security Logging and Monitoring Failures',
    url: 'https://owasp.org/Top10/A09_2021-Security_Logging_and_Monitoring_Failures/',
    coverage: null,
  },
  {
    id: 'A10:2021',
    name: 'Server-Side Request Forgery',
    url: 'https://owasp.org/Top10/A10_2021-Server-Side_Request_Forgery_%28SSRF%29/',
    coverage: null,
  },
];

/** "A03:2021" -> "A03". */
export function owaspShortId(id: string): string {
  return id.split(':')[0] ?? id;
}
