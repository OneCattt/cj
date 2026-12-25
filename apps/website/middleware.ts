import type { ApiResponse, PublicRedirectLookupResponse } from '@cj/shared';
import { NextRequest, NextResponse } from 'next/server';

const BACKEND_INTERNAL_URL = (
  process.env.BACKEND_INTERNAL_URL ||
  process.env.NEXT_PUBLIC_API_BASE_URL ||
  'http://localhost:8080'
).replace(/\/+$/, '');

function extractHost(request: NextRequest): string {
  const forwarded = request.headers.get('x-forwarded-host');
  const raw = forwarded && forwarded.trim() ? forwarded : request.headers.get('host') || '';
  const first = raw.split(',')[0]?.trim().toLowerCase() || '';
  return first.replace(/:\d+$/, '');
}

/**
 * 站点路径 301 / 302 精确重定向中间件（Issue #27 · Q1）。
 * 通过后端公开重定向解析接口按真实访问域名和路径匹配，返回准确的 HTTP 301 或 302。
 */
export async function middleware(request: NextRequest) {
  if (request.method !== 'GET' && request.method !== 'HEAD') {
    return NextResponse.next();
  }

  const pathname = request.nextUrl.pathname;
  if (
    pathname.startsWith('/_next') ||
    pathname.startsWith('/api') ||
    pathname === '/favicon.ico' ||
    /\.(?:png|jpe?g|gif|webp|svg|ico|css|js|map|woff2?|ttf)$/i.test(pathname)
  ) {
    return NextResponse.next();
  }

  const host = extractHost(request);
  if (!host) {
    return NextResponse.next();
  }

  try {
    const query = new URLSearchParams({ host, path: pathname, format: 'json' });
    const res = await fetch(`${BACKEND_INTERNAL_URL}/api/public/redirects?${query.toString()}`, {
      method: 'GET',
      cache: 'no-store',
      headers: {
        Accept: 'application/json',
        'X-Forwarded-Host': host,
      },
    });
    if (!res.ok) {
      return NextResponse.next();
    }
    const payload = (await res.json().catch(() => null)) as ApiResponse<PublicRedirectLookupResponse> | null;
    const match = payload?.code === 0 ? payload.data : null;
    if (!match || !match.targetPath) {
      return NextResponse.next();
    }
    const statusCode = match.statusCode === 302 ? 302 : 301;
    const destination =
      match.targetPath.startsWith('http://') || match.targetPath.startsWith('https://')
        ? new URL(match.targetPath)
        : new URL(match.targetPath, request.url);
    return NextResponse.redirect(destination, statusCode);
  } catch {
    return NextResponse.next();
  }
}

export const config = {
  matcher: ['/((?!_next/static|_next/image|favicon.ico).*)'],
};
