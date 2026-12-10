import { screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { completedScan, runningScan } from '../test/fixtures';
import { renderRoute } from '../test/render';
import { db } from '../test/server';

describe('History page', () => {
  it('lists scans, filters by status and keeps compare disabled', async () => {
    db.scans.set('a', completedScan({ id: 'aaaaaaaa-0000-4000-8000-000000000000' }));
    db.scans.set('b', runningScan({ id: 'bbbbbbbb-0000-4000-8000-000000000000', targetName: 'dvwa' }));

    const { user } = renderRoute('/history');

    const table = await screen.findByRole('table');
    expect(within(table).getAllByRole('row')).toHaveLength(3);
    expect(screen.getByRole('button', { name: /compare/i })).toBeDisabled();

    await user.selectOptions(screen.getByRole('combobox', { name: /status/i }), 'RUNNING');

    await waitFor(() => {
      expect(within(screen.getByRole('table')).getAllByRole('row')).toHaveLength(2);
    });
  });

  it('shows an empty state', async () => {
    renderRoute('/history');

    expect(await screen.findByText('No scans yet')).toBeInTheDocument();
  });
});
