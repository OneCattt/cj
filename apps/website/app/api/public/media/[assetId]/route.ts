import { NextRequest, NextResponse } from 'next/server';
import { BACKEND_INTERNAL_URL } from '../../../../lib/public-site';

export const dynamic = 'force-dynamic';

/**
 * 将公开媒体图片请求透传至后端并携带真实访客 Host，
 * 由后端先校验域名归属、站点状态与已发布有效引用（Q11、Q48、Q49、#78）：
 * - 当后端已落实 R2+CDN 试点且撤图失效保障时返回 302 跳转至不可变版本展示图 CDN；
 * - 否则透传受控回源字节流，绝不绕过鉴权或公开私有原图。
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
      redirect: 'manual',
      headers: { 'X-Forwarded-Host': host },
    });

    if (upstream.status === 302 || upstream.status === 301 || upstream.status === 307) {
      const location = upstream.headers.get('location');
      if (location) {
        return new NextResponse(null, {
          status: 302,
          headers: {
            Location: location,
            'Cache-Control': 'private, no-store',
            'X-Media-Delivery': upstream.headers.get('x-media-delivery') || 'cdn-redirect',
            Vary: 'Host, X-Forwarded-Host',
          },
        });
      }
    }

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
        'X-Media-Delivery': upstream.headers.get('x-media-delivery') || 'origin-stream',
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
