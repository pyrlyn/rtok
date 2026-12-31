import { defineConfig, devices } from '@playwright/test';

const url = 'http://127.0.0.1:4319';
const executablePath = process.env.PLAYWRIGHT_CHROMIUM_EXECUTABLE;
export default defineConfig({
  testDir: 'test/e2e',
  use: {
    ...devices['Desktop Chrome'],
    baseURL: url,
    launchOptions: executablePath ? { executablePath } : {},
  },
  webServer: {
    command: 'npm run build -- --outDir .astro-sites/e2e && vite preview --outDir .astro-sites/e2e --host 127.0.0.1 --port 4319 --strictPort',
    env: { SITE_URL: '', ASTRO_TELEMETRY_DISABLED: '1' },
    url,
    reuseExistingServer: false,
    timeout: 90_000,
  },
});
