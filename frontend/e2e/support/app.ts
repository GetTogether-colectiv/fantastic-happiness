import { execFileSync } from 'node:child_process';
import { randomUUID } from 'node:crypto';
import { Browser, Page, expect, test as base } from '@playwright/test';
import { ADMIN_EMAIL, DATABASE_CONTAINER, FAKE_AI_URL } from './ports';

const SEEDED_PASSWORD = 'password1';

export interface Account {
  email: string;
  password: string;
}

export const ALEXANDRA: Account = { email: 'alexandra.pop@gettogether.test', password: SEEDED_PASSWORD };
export const CATALIN: Account = { email: 'catalin.enache@gettogether.test', password: SEEDED_PASSWORD };
export const admin = (): Account => ({ email: ADMIN_EMAIL, password: process.env['E2E_ADMIN_PASSWORD']! });
export const newAccount = (): Account => ({
  email: `e2e-${randomUUID()}@gettogether.test`,
  password: `Aa1!${randomUUID()}`,
});

export const unique = (title: string): string => `${title} ${randomUUID().slice(0, 8)}`;

export const test = base.extend<{ openAs: (account: Account) => Promise<Page> }>({
  /** A signed-in page in its own browser context, so several people can be followed at once. */
  openAs: async ({ browser }: { browser: Browser }, use) => {
    const opened: Page[] = [];
    await use(async (account) => {
      const page = await (await browser.newContext()).newPage();
      opened.push(page);
      await offline(page);
      await signIn(page, account);
      return page;
    });
    await Promise.all(opened.map((page) => page.context().close()));
  },
  page: async ({ page }, use) => {
    await offline(page);
    await use(page);
  },
});

export { expect };

/** Map tiles come from a public server the tests have no business calling. */
async function offline(page: Page): Promise<void> {
  await page.route(/tile\.openstreetmap\.org/, (route) => route.abort());
}

export async function signIn(page: Page, account: Account): Promise<void> {
  await page.goto('/login');
  await page.locator('#login-email').fill(account.email);
  await page.locator('#login-password').fill(account.password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page).not.toHaveURL(/\/login/);
}

function daysFromNow(days: number): string {
  const date = new Date(Date.now() + days * 24 * 60 * 60 * 1000);
  return date.toLocaleDateString('en-GB', { day: '2-digit', month: '2-digit', year: 'numeric' });
}

/** Creates an event through the form and returns the address of its page. */
export async function createEvent(page: Page, title: string, ticketUrl = ''): Promise<string> {
  await page.goto('/events/new');
  await page.locator('#title').fill(title);
  await page.locator('#description').fill('An afternoon on the lawn, bring a blanket.');
  await page.locator('#category').selectOption('MUSIC');
  for (const [end, time] of [['starts', '15:00'], ['ends', '18:00']]) {
    await page.locator(`#${end}AtDate`).fill(daysFromNow(30));
    await page.locator(`#${end}AtDate`).press('Tab');
    await page.locator(`#${end}AtTime`).fill(time);
    await page.locator(`#${end}AtTime`).press('Tab');
  }
  await page.locator('#locationName').fill('Central Park');
  await page.locator('#city').fill('Cluj-Napoca');
  await page.locator('#ticketUrl').fill(ticketUrl);
  await page.locator('button.submit').click();
  await expect(page).toHaveURL(/\/events\/\d+$/);
  return new URL(page.url()).pathname;
}

/** Reloads until the background check has made up its mind. */
export async function expectPublished(page: Page, address: string): Promise<void> {
  await expect(async () => {
    await page.goto(address);
    await expect(page.getByRole('heading', { level: 2 }).first()).toBeVisible({ timeout: 3_000 });
    await expect(page.locator('.review-banner')).toHaveCount(0, { timeout: 1_000 });
  }).toPass({ timeout: 30_000 });
}

export async function expectHidden(page: Page, address: string): Promise<void> {
  await page.goto(address);
  await expect(page.getByText("This event doesn't exist")).toBeVisible();
}

export async function fakeModelCalls(): Promise<{ moderation: number; wrapped: number }> {
  return (await fetch(`${FAKE_AI_URL}/__calls`)).json();
}

export async function overloadModel(value: boolean): Promise<void> {
  await fetch(`${FAKE_AI_URL}/__overloaded?value=${value}`);
}

/** The app can't create events that already happened, so they are written straight to the database. */
export function attendPastEvents(email: string, titles: string[]): void {
  const rows = titles.map((title, index) => `('${title}', ${index + 1})`).join(', ');
  execFileSync('docker', [
    'exec', DATABASE_CONTAINER, 'psql', '-U', 'gettogether', '-d', 'gettogether', '-v', 'ON_ERROR_STOP=1', '-c',
    `WITH person AS (SELECT id FROM users WHERE email = '${email}'),
     created AS (
       INSERT INTO events (title, category, starts_at, ends_at, city, location_name, organizer_id, status)
       SELECT title, 'OUTDOORS', start, start + interval '3 hours', 'Cluj-Napoca', 'Park', person.id, 'PUBLISHED'
       FROM person, (VALUES ${rows}) AS wanted(title, day),
            LATERAL (SELECT date_trunc('year', now() - interval '1 month') + day * interval '1 day' AS start) dates
       RETURNING id, organizer_id)
     INSERT INTO participations (user_id, event_id, status) SELECT organizer_id, id, 'GOING' FROM created`,
  ]);
}
