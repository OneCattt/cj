import { NextRequest, NextResponse } from 'next/server';
import { BACKEND_INTERNAL_URL } from '../../../lib/public-site';

export const dynamic = 'force-dynamic';

/**
 * 转发访客端询盘提交请求至后端，透传真实访客 Host、客户端 IP 与 User-Agent。
 * 若后端返回错误或不可达，如实返回非 2xx 错误响应，绝不伪造成功（Issue #6）。
 */
export async function POST(request: NextRequest) {
  const forwardedHost = request.headers.get('x-forwarded-host');
  const rawHost = forwardedHost && forwardedHost.trim()
    ? forwardedHost
    : request.headers.get('host') || '';
  const host = rawHost.split(',')[0]?.trim().toLowerCase().replace(/:\d+$/, '') || '';

  if (!host) {
    return NextResponse.json(
      { code: 40400, message: 'Invalid storefront host', data: null },
      { status: 404, headers: { 'Cache-Control': 'no-store' } }
    );
  }

  let bodyText: string;
  try {
    bodyText = await request.text();
  } catch {
    return NextResponse.json(
      { code: 40000, message: 'Invalid request body', data: null },
      { status: 400, headers: { 'Cache-Control': 'no-store' } }
    );
  }

  try {
    const backendUrl = `${BACKEND_INTERNAL_URL}/api/public/inquiries?host=${encodeURIComponent(host)}`;
    const upstreamHeaders: Record<string, string> = {
      'Content-Type': 'application/json',
      Accept: 'application/json',
      'X-Forwarded-Host': host,
    };
    const forwardedFor = request.headers.get('x-forwarded-for');
    if (forwardedFor) {
      upstreamHeaders['X-Forwarded-For'] = forwardedFor;
    }
    const userAgent = request.headers.get('user-agent');
    if (userAgent) {
      upstreamHeaders['User-Agent'] = userAgent;
    }

    const upstream = await fetch(backendUrl, {
      method: 'POST',
      cache: 'no-store',
      headers: upstreamHeaders,
      body: bodyText,
    });

    const responseText = await upstream.text();
    return new NextResponse(responseText, {
      status: upstream.status,
      headers: {
        'Content-Type': upstream.headers.get('content-type') || 'application/json',
        'Cache-Control': 'no-store',
      },
    });
  } catch {
    return NextResponse.json(
      { code: 50300, message: 'Submission failed, please retry.', data: null },
      { status: 503, headers: { 'Cache-Control': 'no-store' } }
    );
  }
}
