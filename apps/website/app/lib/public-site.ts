import type {
  ApiResponse,
  PublicArticleDetailResponse,
  PublicArticleListResponse,
  PublicProductDetailResponse,
  PublicProductListResponse,
  PublicSitePageResponse,
} from '@cj/shared';
import { headers } from 'next/headers';
import { cache } from 'react';

export type PublicLookupResult<T> =
  | { status: 'ok'; data: T }
  | { status: 'not_found' }
  | { status: 'error'; message: string };

export type PublicPageLookupResult =
  | { status: 'ok'; page: PublicSitePageResponse }
  | { status: 'not_found' }
  | { status: 'error'; message: string };

export const BACKEND_INTERNAL_URL = (
  process.env.BACKEND_INTERNAL_URL ||
  process.env.NEXT_PUBLIC_API_BASE_URL ||
  'http://localhost:8080'
).replace(/\/+$/, '');

export function normalizeSlugPath(slug?: string[]): string {
  if (!slug || slug.length === 0) {
    return '/';
  }
  return `/${slug.filter(Boolean).join('/')}`;
}

export async function resolveRequestHost(): Promise<string> {
  const headerStore = await headers();
  const forwardedHost = headerStore.get('x-forwarded-host');
  const rawHost = forwardedHost && forwardedHost.trim() ? forwardedHost : headerStore.get('host') || '';
  const first = rawHost.split(',')[0]?.trim().toLowerCase() || '';
  return first.replace(/:\d+$/, '');
}

async function fetchBackendJson<T>(
  endpoint: string,
  host: string
): Promise<PublicLookupResult<T>> {
  if (!host) {
    return { status: 'not_found' };
  }
  try {
    const response = await fetch(endpoint, {
      method: 'GET',
      cache: 'no-store',
      headers: {
        Accept: 'application/json',
        'X-Forwarded-Host': host,
      },
    });

    if (response.status === 404) {
      return { status: 'not_found' };
    }

    const payload = (await response.json().catch(() => null)) as ApiResponse<T> | null;
    if (!response.ok || !payload || payload.code !== 0 || !payload.data) {
      return {
        status: 'error',
        message: payload?.message || `Unable to load site (${response.status})`,
      };
    }

    return { status: 'ok', data: payload.data };
  } catch {
    return {
      status: 'error',
      message: 'Public storefront service is temporarily unavailable.',
    };
  }
}

/**
 * 按真实访问域名与路径向后端查询已发布页面（React cache 仅在单次请求内去重，不跨请求或跨站缓存，Q49、Q58）。
 */
export const fetchPublicSitePage = cache(async (
  host: string,
  path: string,
  lang?: string
): Promise<PublicPageLookupResult> => {
  const query = new URLSearchParams({ host, path });
  if (lang && lang.trim()) {
    query.set('lang', lang.trim());
  }
  const result = await fetchBackendJson<PublicSitePageResponse>(
    `${BACKEND_INTERNAL_URL}/api/public/pages?${query.toString()}`,
    host
  );
  if (result.status === 'ok') {
    return { status: 'ok', page: result.data };
  }
  return result;
});

/**
 * 按真实访问域名向后端查询已发布产品列表（支持分类、标签、关键词与分页筛选，Issue #14）。
 */
export const fetchPublicProducts = cache(async (
  host: string,
  category?: string,
  tag?: string,
  page = 1,
  pageSize = 12
): Promise<PublicLookupResult<PublicProductListResponse>> => {
  const query = new URLSearchParams({
    host,
    page: String(Math.max(1, page)),
    pageSize: String(Math.min(100, Math.max(1, pageSize))),
  });
  if (category) query.set('category', category);
  if (tag) query.set('tag', tag);
  return fetchBackendJson<PublicProductListResponse>(
    `${BACKEND_INTERNAL_URL}/api/public/products?${query.toString()}`,
    host
  );
});

/**
 * 按真实访问域名与产品 slug 查询单个已发布产品详情（未发布返回 404，Q11、Q49）。
 */
export const fetchPublicProductDetail = cache(async (
  host: string,
  slug: string
): Promise<PublicLookupResult<PublicProductDetailResponse>> => {
  const query = new URLSearchParams({ host });
  return fetchBackendJson<PublicProductDetailResponse>(
    `${BACKEND_INTERNAL_URL}/api/public/products/${encodeURIComponent(slug)}?${query.toString()}`,
    host
  );
});

/**
 * 按真实访问域名与分类/标签/分页查询已发布文章列表（Issue #22）。
 */
export const fetchPublicArticles = cache(async (
  host: string,
  category?: string,
  tag?: string,
  page = 1,
  pageSize = 12
): Promise<PublicLookupResult<PublicArticleListResponse>> => {
  const query = new URLSearchParams({
    host,
    page: String(Math.max(1, page)),
    pageSize: String(Math.min(100, Math.max(1, pageSize))),
  });
  if (category) query.set('category', category);
  if (tag) query.set('tag', tag);
  return fetchBackendJson<PublicArticleListResponse>(
    `${BACKEND_INTERNAL_URL}/api/public/articles?${query.toString()}`,
    host
  );
});

/**
 * 按真实访问域名与文章 slug 查询已发布文章详情（草稿返回 404，Issue #22）。
 */
export const fetchPublicArticleDetail = cache(async (
  host: string,
  slug: string
): Promise<PublicLookupResult<PublicArticleDetailResponse>> => {
  const query = new URLSearchParams({ host });
  return fetchBackendJson<PublicArticleDetailResponse>(
    `${BACKEND_INTERNAL_URL}/api/public/articles/${encodeURIComponent(slug)}?${query.toString()}`,
    host
  );
});
