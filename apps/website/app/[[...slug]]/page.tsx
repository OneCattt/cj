import type { Metadata } from 'next';
import { notFound, permanentRedirect } from 'next/navigation';
import { parseSiteBrandConfig } from '@cj/shared';
import { SitePageRenderer } from '../components/SitePageRenderer';
import { fetchPublicSitePage, normalizeSlugPath, resolveRequestHost } from '../lib/public-site';

// #79：先实时校验 site-meta（域名、主域跳转、停服状态），再按 siteId + cacheEpoch + lang + path 受控缓存已发布页面

interface PageProps {
  params: Promise<{ slug?: string[] }>;
  searchParams: Promise<{ lang?: string | string[] }>;
}

function readLangParam(lang: string | string[] | undefined): string | undefined {
  if (typeof lang === 'string' && lang.trim()) return lang.trim().toLowerCase();
  if (Array.isArray(lang) && lang[0]?.trim()) return lang[0].trim().toLowerCase();
  return undefined;
}

export async function generateMetadata({ params, searchParams }: PageProps): Promise<Metadata> {
  const [{ slug }, sp] = await Promise.all([params, searchParams]);
  const host = await resolveRequestHost();
  const path = normalizeSlugPath(slug);
  const lang = readLangParam(sp?.lang);
  const result = await fetchPublicSitePage(host, path, lang);

  if (result.status !== 'ok') {
    return {
      title: 'Page Not Found',
      robots: { index: false, follow: false },
    };
  }

  const brand = parseSiteBrandConfig(result.page.siteBrandJson);
  return {
    title: result.page.seoTitle || `${result.page.title} | ${brand.brandName || result.page.siteName}`,
    description: result.page.seoDescription || undefined,
    alternates: result.page.canonicalUrl
      ? { canonical: result.page.canonicalUrl }
      : undefined,
  };
}

export default async function PublicSiteCatchAllPage({ params, searchParams }: PageProps) {
  const [{ slug }, sp] = await Promise.all([params, searchParams]);
  const host = await resolveRequestHost();
  const path = normalizeSlugPath(slug);
  const lang = readLangParam(sp?.lang);
  const result = await fetchPublicSitePage(host, path, lang);

  if (result.status === 'not_found') {
    notFound();
  }

  if (result.status === 'error') {
    return (
      <main
        style={{
          minHeight: '100vh',
          display: 'grid',
          placeItems: 'center',
          padding: '24px',
          backgroundColor: '#f8fafc',
          color: '#0f172a',
        }}
      >
        <div style={{ textAlign: 'center', maxWidth: '420px' }}>
          <h1 style={{ margin: 0, fontSize: '1.25rem', fontWeight: 600 }}>Service Temporarily Unavailable</h1>
          <p style={{ marginTop: '10px', fontSize: '0.9rem', color: '#64748b' }}>{result.message}</p>
        </div>
      </main>
    );
  }

  // 非主域访问且开启 301 跳转主域时永久重定向（#63）
  if (result.page.primaryRedirectHost && result.page.primaryRedirectHost !== host) {
    const suffix = path === '/' ? '' : path;
    const qs = lang ? `?lang=${encodeURIComponent(lang)}` : '';
    permanentRedirect(`https://${result.page.primaryRedirectHost}${suffix}${qs}`);
  }

  return <SitePageRenderer page={result.page} />;
}
