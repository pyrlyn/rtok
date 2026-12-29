import { test } from 'node:test';
import assert from 'node:assert/strict';
import { rewriteCanonical } from './canonical.mjs';
const previous = ['https://rtok.pyrlyn.dev'];
const target = 'https://rtok.dev';
const tag = url => `<link rel="canonical" href="${url}">`;
test('home and deep canonical paths are preserved', () => {
  for (const suffix of ['/', '/docs/home.html', '/docs/nested/file.html?x=1']) {
    assert.equal(rewriteCanonical(tag(previous[0] + suffix), target, previous), tag(target + suffix));
  }
});
test('non-canonical links and already canonical pages are unchanged', () => {
  const html = `${tag(target + '/docs/home.html')} <a href="${previous[0]}/docs/home.html">Old link</a>`;
  assert.equal(rewriteCanonical(html, target, previous), html);
});
test('unexpected canonical host fails closed', () => {
  assert.throws(() => rewriteCanonical(tag('https://other.pyrlyn.dev/'), target, previous), /Unexpected generated canonical/);
});
