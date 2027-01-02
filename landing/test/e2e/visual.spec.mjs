import { test, expect } from '@playwright/test';
import { guardExternalRequests } from '@pyrlyn/landing-kit/playwright';

// The kit supplies the reviewed desktop/mobile, light/dark fixture and strict
// baseline comparison. RTOK's reduced-motion canvas is genuinely deterministic.
test('RTOK final artifact @visual', async ({ page, context, baseURL }, info) => {
  await guardExternalRequests(context, baseURL);
  await page.goto('/', { waitUntil: 'load' });
  await expect(page.locator('html')).toHaveCSS('color-scheme', info.project.use.colorScheme);
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  await page.evaluate(async () => {
    await document.fonts.ready;
    await Promise.all([...document.images].filter(image => image.getClientRects().length)
      .map(image => image.decode()));
  });
  await expect(page).toHaveScreenshot('rtok.png', {fullPage:true});
});
