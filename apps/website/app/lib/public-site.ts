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

export interface PublicSiteMeta {
  siteId: string;
  host: string;
  cacheEpoch: number;
  staticCacheEnabled: boolean;
  defaultLanguage: string;
  primaryRedirectHost?: string;
}

export const BACKEND_INTERNAL_URL = (
  process.env.BACKEND_INTERNAL_URL ||
  process.env.NEXT_PUBLIC_API_BASE_URL ||
  'http://localhost:8080'
).replace(/\/+$/, '');

export function getRevalidateSecret(): string {
  return process.env.CJ_REVALIDATE_SECRET || 'cj-revalidate-dev-secret';
}

const CACHE_TTL_MS = 300_000; // 5 分钟，结合 cacheEpoch 原子切换与按需刷新
const CACHE_MAX_ENTRIES = 500;

interface CachedEntry {
  siteId: string;
  epoch: number;
  expiresAt: number;
  value: unknown;
}

// 进程内有界版本化缓存（跨请求复用已发布内容；按 siteId + cacheEpoch + lang + path + 可缓存参数严格隔离）
const versionedStore = new Map<string, CachedEntry>();

/** 清理指定站点低于 targetEpoch 的旧缓存条目（绝不覆盖或清空更新版本，Issue #79） */
export function evictSiteCacheEntries(siteId: string, targetEpoch: number): number {
  let evicted = 0;
  for (const [key, entry] of versionedStore.entries()) {
    if (entry.siteId === siteId && (targetEpoch <= 0 || entry.epoch < targetEpoch)) {
      versionedStore.delete(key);
      evicted++;
    }
  }
  return evicted;
}

function readVersionedCache<T>(key: string): T | null {
  const hit = versionedStore.get(key);
  if (!hit) return null;
  if (Date.now() > hit.expiresAt) {
    versionedStore.delete(key);
    return null;
  }
  // LRU 刷新
  versionedStore.delete(key);
  versionedStore.set(key, hit);
  return hit.value as T;
}

function writeVersionedCache(key: string, siteId: string, epoch: number, value: unknown): void {
  if (versionedStore.size >= CACHE_MAX_ENTRIES) {
    const oldestKey = versionedStore.keys().next().value;
    if (oldestKey) versionedStore.delete(oldestKey);
  }
  versionedStore.set(key, {
    siteId,
    epoch,
    expiresAt: Date.now() + CACHE_TTL_MS,
    value,
  });
}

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

async function fetchBackendJsonDynamic<T>(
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
 * 第一阶段（始终实时校验，绝不跨请求缓存，Issue #79）：
 * 先校验域名归属、主域跳转、站点停服/宽限期/回收站状态，并获取当前原子 cacheEpoch 与按站缓存开关。
 * 任何停服、换绑或未绑定域名立即返回 404，杜绝已缓存页面泄露。
 */
export const fetchPublicSiteMeta = cache(async (
  host: string
): Promise<PublicLookupResult<PublicSiteMeta>> => {
  if (!host) {
    return { status: 'not_found' };
  }
  const query = new URLSearchParams({ host });
  return fetchBackendJsonDynamic<PublicSiteMeta>(
    `${BACKEND_INTERNAL_URL}/api/public/site-meta?${query.toString()}`,
    host
  );
});

/**
 * 第二阶段（按 siteId + cacheEpoch + lang + canonicalPath + 可缓存查询参数隔离的受控缓存读取，Issue #79）：
 * - 当 staticCacheEnabled=false 或 allowCache=false（如搜索/预览）时直接走实时动态拉取；
 * - 命中版本缓存时零后端重查询；缓存构建失败时自动平滑回落至当前有效已发布内容的实时动态拉取。
 */
async function fetchGuardedPublishedResource<T>(
  host: string,
  endpoint: string,
  cacheKeySuffix: string,
  allowCache: boolean
): Promise<PublicLookupResult<T>> {
  const metaResult = await fetchPublicSiteMeta(host);
  if (metaResult.status !== 'ok') {
    return metaResult;
  }
  const meta = metaResult.data;
  if (!allowCache || !meta.staticCacheEnabled) {
    return fetchBackendJsonDynamic<T>(endpoint, host);
  }

  const fullKey = `site:${meta.siteId}:epoch:${meta.cacheEpoch}:host:${meta.host}:${cacheKeySuffix}`;
  const memHit = readVersionedCache<T>(fullKey);
  if (memHit !== null) {
    return { status: 'ok', data: memHit };
  }

  try {
    const response = await fetch(endpoint, {
      method: 'GET',
      next: {
        revalidate: 300,
        tags: [`site:${meta.siteId}`, `site:${meta.siteId}:epoch:${meta.cacheEpoch}`],
      },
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
      // 缓存路径生成异常时，回落实时动态读取当前有效已发布内容（Issue #79）
      return fetchBackendJsonDynamic<T>(endpoint, host);
    }
    writeVersionedCache(fullKey, meta.siteId, meta.cacheEpoch, payload.data);
    return { status: 'ok', data: payload.data };
  } catch {
    return fetchBackendJsonDynamic<T>(endpoint, host);
  }
}

/**
 * 按真实访问域名与路径向后端查询已发布页面（先校验 site-meta，再按 siteId + cacheEpoch + lang + path 隔离缓存，Q49、#79）。
 */
export const fetchPublicSitePage = cache(async (
  host: string,
  path: string,
  lang?: string
): Promise<PublicPageLookupResult> => {
  const cleanLang = (lang || '').trim().toLowerCase();
  const query = new URLSearchParams({ host, path });
  if (cleanLang) {
    query.set('lang', cleanLang);
  }
  const result = await fetchGuardedPublishedResource<PublicSitePageResponse>(
    host,
    `${BACKEND_INTERNAL_URL}/api/public/pages?${query.toString()}`,
    `page:${path}:lang:${cleanLang || 'default'}`,
    true
  );
  if (result.status === 'ok') {
    return { status: 'ok', page: result.data };
  }
  return result;
});

/**
 * 按真实访问域名向后端查询已发布产品列表（固定分类/标签/分页可按版本缓存；含 keyword 搜索绝不共享缓存，#14、#79）。
 */
export const fetchPublicProducts = cache(async (
  host: string,
  category?: string,
  tag?: string,
  page = 1,
  pageSize = 12,
  keyword?: string
): Promise<PublicLookupResult<PublicProductListResponse>> => {
  const safePage = Math.max(1, page);
  const safeSize = Math.min(100, Math.max(1, pageSize));
  const cleanCat = (category || '').trim();
  const cleanTag = (tag || '').trim();
  const cleanKw = (keyword || '').trim();
  const query = new URLSearchParams({
    host,
    page: String(safePage),
    pageSize: String(safeSize),
  });
  if (cleanCat) query.set('category', cleanCat);
  if (cleanTag) query.set('tag', cleanTag);
  if (cleanKw) query.set('keyword', cleanKw);

  return fetchGuardedPublishedResource<PublicProductListResponse>(
    host,
    `${BACKEND_INTERNAL_URL}/api/public/products?${query.toString()}`,
    `products:cat=${cleanCat}:tag=${cleanTag}:p=${safePage}:s=${safeSize}`,
    cleanKw.length === 0 // 搜索词请求严禁共享缓存
  );
});

/**
 * 按真实访问域名与产品 slug 查询单个已发布产品详情（试点重点：按 siteId + cacheEpoch + slug 隔离缓存，Q11、Q49、#79）。
 */
export const fetchPublicProductDetail = cache(async (
  host: string,
  slug: string
): Promise<PublicLookupResult<PublicProductDetailResponse>> => {
  const query = new URLSearchParams({ host });
  return fetchGuardedPublishedResource<PublicProductDetailResponse>(
    host,
    `${BACKEND_INTERNAL_URL}/api/public/products/${encodeURIComponent(slug)}?${query.toString()}`,
    `product:${slug}`,
    true
  );
});

/**
 * 按真实访问域名与分类/标签/分页查询已发布文章列表（#22、#79）。
 */
export const fetchPublicArticles = cache(async (
  host: string,
  category?: string,
  tag?: string,
  page = 1,
  pageSize = 12
): Promise<PublicLookupResult<PublicArticleListResponse>> => {
  const safePage = Math.max(1, page);
  const safeSize = Math.min(100, Math.max(1, pageSize));
  const cleanCat = (category || '').trim();
  const cleanTag = (tag || '').trim();
  const query = new URLSearchParams({
    host,
    page: String(safePage),
    pageSize: String(safeSize),
  });
  if (cleanCat) query.set('category', cleanCat);
  if (cleanTag) query.set('tag', cleanTag);
  return fetchGuardedPublishedResource<PublicArticleListResponse>(
    host,
    `${BACKEND_INTERNAL_URL}/api/public/articles?${query.toString()}`,
    `articles:cat=${cleanCat}:tag=${cleanTag}:p=${safePage}:s=${safeSize}`,
    true
  );
});

/**
 * 按真实访问域名与文章 slug 查询单个已发布文章详情（#22、#79）。
 */
export const fetchPublicArticleDetail = cache(async (
  host: string,
  slug: string
): Promise<PublicLookupResult<PublicArticleDetailResponse>> => {
  const query = new URLSearchParams({ host });
  return fetchGuardedPublishedResource<PublicArticleDetailResponse>(
    host,
    `${BACKEND_INTERNAL_URL}/api/public/articles/${encodeURIComponent(slug)}?${query.toString()}`,
    `article:${slug}`,
    true
  );
});
