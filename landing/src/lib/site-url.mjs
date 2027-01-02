export function siteUrl(value) {
  if (!value?.trim()) return undefined;
  const url = URL.parse(value.trim());
  if (!url || url.protocol !== 'https:' || url.username || url.password ||
      url.pathname !== '/' || url.search || url.hash || url.port ||
      !url.hostname.includes('.') || url.hostname === '127.0.0.1' || url.hostname.endsWith('.local')) {
    throw new Error('SITE_URL must be the final public HTTPS origin, without a port, path, query or fragment.');
  }
  return url.href;
}
