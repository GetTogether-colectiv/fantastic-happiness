import { ALEXANDRA, admin, expect, newAccount, signIn, test } from './support/app';

test('a visitor registers, signs out and signs back in', async ({ page }) => {
  const account = newAccount();
  await page.goto('/register');
  await page.locator('#register-name').fill('End To End');
  await page.locator('#register-email').fill(account.email);
  await page.locator('#register-password').fill(account.password);
  await page.locator('#register-confirmation').fill(account.password);
  await page.locator('button.submit').click();
  await expect(page).not.toHaveURL(/\/register/);
  if (page.url().includes('/login')) await signIn(page, account);

  await page.goto('/profile');
  await page.getByRole('button', { name: 'Log out' }).click();
  await page.goto('/discover');
  await expect(page).toHaveURL(/\/login/);

  await signIn(page, account);
});

test('a wrong password keeps the visitor out', async ({ page }) => {
  await page.goto('/login');
  await page.locator('#login-email').fill(ALEXANDRA.email);
  await page.locator('#login-password').fill('not-the-password');
  await page.getByRole('button', { name: 'Sign in' }).click();

  await expect(page.getByRole('alert')).toBeVisible();
  await expect(page).toHaveURL(/\/login/);
});

test('only an admin can reach the review queue', async ({ openAs }) => {
  const user = await openAs(ALEXANDRA);
  await expect(user.locator('a[href="/admin/review"]')).toHaveCount(0);
  await user.goto('/admin/review');
  await expect(user).toHaveURL(/\/discover/);

  const reviewer = await openAs(admin());
  await reviewer.goto('/admin/review');
  await expect(reviewer).toHaveURL(/\/admin\/review/);
});
