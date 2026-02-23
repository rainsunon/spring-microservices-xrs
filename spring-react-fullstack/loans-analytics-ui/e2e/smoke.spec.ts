import { test, expect } from '@playwright/test';

test('dashboard loads and navigation works', async ({ page }) => {
  // Mock runs endpoint so UI is testable without backend.
  await page.route('**/api/admin/runs**', async route => {
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify([
        { id: 'run-1', as_of_date: '2026-01-22', status: 'SUCCESS', started_at: '2026-01-23T08:00:00Z', finished_at: '2026-01-23T08:00:10Z', error_message: null }
      ]),
    });
  });

  await page.goto('/');
  await expect(page.getByText('Recent runs')).toBeVisible();

  // await page.getByRole('link', { name: 'Ingest', exact: true }).click();
  await page.getByTestId('nav-ingest').click();
  await expect(page.getByText('Ingest snapshots + generate delta')).toBeVisible();

  // await page.getByRole('link', { name: 'Runs' }).click();
  await page.getByTestId('nav-runs').click();
  await expect(page.getByText('Results')).toBeVisible();
  await expect(page.getByText('2026-01-22')).toBeVisible();
});
