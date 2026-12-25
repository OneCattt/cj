import type { Metadata } from 'next';
import { notFound } from 'next/navigation';
import { parseSiteBrandConfig, parseThemeConfig } from '@cj/shared';
import { PublicSiteShell } from '../components/PublicSiteShell';
import { fetchPublicProducts, resolveRequestHost } from '../lib/public-site';

export const dynamic = 'force-dynamic';
export const revalidate = 0;

export async function generateMetadata(): Promise<Metadata> {
  const host = await resolveRequestHost();
  const result = await fetchPublicProducts(host);
  if (result.status !== 'ok') {
    return {
      title: 'Page Not Found',
      robots: { index: false, follow: false },
    };
  }
  const brand = parseSiteBrandConfig(result.data.siteBrandJson);
  return {
    title: `Products | ${brand.brandName || result.data.siteName}`,
  };
}

export default async function PublicProductsListPage() {
  const host = await resolveRequestHost();
  const result = await fetchPublicProducts(host);

  if (result.status === 'not_found') {
    notFound();
  }

  if (result.status === 'error') {
    return (
      <main style={{ minHeight: '100vh', display: 'grid', placeItems: 'center', padding: '24px' }}>
        <div style={{ textAlign: 'center', maxWidth: '420px' }}>
          <h1 style={{ margin: 0, fontSize: '1.25rem', fontWeight: 600 }}>Service Temporarily Unavailable</h1>
          <p style={{ marginTop: '10px', fontSize: '0.9rem', color: '#64748b' }}>{result.message}</p>
        </div>
      </main>
    );
  }

  const data = result.data;
  const theme = parseThemeConfig(data.themeConfigJson);

  return (
    <PublicSiteShell
      siteId={data.siteId}
      siteName={data.siteName}
      host={data.host}
      activePath="/products"
      navPages={data.navPages}
      theme={theme}
      siteBrandJson={data.siteBrandJson}
    >
      <section style={{ padding: '32px 0 56px' }}>
        <div className="cj-container">
          <div
            style={{
              display: 'flex',
              alignItems: 'baseline',
              justifyContent: 'space-between',
              gap: '12px',
              flexWrap: 'wrap',
              marginBottom: '24px',
            }}
          >
            <h1 style={{ margin: 0, fontSize: 'clamp(1.5rem, 3vw, 2rem)', fontWeight: 700 }}>
              Products
            </h1>
            <span style={{ fontSize: '0.88rem', color: '#64748b' }}>
              {data.products.length} {data.products.length === 1 ? 'item' : 'items'}
            </span>
          </div>

          {data.products.length === 0 ? (
            <div
              style={{
                border: '1px dashed #cbd5e1',
                borderRadius: '12px',
                padding: '48px 16px',
                textAlign: 'center',
                color: '#64748b',
                fontSize: '0.95rem',
              }}
            >
              No published products yet.
            </div>
          ) : (
            <div className="cj-product-grid">
              {data.products.map((product) => (
                <a
                  key={product.id}
                  href={`/products/${encodeURIComponent(product.slug)}`}
                  className="cj-product-card"
                  data-product-slug={product.slug}
                  data-published-version={product.publishedVersionNo}
                >
                  <div
                    style={{
                      position: 'relative',
                      aspectRatio: '4 / 3',
                      backgroundColor: '#f8fafc',
                      overflow: 'hidden',
                    }}
                  >
                    {product.coverImageUrl ? (
                      <img
                        src={product.coverImageUrl}
                        alt={product.name}
                        style={{
                          width: '100%',
                          height: '100%',
                          objectFit: 'cover',
                          display: 'block',
                        }}
                      />
                    ) : (
                      <div
                        style={{
                          width: '100%',
                          height: '100%',
                          display: 'grid',
                          placeItems: 'center',
                          color: '#94a3b8',
                          fontSize: '0.85rem',
                        }}
                      >
                        {product.modelNo || 'Product'}
                      </div>
                    )}
                    <span
                      style={{
                        position: 'absolute',
                        top: '10px',
                        right: '10px',
                        borderRadius: '999px',
                        backgroundColor: 'rgba(15, 23, 42, 0.72)',
                        color: '#ffffff',
                        padding: '2px 8px',
                        fontSize: '0.72rem',
                        fontWeight: 600,
                      }}
                    >
                      v{product.publishedVersionNo}
                    </span>
                  </div>

                  <div style={{ padding: '16px', display: 'flex', flexDirection: 'column', gap: '8px', flex: 1 }}>
                    <h2 style={{ margin: 0, fontSize: '1.05rem', fontWeight: 600, lineHeight: 1.35 }}>
                      {product.name}
                    </h2>
                    {product.modelNo && (
                      <div style={{ fontSize: '0.8rem', fontFamily: 'monospace', color: '#475569' }}>
                        Model: {product.modelNo}
                      </div>
                    )}
                    {product.summary && (
                      <p
                        style={{
                          margin: 0,
                          fontSize: '0.87rem',
                          color: '#64748b',
                          lineHeight: 1.55,
                          flex: 1,
                        }}
                      >
                        {product.summary}
                      </p>
                    )}
                    <div
                      style={{
                        marginTop: '4px',
                        fontSize: '0.85rem',
                        fontWeight: 600,
                        color: theme.primaryColor,
                      }}
                    >
                      View Details →
                    </div>
                  </div>
                </a>
              ))}
            </div>
          )}
        </div>
      </section>
    </PublicSiteShell>
  );
}
