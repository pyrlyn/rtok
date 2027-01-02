import { test, expect } from '@playwright/test';
import { guardExternalRequests } from '@pyrlyn/landing-kit/playwright';

test.beforeEach(async ({context, baseURL}) => {
  await guardExternalRequests(context, baseURL);
});

test('the served artifact has the expected canonical and robots policy', async ({ page }) => {
  await page.goto('/');
  if (process.env.SITE_URL) {
    await expect(page.locator('link[rel=canonical]')).toHaveAttribute('href', new URL('/', process.env.SITE_URL).href);
    await expect(page.locator('meta[name=robots]')).toHaveCount(0);
  } else {
    await expect(page.locator('meta[name=robots]')).toHaveAttribute('content', 'noindex, nofollow');
    await expect(page.locator('link[rel=canonical]')).toHaveCount(0);
  }
});


test('static landing content works without JavaScript', async ({ browser, baseURL }) => {
  const context = await browser.newContext({ baseURL, javaScriptEnabled: false });
  try {
    await guardExternalRequests(context, baseURL);
    const page = await context.newPage();
    await page.goto('/');
    await expect(page.getByRole('heading', {level: 1})).toContainText('A filter between');
    await expect(page.getByRole('heading', {name:'MCP server'})).toBeVisible();
    await expect(page.getByRole('heading', {name:'API proxy'})).toBeVisible();
    await expect(page.locator('a.brand').first().locator('[data-design-slot=header] img:visible')).toHaveCount(1);
    await expect(page.locator('a.github')).toHaveAttribute('href','https://github.com/pyrlyn/rtok');
    await page.getByRole('link', {name:/Install RTOK/}).click();
    await expect(page).toHaveURL(/#install$/);
    await expect(page.locator('#brew-command')).toContainText('brew install pyrlyn/tap/rtok');
    await expect(page.locator('#brew-linux')).toContainText('brew install pyrlyn/tap/rtok');
  } finally {
    await context.close();
  }
});

test('mobile follows system dark mode and stays still under reduced motion', async ({ page }) => {
  await page.setViewportSize({width:390,height:844});
  await page.emulateMedia({colorScheme:'dark',reducedMotion:'reduce'});
  await page.addInitScript(() => {
    const raf = window.requestAnimationFrame.bind(window);
    window.requestAnimationFrame = callback => {
      window.__rtokFrames = (window.__rtokFrames ?? 0) + 1;
      return raf(callback);
    };
  });
  await page.goto('/');
  await expect(page.locator('#theme')).toHaveValue('system');
  await expect(page.locator('html')).toHaveCSS('color-scheme','dark');
  await expect(page.locator('html')).toHaveCSS('scroll-behavior','auto');
  await expect(page.getByRole('button',{name:'Pause motion'})).toBeHidden();
  expect(await page.locator('canvas').evaluate(el => el.toDataURL().length)).toBeGreaterThan(2_000);
  expect(await page.evaluate(() => window.__rtokFrames ?? 0)).toBe(0);
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(390);
  await page.keyboard.press('Tab');
  await expect(page.getByText('Skip to content')).toBeFocused();
});

test('theme persists and the backdrop can be paused', async ({ page }) => {
  await page.emulateMedia({colorScheme:'light',reducedMotion:'no-preference'});
  await page.goto('/');
  await expect(page.locator('html')).toHaveCSS('color-scheme','light');
  await page.getByLabel('Color theme').selectOption('dark');
  await expect(page.locator('html')).toHaveCSS('color-scheme','dark');
  await page.getByRole('button',{name:'Pause motion'}).click();
  await expect(page.getByRole('button',{name:'Resume motion'})).toBeVisible();
  await page.reload();
  await expect(page.getByLabel('Color theme')).toHaveValue('dark');
  await expect(page.locator('html')).toHaveCSS('color-scheme','dark');
  await page.getByRole('button',{name:'Resume motion'}).click();
  await expect(page.getByRole('button',{name:'Pause motion'})).toBeVisible();
});

test('copy sends the published Homebrew instructions to the clipboard', async ({ page }) => {
  await page.addInitScript(() => {
    Object.defineProperty(navigator,'clipboard',{value:{
      writeText: async text => { window.__copied = text; },
    }});
  });
  await page.goto('/#install');
  await page.getByRole('button',{name:'Copy Homebrew commands'}).click();
  await expect(page.getByText('Commands copied.')).toBeVisible();
  const content = await page.locator('#brew-command').textContent();
  expect(await page.evaluate(() => window.__copied)).toBe(content);
  expect(content).toContain('brew install pyrlyn/tap/rtok');
});

for (const width of [320,390,768,1024,1440]) {
  for (const scheme of ['light','dark']) test(`responsive ${width} ${scheme}: assets, structure, install and no overflow`, async ({page}) => {
    await page.setViewportSize({width,height:900});
    await page.emulateMedia({colorScheme:scheme,reducedMotion:'reduce'});
    const errors=[];page.on('pageerror', e=>errors.push(e.message));
    await page.goto('/');
    await expect(page.locator('html')).toHaveCSS('color-scheme',scheme);
    await expect(page.getByRole('heading',{level:1})).toContainText('A filter between');
    expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBe(width);
    await expect(page.getByRole('heading',{name:'Windows',exact:true})).toBeVisible();
    await expect(page.getByText('irm https://rtok.dev/install.ps1 | iex',{exact:false})).toBeVisible();
    const images = await page.locator('[data-design-slot] img:visible').evaluateAll(els=>els.map(i=>({loaded:i.complete&&i.naturalWidth>0,width:i.width,height:i.height,nw:i.naturalWidth,nh:i.naturalHeight})));
    expect(images.length).toBeGreaterThanOrEqual(15);expect(images.every(i=>i.loaded&&i.width===i.nw&&i.height===i.nh)).toBeTruthy();
    await expect(page.getByRole('button',{name:'Play pipeline'})).toBeHidden();
    expect(errors).toEqual([]);
  });
}
test('desktop pipeline playback and section links work; mobile remains static',async({page})=>{
  await page.setViewportSize({width:1440,height:900});await page.emulateMedia({reducedMotion:'no-preference'});await page.goto('/');
  const play=page.getByRole('button',{name:/Play pipeline/});await expect(play).toBeVisible();await play.click();await expect(page.locator('[data-stage="0"]')).toHaveAttribute('data-active','true');await expect(page.locator('[data-stage="1"]')).toHaveAttribute('data-active','true');await expect(page.locator('[data-stage="2"]')).toHaveAttribute('data-active','true');await expect(play).toBeVisible();
  await page.getByRole('link',{name:'Benchmarks',exact:true}).click();await expect(page).toHaveURL(/#evidence$/);await page.getByRole('link',{name:'How it works',exact:true}).click();await expect(page).toHaveURL(/#how$/);
  await page.setViewportSize({width:390,height:844});await expect(play).toBeHidden();await expect(page.getByText('Static on mobile. All stages are shown.')).toBeVisible();
});
