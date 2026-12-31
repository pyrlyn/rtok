export const GET = ({ site }) => new Response(
  `User-agent: *\nAllow: /\n${site ? `Sitemap: ${new URL('sitemap.xml', site)}\n` : ''}`,
  { headers: { 'Content-Type': 'text/plain; charset=utf-8' } },
);
