import { NextResponse } from 'next/server';
import { BACKEND_INTERNAL_URL, resolveRequestHost } from '../lib/public-site';

export const dynamic = 'force-dynamic';

/** #64：按当前访问域名代理公开站点 robots.txt */
export async function GET() {
  const host = await resolveRequestHost();
  if (!host) {
    return new NextResponse('Not Found', { status: 404 });
  }
  const resp = await fetch(`${BACKEND_INTERNAL_URL}/api/public/seo/robots.txt?host=${encodeURIComponent(host)}`, {
    cache: 'no-store',
    headers: { 'X-Forwarded-Host': host },
  });
  if (!resp.ok) {
    return new NextResponse('Not Found', { status: resp.status });
  }
  const txt = await resp.text();
  return new NextResponse(txt, {
    status: 200,
    headers: {
      'Content-Type': 'text/plain; charset=utf-8',
      'Cache-Control': 'no-store',
      Vary: 'Host, X-Forwarded-Host',
    },
  });
}
