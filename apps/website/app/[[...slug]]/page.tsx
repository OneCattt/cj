import type { Metadata } from 'next';
import { notFound } from 'next/navigation';
import { parseSiteBrandConfig } from '@cj/shared';
import { SitePageRenderer } from '../components/SitePageRenderer';
import { fetchPublicSitePage, normalizeSlugPath, resolveRequestHost } from '../lib/public-site';

export const dynamic = 'force-dynamic';
export const revalidate = 0;

interface PageProps {
  params: Promise<{ slug?: string[] }>;
}

export async function generateMetadata({ params }: PageProps): Promise<Metadata> {
  const { slug } = await params;
  const host = await resolveRequestHost();
  const path = normalizeSlugPath(slug);
  const result = await fetchPublicSitePage(host, path);

  if (result.status !== 'ok') {
    return {
      title: 'Page Not Found',
      robots: { index: false, follow: false },
    };
  }

  const brand = parseSiteBrandConfig(result.page.siteBrandJson);
  return {
    title: `${result.page.title} | ${brand.brandName || result.page.siteName}`,
  };
}

export default async function PublicSiteCatchAllPage({ params }: PageProps) {
  const { slug } = await params;
  const host = await resolveRequestHost();
  const path = normalizeSlugPath(slug);
  const result = await fetchPublicSitePage(host, path);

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

  return <SitePageRenderer page={result.page} />;
}
