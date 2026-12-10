import { Code, ExternalLink, Lock, Network, Scale, ShieldCheck } from 'lucide-react';
import type { ReactNode } from 'react';
import { useMeta } from '../api/queries';
import { Card } from '../components/Card';
import { PageHeader } from '../components/PageHeader';
import { formatSeconds } from '../lib/format';
import { OWASP_TOP_10 } from '../lib/owasp';

const GITHUB_URL = 'https://github.com/Samahith72/web-vulnerable-scanner';

function Point({ icon, title, children }: { icon: ReactNode; title: string; children: ReactNode }) {
  return (
    <li className="flex gap-3">
      <span className="mt-0.5 text-emerald-500">{icon}</span>
      <div>
        <p className="font-medium">{title}</p>
        <p className="mt-0.5 text-sm text-slate-600 dark:text-slate-300">{children}</p>
      </div>
    </li>
  );
}

function ExtLink({ href, children }: { href: string; children: ReactNode }) {
  return (
    <a
      href={href}
      target="_blank"
      rel="noopener noreferrer"
      className="inline-flex items-center gap-1 text-emerald-700 hover:underline dark:text-emerald-400"
    >
      {children}
      <ExternalLink className="size-3.5" aria-hidden="true" />
      <span className="sr-only">(opens in a new tab)</span>
    </a>
  );
}

export function AboutPage() {
  const meta = useMeta();

  return (
    <>
      <PageHeader
        title="About"
        subtitle={
          meta.data
            ? `Version ${meta.data.version} · up for ${formatSeconds(meta.data.uptimeSeconds)} · ${meta.data.retainedScans} of ${meta.data.maxRetainedScans} scans retained`
            : 'A learning-focused web vulnerability scanner'
        }
      />
      <div className="grid gap-6 lg:grid-cols-2">
        <Card title="What it does">
          <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
            The scanner crawls a target site and checks it for common weaknesses: missing HTTP security
            headers, reflected cross-site scripting in forms, POST forms without CSRF tokens, and outdated or
            end-of-life JavaScript libraries with known CVEs. Each finding is mapped to the OWASP Top 10
            (2021) and explained with a remediation. Results are kept in memory and reset when the scanner
            restarts.
          </p>
        </Card>

        <Card title="Legal use">
          <div className="flex gap-3">
            <Scale className="mt-0.5 size-5 shrink-0 text-amber-500" aria-hidden="true" />
            <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
              For education only. Only scan applications you own or have explicit written permission to test.
              Scanning systems without permission is illegal in many countries. This instance can only scan
              the targets its operator configured, starting with a deliberately vulnerable demo site.
            </p>
          </div>
        </Card>

        <Card title="Safety model" className="lg:col-span-2">
          <ul className="grid gap-5 md:grid-cols-2">
            <Point
              icon={<ShieldCheck className="size-5" aria-hidden="true" />}
              title="Allow-listed targets only"
            >
              Scans are requested by target name from a list configured on the server. There is no way to
              enter a URL, in the UI or the API.
            </Point>
            <Point icon={<Lock className="size-5" aria-hidden="true" />} title="Demo site is internal">
              The built-in vulnerable demo is served only to the scanner itself over loopback; everyone else
              gets a 404.
            </Point>
            <Point icon={<Network className="size-5" aria-hidden="true" />} title="SSRF protection">
              Every request, redirect and crawled link stays on the target&apos;s origin and path, and
              private, loopback, link-local and cloud-metadata addresses (169.254.169.254) are blocked.
            </Point>
            <Point
              icon={<ShieldCheck className="size-5" aria-hidden="true" />}
              title="Limits and safe output"
            >
              30 pages per scan, timeouts, a per-client rate limit, a cap on concurrent scans, and every
              result shown as text under a strict Content-Security-Policy.
            </Point>
          </ul>
        </Card>

        <Card title="OWASP Top 10 (2021) mapping" className="lg:col-span-2">
          <div className="overflow-x-auto">
            <table className="w-full min-w-[560px] text-sm">
              <caption className="sr-only">Which OWASP Top 10 categories the scanner checks</caption>
              <thead className="border-b border-slate-200 text-left text-xs tracking-wide text-slate-500 dark:text-slate-400 uppercase dark:border-slate-800">
                <tr>
                  <th scope="col" className="px-3 py-2">
                    Category
                  </th>
                  <th scope="col" className="px-3 py-2">
                    What the scanner checks
                  </th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800/70">
                {OWASP_TOP_10.map((c) => (
                  <tr key={c.id}>
                    <td className="px-3 py-2">
                      <ExtLink href={c.url}>{`${c.id} ${c.name}`}</ExtLink>
                    </td>
                    <td className={`px-3 py-2 ${c.coverage ? '' : 'text-slate-500 dark:text-slate-400'}`}>
                      {c.coverage ?? 'Not covered yet'}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>

        <Card title="Source code" className="lg:col-span-2">
          <p className="flex items-center gap-2 text-sm">
            <Code className="size-4" aria-hidden="true" />
            <ExtLink href={GITHUB_URL}>Samahith72/web-vulnerable-scanner</ExtLink>
            <span className="text-slate-500 dark:text-slate-400">· MIT licensed</span>
          </p>
        </Card>
      </div>
    </>
  );
}
