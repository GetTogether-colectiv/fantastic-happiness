import { Page } from '@playwright/test';
import {
  ALEXANDRA,
  CATALIN,
  admin,
  createEvent,
  expect,
  expectHidden,
  expectPublished,
  test,
  unique,
} from './support/app';

const SHORTENED_LINK = 'https://bit.ly/e2e-tickets';

const queued = (page: Page, title: string) => page.locator('article.item', { hasText: title });

async function openQueue(page: Page, title: string): Promise<void> {
  await expect(async () => {
    await page.goto('/admin/review');
    await expect(queued(page, title)).toBeVisible({ timeout: 3_000 });
  }).toPass({ timeout: 30_000 });
}

test('an ordinary event is published and anyone can join it', async ({ openAs }) => {
  const organizer = await openAs(ALEXANDRA);
  const title = unique('Jazz on the lawn');
  const address = await createEvent(organizer, title, 'https://tickets.example.com/jazz');
  await expectPublished(organizer, address);

  const guest = await openAs(CATALIN);
  await guest.goto(address);
  await expect(guest.getByRole('heading', { name: title })).toBeVisible();
  await guest.getByRole('button', { name: 'I want to go' }).click();
  await expect(guest.getByRole('button', { name: 'Leave event' })).toBeVisible();
  await guest.goto('/my-events');
  await expect(guest.getByText(title)).toBeVisible();

  await guest.goto(address);
  await guest.getByRole('button', { name: 'Leave event' }).click();
  await guest.getByRole('button', { name: 'Yes, leave' }).click();
  await expect(guest.getByRole('button', { name: 'I want to go' })).toBeVisible();
});

test('a suspicious event stays hidden until an admin approves it', async ({ openAs }) => {
  const organizer = await openAs(ALEXANDRA);
  const title = unique('Cheap tickets');
  const address = await createEvent(organizer, title, SHORTENED_LINK);
  await expect(organizer.locator('.review-banner')).toContainText('Under review');

  const guest = await openAs(CATALIN);
  await expectHidden(guest, address);

  const reviewer = await openAs(admin());
  await openQueue(reviewer, title);
  await expect(queued(reviewer, title)).toContainText('looks like spam');
  // The admin reads a suspicious link, and can't open it by accident.
  await expect(queued(reviewer, title)).toContainText(SHORTENED_LINK);
  await expect(reviewer.locator(`a[href="${SHORTENED_LINK}"]`)).toHaveCount(0);
  await queued(reviewer, title).getByRole('button', { name: 'Approve' }).click();
  await expect(queued(reviewer, title)).toHaveCount(0);

  await expectPublished(guest, address);
});

test('a rejected event shows its organizer the reason', async ({ openAs }) => {
  const organizer = await openAs(ALEXANDRA);
  const title = unique('E2E-SPAM offer');
  await createEvent(organizer, title);

  const reviewer = await openAs(admin());
  await openQueue(reviewer, title);
  await queued(reviewer, title).getByRole('textbox').fill('No advertising here');
  await queued(reviewer, title).getByRole('button', { name: 'Reject' }).click();
  await expect(queued(reviewer, title)).toHaveCount(0);

  await organizer.goto('/my-events');
  await organizer.getByRole('tab', { name: 'Created by me' }).click();
  const created = organizer.locator('a.created', { hasText: title });
  await expect(created).toContainText('Rejected');
  await expect(created).toContainText('No advertising here');
});

test('changing the ticket link of a published event checks it again', async ({ openAs }) => {
  const organizer = await openAs(ALEXANDRA);
  const title = unique('Open air concert');
  const address = await createEvent(organizer, title, 'https://tickets.example.com/concert');
  await expectPublished(organizer, address);

  await organizer.goto(`${address}/edit`);
  await expect(organizer.locator('#title')).toHaveValue(title);
  await organizer.locator('#ticketUrl').fill(SHORTENED_LINK);
  await organizer.locator('button.submit').click();
  await expect(organizer.locator('.review-banner')).toContainText('Under review');

  const guest = await openAs(CATALIN);
  await expectHidden(guest, address);
});
