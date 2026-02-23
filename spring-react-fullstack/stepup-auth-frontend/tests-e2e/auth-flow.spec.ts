import { test, expect } from '@playwright/test';

test('login -> authorize safe -> approved', async ({ page }) => {
  await page.route('**/api/public/login', async (route) => {
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({ userId: '11111111-1111-1111-1111-111111111111', token: 'jwt-token' })
    });
  });

  await page.route('**/api/transactions/authorize', async (route) => {
    const req = await route.request().postDataJSON();
    if (!req?.actionType || !req?.amount) {
      await route.fulfill({ status: 400, body: 'bad request' });
      return;
    }
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({
        decision: 'APPROVED',
        decisionId: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
        riskScore: 10,
        riskLevel: 'LOW',
        challengeId: null,
        otpPreview: null
      })
    });
  });

  await page.goto('/login');
  await page.getByTestId('login-username').fill('demo');
  await page.getByTestId('login-password').fill('demo12345');
  await page.getByTestId('login-submit').click();

  await expect(page).toHaveURL(/\/authorize/);

  await page.getByTestId('auth-submit').click();

  await expect(page.getByText('Decision: APPROVED')).toBeVisible();
  await expect(page.getByText(/Risk: LOW/)).toBeVisible();
});

test('authorize risky -> step-up required -> verify otp', async ({ page }) => {
  await page.addInitScript(() => {
    localStorage.setItem('stepup_auth_token_v1', 'jwt-token');
    localStorage.setItem('stepup_auth_uid_v1', '11111111-1111-1111-1111-111111111111');
  });

  await page.route('**/api/transactions/authorize', async (route) => {
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({
        decision: 'STEP_UP_REQUIRED',
        decisionId: 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
        riskScore: 90,
        riskLevel: 'HIGH',
        challengeId: 'cccccccc-cccc-cccc-cccc-cccccccccccc',
        otpPreview: '123456'
      })
    });
  });

  await page.route('**/api/stepup/*/verify', async (route) => {
    const body = await route.request().postDataJSON();
    if (body?.otp !== '123456') {
      await route.fulfill({
        status: 401,
        contentType: 'application/json',
        body: JSON.stringify({ status: 401, message: 'Invalid OTP' })
      });
      return;
    }
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({ status: 'VERIFIED', decisionId: 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb' })
    });
  });

  await page.goto('/authorize');
  await page.getByTestId('auth-amount').fill('5000.00');
  await page.getByTestId('auth-country').fill('US');
  await page.getByTestId('auth-deviceId').fill('device-new-999');
  await page.getByTestId('auth-submit').click();

  await expect(page.getByText('Decision: STEP_UP_REQUIRED')).toBeVisible();
  await page.getByTestId('go-verify').click();
  await expect(page).toHaveURL(/\/stepup\/cccccccc-cccc-cccc-cccc-cccccccccccc\/verify/);

  await page.getByTestId('verify-otp').fill('123456');
  await page.getByTestId('verify-submit').click();

  await expect(page).toHaveURL(/\/authorize/);
});
