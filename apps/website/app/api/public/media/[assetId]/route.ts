import { NextRequest, NextResponse } from 'next/server';
import { BACKEND_INTERNAL_URL } from '../../../../lib/public-site';

export const dynamic = 'force-dynamic';

/**
 * 将公开媒体图片请求透传至后端并携带真实访客 Host，
 * 由后端按站点与已发布产品快照校验权限，绝不泄露草稿图片（Q11、Q48、Q49）。
 */
export async function GET(
  request: NextRequest,
  context: { params: Promise<{ assetId: string }> }
) {
  const { assetId } = await context.params;
  if (!/^\d+$/.test(assetId)) {
    return new NextResponse('Not Found', { status: 404 });
  }

  const forwardedHost = request.headers.get('x-forwarded-host');
  const rawHost = forwardedHost && forwardedHost.trim()
    ? forwardedHost
    : request.headers.get('host') || '';
  const host = rawHost.split(',')[0]?.trim().toLowerCase().replace(/:\d+$/, '') || '';
  if (!host) {
    return new NextResponse('Not Found', { status: 404 });
  }

  try {
    const backendUrl = `${BACKEND_INTERNAL_URL}/api/public/media/${assetId}?host=${encodeURIComponent(host)}`;
    const upstream = await fetch(backendUrl, {
      method: 'GET',
      cache: 'no-store',
      headers: { 'X-Forwarded-Host': host },
    });

    if (!upstream.ok) {
      return new NextResponse('Not Found', {
        status: upstream.status === 404 ? 404 : 502,
        headers: { 'Cache-Control': 'no-store' },
      });
    }

    const buffer = await upstream.arrayBuffer();
    return new NextResponse(buffer, {
      status: 200,
      headers: {
        'Content-Type': upstream.headers.get('content-type') || 'application/octet-stream',
        'Cache-Control': 'no-store',
        'X-Content-Type-Options': 'nosniff',
        Vary: 'Host, X-Forwarded-Host',
      },
    });
  } catch {
    return new NextResponse('Service Unavailable', {
      status: 503,
      headers: { 'Cache-Control': 'no-store' },
    });
  }
}
