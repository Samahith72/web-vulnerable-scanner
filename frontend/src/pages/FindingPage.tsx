import { ExternalLink, FlaskConical } from 'lucide-react';
import type { ReactNode } from 'react';
import { Link, useParams } from 'react-router';
import { useFinding } from '../api/queries';
import { SeverityBadge } from '../components/Badges';
import { Card } from '../components/Card';
import { PageHeader } from '../components/PageHeader';
import { ErrorState, LoadingState } from '../components/States';
import { shortId } from '../lib/format';

function Field({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="grid gap-1 sm:grid-cols-[10rem_1fr] sm:gap-4">
      <dt className="text-sm font-medium text-slate-500 dark:text-slate-400">{label}</dt>
      <dd className="min-w-0 text-sm">{children}</dd>
    </div>
  );
}

export function FindingPage() {
  const { scanId = '', findingId = '' } = useParams();
  const id = Number(findingId);
  const finding = useFinding(scanId, id);

  const breadcrumb = (
    <>
      <Link to="/history" className="hover:underline">
        History
      </Link>
      <span aria-hidden="true"> / </span>
      <Link to={`/scans/${scanId}`} className="hover:underline">
        Scan {shortId(scanId)}
      </Link>
      <span aria-hidden="true"> / </span>
      <span>Finding {findingId}</span>
    </>
  );

  if (finding.isLoading) return <LoadingState label="Loading finding…" />;
  if (finding.isError || !finding.data) {
    return (
      <>
        <PageHeader title="Finding not found" breadcrumb={breadcrumb} />
        <ErrorState
          error={finding.error ?? new Error('This finding does not exist.')}
          title="This finding is not available"
          onRetry={() => void finding.refetch()}
        />
      </>
    );
  }

  const f = finding.data;
  return (
    <>
      <PageHeader
        title={f.check}
        subtitle={<SeverityBadge severity={f.severity} />}
        breadcrumb={breadcrumb}
      />
      <div className="space-y-6">
        <Card>
          <dl className="space-y-4">
            <Field label="Severity">
              <SeverityBadge severity={f.severity} />
            </Field>
            <Field label="OWASP category">
              {f.owasp ? (
                <a
                  href={f.owasp.url}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex items-center gap-1 text-emerald-700 hover:underline dark:text-emerald-400"
                >
                  {`${f.owasp.id} ${f.owasp.name}`}
                  <ExternalLink className="size-3.5" aria-hidden="true" />
                  <span className="sr-only">(opens owasp.org in a new tab)</span>
                </a>
              ) : (
                '—'
              )}
            </Field>
            <Field label="CWE">
              {f.cwe ?? (
                <span className="text-slate-500 dark:text-slate-400">
                  Not mapped yet. CWE ids arrive with the scan engine upgrade.
                </span>
              )}
            </Field>
            <Field label="Affected URL">
              {/* Text only: never a link to the scanned site. */}
              <code className="block rounded-md bg-slate-100 px-2 py-1 font-mono text-xs break-all dark:bg-slate-800">
                {f.displayUrl ?? '—'}
              </code>
            </Field>
          </dl>
        </Card>

        <Card title="Description">
          <p className="text-sm leading-relaxed break-words whitespace-pre-line">{f.description}</p>
        </Card>

        <Card title="Remediation">
          <p className="text-sm leading-relaxed whitespace-pre-line text-emerald-800 dark:text-emerald-300">
            {f.recommendation}
          </p>
        </Card>

        <Card title="Evidence">
          {f.evidence ? (
            <div className="space-y-3">
              <pre className="overflow-x-auto rounded-md bg-slate-100 p-3 font-mono text-xs dark:bg-slate-800">
                {f.evidence.request ?? ''}
              </pre>
              <pre className="overflow-x-auto rounded-md bg-slate-100 p-3 font-mono text-xs dark:bg-slate-800">
                {f.evidence.response ?? ''}
              </pre>
            </div>
          ) : (
            <p className="flex items-center gap-2 text-sm text-slate-500 dark:text-slate-400">
              <FlaskConical className="size-4" aria-hidden="true" />
              Evidence (request and response) will be available after the scan engine upgrade.
            </p>
          )}
        </Card>
      </div>
    </>
  );
}
