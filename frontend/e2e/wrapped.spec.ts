import {
  attendPastEvents,
  expect,
  fakeModelCalls,
  newAccount,
  overloadModel,
  signIn,
  test,
  unique,
} from './support/app';
import { Page } from '@playwright/test';

async function newAttendee(page: Page): Promise<void> {
  const account = newAccount();
  const created = await page.request.post('/api/auth/register', {
    data: { name: 'Wrapped Tester', ...account },
  });
  expect(created.ok()).toBeTruthy();
  attendPastEvents(account.email, [unique('Hike'), unique('Climb'), unique('Picnic')]);
  await signIn(page, account);
}

test.afterEach(() => overloadModel(false));

test('the wrapped is written once and survives leaving the page', async ({ page }) => {
  await newAttendee(page);
  await page.getByRole('link', { name: 'Your Wrapped' }).click();

  await expect(page.locator('.story h1')).toHaveText('Your outdoor year');
  for (const heading of ['The explorer', 'By the numbers', 'Remember this']) {
    await page.getByRole('button', { name: 'Next page' }).click();
    await expect(page.locator('.story h2')).toHaveText(heading);
  }
  await expect(page.locator('.story .events li')).toHaveCount(1);

  const before = await fakeModelCalls();
  await page.locator('a[href="/discover"]').first().click();
  await page.getByRole('link', { name: 'Your Wrapped' }).click();
  await expect(page.locator('.story h1')).toBeVisible();
  expect((await fakeModelCalls()).wrapped).toBe(before.wrapped);
});

test('an overloaded model shows an error, and trying again works', async ({ page }) => {
  await newAttendee(page);
  await overloadModel(true);
  await page.getByRole('link', { name: 'Your Wrapped' }).click();
  // Google's library retries an overloaded model a few times before giving up.
  await expect(page.locator('app-error-state')).toContainText('could not be generated', { timeout: 60_000 });

  await overloadModel(false);
  await page.getByRole('button', { name: 'Try again' }).click();
  await expect(page.locator('.story h1')).toHaveText('Your outdoor year');
});

test('a person with too few events is told what is missing', async ({ page }) => {
  const account = newAccount();
  await page.request.post('/api/auth/register', { data: { name: 'Newcomer', ...account } });
  await signIn(page, account);

  await page.getByRole('link', { name: 'Your Wrapped' }).click();

  await expect(page.locator('app-error-state')).toContainText('Attend at least 3 events');
});
