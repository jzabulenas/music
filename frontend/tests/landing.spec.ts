import { expect, test } from '@playwright/test';

import { loginAs } from './helpers/auth';

function uniqueEmail(): string {
  return `landing-${crypto.randomUUID().slice(0, 8)}@e2e.test`;
}

test('landing page shows hero, features, and call to action for a guest', async ({ page }) => {
  await page.goto('/');

  await expect(page.getByRole('heading', { name: 'MusicDiscover', level: 1 })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'What you can do' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'How it works' })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Get started' })).toBeVisible();
});

test('guest clicking the call to action is taken to the login page', async ({ page }) => {
  await page.goto('/');
  await page.getByRole('link', { name: 'Get started' }).click();

  await expect(page).toHaveURL(/\/login/);
});

test('signed-in user sees a call to action that opens the app', async ({ page }) => {
  await loginAs(page, uniqueEmail());
  await page.goto('/');

  const cta = page.getByRole('link', { name: 'Open the app' });

  await expect(cta).toBeVisible();
  await cta.click();
  await expect(page).toHaveURL(/\/app\/artists/);
});
