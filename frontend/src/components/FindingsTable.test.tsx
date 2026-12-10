import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { describe, expect, it } from 'vitest';
import { FINDINGS } from '../test/fixtures';
import { FindingsTable } from './FindingsTable';

function renderTable() {
  const router = createMemoryRouter([
    { path: '/', element: <FindingsTable scanId="s1" findings={FINDINGS} /> },
  ]);
  render(<RouterProvider router={router} />);
  return userEvent.setup();
}

const checks = () =>
  within(screen.getByRole('table'))
    .getAllByRole('row')
    .slice(1)
    .map((row) => within(row).getAllByRole('cell')[1]?.textContent);

describe('FindingsTable', () => {
  it('sorts by severity first and toggles direction', async () => {
    const user = renderTable();

    expect(checks()).toEqual(['Reflected XSS', 'Missing CSRF Token', 'Missing Security Header']);

    await user.click(screen.getByRole('button', { name: /Severity/ }));
    expect(checks()).toEqual(['Missing Security Header', 'Missing CSRF Token', 'Reflected XSS']);
    expect(screen.getByRole('columnheader', { name: /Severity/ })).toHaveAttribute('aria-sort', 'descending');
  });

  it('sorts by check name', async () => {
    const user = renderTable();

    await user.click(screen.getByRole('button', { name: /Check/ }));

    expect(checks()).toEqual(['Missing CSRF Token', 'Missing Security Header', 'Reflected XSS']);
  });

  it('links each check to its finding page', () => {
    renderTable();

    expect(screen.getByRole('link', { name: 'Reflected XSS' })).toHaveAttribute(
      'href',
      '/scans/s1/findings/1',
    );
  });
});
