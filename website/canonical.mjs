import fs from 'node:fs';
import path from 'node:path';

// Only rewrite the generator's canonical link, not documentation links or other projects.
export function rewriteCanonical(html, target, previous) {
  return html.replace(/(<link rel="canonical" href=")([^"]+)(">)/g, (_, start, href, end) => {
    if (href.startsWith(`${target}/`)) return `${start}${href}${end}`;
    const old = previous.find(origin => href.startsWith(`${origin}/`));
    if (!old) throw new Error(`Unexpected generated canonical: ${href}`);
    return `${start}${target}${href.slice(old.length)}${end}`;
  });
}

export function rewriteSiteCanonicals(root, target, previous) {
  const origin = new URL(target);
  if (origin.protocol !== 'https:' || origin.origin !== target) {
    throw new Error('Canonical origin must be an HTTPS origin without a path');
  }
  let count = 0;
  function visit(dir) {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const file = path.join(dir, entry.name);
      if (entry.isDirectory()) visit(file);
      else if (entry.isFile() && entry.name.endsWith('.html')) {
        const original = fs.readFileSync(file, 'utf8');
        const updated = rewriteCanonical(original, target, previous);
        if (updated !== original) fs.writeFileSync(file, updated);
        if (updated.includes(`<link rel="canonical" href="${target}/`)) count++;
      }
    }
  }
  visit(root);
  for (const page of ['index.html', 'docs/index.html']) {
    if (!fs.readFileSync(path.join(root, page), 'utf8').includes(`<link rel="canonical" href="${target}/`)) {
      throw new Error(`Missing configured canonical: ${page}`);
    }
  }
  console.log(`Validated ${count} pages with canonical origin ${target}`);
}
