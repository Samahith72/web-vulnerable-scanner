import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { renderRoute } from '../test/render';

describe('About and not-found pages', () => {
  it('explains the safety model and shows the version', async () => {
    renderRoute('/about');

    expect(await screen.findByText(/Version 2\.0\.0-test/)).toBeInTheDocument();
    expect(screen.getByText('Allow-listed targets only')).toBeInTheDocument();
    expect(screen.getByText('Legal use')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Samahith72\/web-vulnerable-scanner/ })).toHaveAttribute(
      'href',
      'https://github.com/Samahith72/web-vulnerable-scanner',
    );
  });

  it('shows a not-found page for unknown routes', async () => {
    renderRoute('/nope');

    expect(await screen.findByText('Page not found')).toBeInTheDocument();
  });
});
