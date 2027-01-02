import { test } from 'vitest';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { mkdir, mkdtemp, readFile, readdir, rm } from 'node:fs/promises';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { gzipSync } from 'node:zlib';
import { siteUrl } from '../src/lib/site-url.mjs';

test('SEO origin rejects preview hosts and malformed/path-based configuration', () => {
  assert.equal(siteUrl('  '),undefined);
  assert.equal(siteUrl('https://rtok.example'),'https://rtok.example/');
  for (const bad of ['http://rtok.example','https://localhost','https://127.0.0.1',
                     'https://someone@rtok.example','https://rtok.example/a','https://rtok.example/?x=1',
                     'https://rtok.example:5432','https://rtok.example/#hero']) {
    assert.throws(() => siteUrl(bad),/final public HTTPS origin/);
  }
});

test('static preview stays unindexed and the production SEO files match the verified build setting', async () => {
  // Astro renames prerendered assets from .astro on the landing filesystem.
  // Keep unique test output on that filesystem, not the container's /tmp mount.
  const outputParent = fileURLToPath(new URL('../.astro-sites/',import.meta.url));
  await mkdir(outputParent,{recursive:true});
  const root = await mkdtemp(join(outputParent,'rtok-astro-test-'));
  try {
    for (const site of ['', 'https://rtok.example']) {
      const out = join(root,site ? 'production' : 'preview');
      const run = spawnSync(process.execPath,[fileURLToPath(new URL('../node_modules/astro/bin/astro.mjs',import.meta.url)),'build','--outDir',out],{
        encoding:'utf8', env:{...process.env,SITE_URL:site,ASTRO_TELEMETRY_DISABLED:'1'}
      });
      assert.equal(run.status,0,(run.stdout ?? '')+'\n'+(run.stderr ?? ''));
      const html = await readFile(join(out,'index.html'),'utf8');
      assert.match(html,/<html lang="en"/);
      assert.match(html,/<title>RTOK: less tool output for AI coding agents<\/title>/);
      assert.match(html,/<meta name="description" content="Spend fewer tokens on logs/);
      assert.equal((html.match(/<h1(?:\s|>)/g) ?? []).length,1);
      assert.match(html,/A filter between/);
      assert.match(html,/RTOK trims repetitive tool output/);
      assert.match(html,/brew install pyrlyn\/tap\/rtok/);
      assert.match(html,/Built by Pyrlyn/);
      assert.match(html,/0\.21\.0/);
      assert.match(html,/install\.ps1/);
      assert.match(html,/mingwX64\.tar\.gz/);
      assert.match(html,/linuxX64\.deb/);
      assert.match(html,/linuxX64\.rpm/);
      assert.doesNotMatch(html,/0\.20\.1|npm i -g rtok-cli|Not in the current release/);
      assert.deepEqual(await readFile(join(out,'_redirects')), await readFile(new URL('../public/_redirects',import.meta.url)));
      assert.doesNotMatch(html,/<astro-island/);
      const artifacts = await readdir(join(out,'_astro'));
      assert.equal(artifacts.filter(x => x.endsWith('.js')).length, 1);
      assert.ok(artifacts.some(x => x.endsWith('.css')));
      const payload = Buffer.byteLength(gzipSync(html)) +
        (await Promise.all(artifacts.filter(x => /\.(?:js|css)$/.test(x))
          .map(async x => gzipSync(await readFile(join(out,'_astro',x))).length))).reduce((a,b) => a+b,0);
      assert.ok(payload <= 20*1024, 'initial HTML/CSS/JS gzip budget: '+payload+' bytes');
      const robots = await readFile(join(out,'robots.txt'),'utf8');
      assert.match(robots,/^User-agent: \*\nAllow: \//);
      if (site) {
        assert.match(html,/<link rel="canonical" href="https:\/\/rtok\.example\/"/);
        for (const name of ['og:title','og:description','og:url','og:image','og:image:alt']) {
          assert.ok(html.includes('property="'+name+'"'));
        }
        assert.match(html,/https:\/\/rtok\.example\/assets\/social\.jpg/);
        assert.match(html,/<meta name="twitter:card" content="summary_large_image"/);
        const software = JSON.parse(html.match(/<script type="application\/ld\+json">(.*?)<\/script>/s)[1]);
        assert.equal(software.url,site+'/');
        assert.equal(software.softwareVersion,'0.21.0');
        assert.equal(software.operatingSystem,'macOS, Linux, Windows');
        assert.doesNotMatch(html,/\bnoindex\b/);
        assert.match(robots,/Sitemap: https:\/\/rtok\.example\/sitemap\.xml/);
        assert.match(await readFile(join(out,'sitemap.xml'),'utf8'),/<loc>https:\/\/rtok\.example\/<\/loc>/);
      } else {
        assert.match(html,/<meta name="robots" content="noindex, nofollow"/);
        assert.doesNotMatch(html,/\brel="canonical"|property="og:url"/);
        assert.doesNotMatch(robots,/Sitemap:/);
        await assert.rejects(readFile(join(out,'sitemap.xml')), {code:'ENOENT'});
      }
    }
  } finally {
    await rm(root,{recursive:true,force:true});
  }
});
