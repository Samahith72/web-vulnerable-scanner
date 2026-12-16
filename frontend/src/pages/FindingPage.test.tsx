import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { completedScan, XSS_PAYLOAD } from '../test/fixtures';
import { renderRoute } from '../test/render';
import { db } from '../test/server';

const ID = completedScan().id;

describe('Finding page', () => {
  it('shows the finding with an OWASP link, the URL as text and an evidence placeholder', async () => {
    db.scans.set(ID, completedScan());

    const { container } = renderRoute(`/scans/${ID}/findings/1`);

    expect(await screen.findByRole('heading', { name: 'Reflected XSS' })).toBeInTheDocument();
    const owasp = screen.getByRole('link', { name: /A03/ });
    expect(owasp.getAttribute('href')).toMatch(/^https:\/\/owasp\.org\//);
    expect(owasp).toHaveAttribute('rel', expect.stringContaining('noopener'));

    // The demo's loopback origin is dropped for display; the payload stays as text.
    expect(screen.getByText(`/demo/search?q=${XSS_PAYLOAD}`)).toBeInTheDocument();
    expect(screen.queryByText(/127\.0\.0\.1/)).toBeNull();
    expect(screen.queryByRole('link', { name: /127\.0\.0\.1/ })).toBeNull();
    expect(container.querySelector('script')).toBeNull();

    expect(screen.getByText(/available after (the )?scan engine upgrade/i)).toBeInTheDocument();
    expect(screen.getByText('Encode output for its HTML context.')).toBeInTheDocument();
  });

  it('shows a not-found state for an unknown finding', async () => {
    db.scans.set(ID, completedScan());

    renderRoute(`/scans/${ID}/findings/99`);

    expect(await screen.findByText('This finding is not available')).toBeInTheDocument();
  });
});
