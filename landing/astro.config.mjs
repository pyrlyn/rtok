import { defineConfig } from 'astro/config';
import tailwindcss from '@tailwindcss/vite';
import { siteUrl } from './src/lib/site-url.mjs';

// Only set SITE_URL in the production build environment.
const site = siteUrl(process.env.SITE_URL);
export default defineConfig({
  output: 'static',
  site,
  vite: { plugins: [tailwindcss()] },
  build: { inlineStylesheets: 'never' },
  integrations: site ? [{
    name: 'rtok-sitemap',
    hooks: {
      'astro:config:setup': ({ injectRoute }) => {
        injectRoute({ pattern: '/sitemap.xml', entrypoint: './src/lib/sitemap.mjs' });
      },
    },
  }] : [],
});
