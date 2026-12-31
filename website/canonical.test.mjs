import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { rewriteCanonical, rewriteSiteCanonicals } from './canonical.mjs';
const previous = ['https://rtok.dev', 'https://rtok.pyrlyn.dev', 'https://rtok-checkout.pyrlyn.dev'];
const target = 'https://docs.rtok.dev';
const tag = url => `<link rel="canonical" href="${url}">`;
test('home and deep canonical paths and queries are preserved from every previous origin', () => {
  for (const origin of previous) {
    for (const suffix of ['/', '/docs/home.html', '/docs/nested/file.html?x=1&y=2']) {
      assert.equal(rewriteCanonical(tag(origin + suffix), target, previous), tag(target + suffix));
    }
  }
});
test('non-canonical links and already canonical pages are unchanged', () => {
  const html = `${tag(target + '/docs/home.html')} <a href="${previous[0]}/docs/home.html">Old link</a>`;
  assert.equal(rewriteCanonical(html, target, previous), html);
});
test('unexpected canonical hosts and lookalike origins fail closed', () => {
  for (const origin of ['https://other.pyrlyn.dev', 'https://rtok.dev.evil.example', 'https://docs.rtok.dev.evil.example', 'http://rtok.dev']) {
    assert.throws(() => rewriteCanonical(tag(origin + '/'), target, previous), /Unexpected generated canonical/);
  }
});
test('site rewrite changes only generated canonical tags and preserves installer bytes', t => {
  const root = mkdtempSync(path.join(tmpdir(), 'rtok-canonical-'));
  t.after(() => rmSync(root, { recursive: true, force: true }));
  mkdirSync(path.join(root, 'docs', 'nested'), { recursive: true });
  const pages = [
    ['index.html', previous[0], '/'],
    ['docs/index.html', previous[1], '/docs/'],
    ['docs/nested/page.html', previous[2], '/docs/nested/page.html?x=1'],
  ];
  const other = ` <a href="${previous[0]}/install.sh">Installer</a>`;
  for (const [file, origin, suffix] of pages) writeFileSync(path.join(root, file), tag(origin + suffix) + other);
  const script = Buffer.from('#!/bin/sh\nprintf stable\n');
  for (const name of ['install.ps1', 'uninstall.ps1', 'install.sh', 'uninstall.sh']) writeFileSync(path.join(root, name), script);
  rewriteSiteCanonicals(root, target, previous);
  for (const [file, , suffix] of pages) assert.equal(readFileSync(path.join(root, file), 'utf8'), tag(target + suffix) + other);
  for (const name of ['install.ps1', 'uninstall.ps1', 'install.sh', 'uninstall.sh']) assert.deepEqual(readFileSync(path.join(root, name)), script);
});
test('site rewrite requires canonical tags on both entry pages', t => {
  const root = mkdtempSync(path.join(tmpdir(), 'rtok-canonical-'));
  t.after(() => rmSync(root, { recursive: true, force: true }));
  mkdirSync(path.join(root, 'docs'));
  writeFileSync(path.join(root, 'index.html'), tag(previous[0] + '/'));
  writeFileSync(path.join(root, 'docs/index.html'), '<html>No canonical</html>');
  assert.throws(() => rewriteSiteCanonicals(root, target, previous), /Missing configured canonical: docs\/index.html/);
});
