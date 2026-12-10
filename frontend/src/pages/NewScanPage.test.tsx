import { screen, waitFor } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { renderRoute } from '../test/render';

describe('New scan page', () => {
  it('lists targets with descriptions and keeps the Full profile disabled', async () => {
    renderRoute('/scans/new');

    expect(await screen.findByText('Built-in deliberately vulnerable shop')).toBeInTheDocument();
    expect(screen.getByText('Damn Vulnerable Web Application lab')).toBeInTheDocument();
    expect(screen.getByRole('radio', { name: /Full/ })).toBeDisabled();
    expect(screen.getByRole('radio', { name: /Quick/ })).toBeChecked();
    expect(screen.getAllByText(/coming soon/i).length).toBeGreaterThan(0);
  });

  it('starts a scan of the chosen target', async () => {
    const { user, router } = renderRoute('/scans/new');

    await user.click(await screen.findByRole('radio', { name: /dvwa/ }));
    await user.click(screen.getByRole('button', { name: 'Start scan' }));

    await waitFor(() => {
      expect(router.state.location.pathname).toMatch(/^\/scans\/[0-9a-f-]{36}$/);
    });
  });
});
