import type { Metadata } from 'next';
import { notFound } from 'next/navigation';
import { parseSiteBrandConfig, parseThemeConfig } from '@cj/shared';
import { ProductGallery } from '../../components/ProductGallery';
import { ProductInquiryForm } from '../../components/ProductInquiryForm';
import { PublicSiteShell } from '../../components/PublicSiteShell';
import { fetchPublicProductDetail, resolveRequestHost } from '../../lib/public-site';

// #79：不再强制 revalidate=0，允许受控 fetch Data Cache + cacheEpoch 跨请求复用，仍按 headers() 逐请求实时校验域名与停服状态

interface ProductDetailPageProps {
  params: Promise<{ slug: string }>;
}

export async function generateMetadata({ params }: ProductDetailPageProps): Promise<Metadata> {
  const { slug } = await params;
  const host = await resolveRequestHost();
  const result = await fetchPublicProductDetail(host, slug);

  if (result.status !== 'ok') {
    return {
      title: 'Page Not Found',
      robots: { index: false, follow: false },
    };
  }

  const brand = parseSiteBrandConfig(result.data.siteBrandJson);
  return {
    title: `${result.data.name} | ${brand.brandName || result.data.siteName}`,
  };
}

export default async function PublicProductDetailPage({ params }: ProductDetailPageProps) {
  const { slug } = await params;
  const host = await resolveRequestHost();
  const result = await fetchPublicProductDetail(host, slug);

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

  const product = result.data;
  const theme = parseThemeConfig(product.themeConfigJson);

  return (
    <PublicSiteShell
      siteId={product.siteId}
      siteName={product.siteName}
      host={product.host}
      activePath={`/products/${product.slug}`}
      navPages={product.navPages}
      theme={theme}
      siteBrandJson={product.siteBrandJson}
      footerMeta={`${product.host} · v${product.publishedVersionNo}`}
    >
      <article
        data-product-id={product.productId}
        data-product-slug={product.slug}
        data-published-version={product.publishedVersionNo}
        style={{ padding: '24px 0 56px' }}
      >
        <div className="cj-container">
          <div style={{ marginBottom: '20px' }}>
            <a
              href="/products"
              style={{
                fontSize: '0.88rem',
                color: theme.primaryColor,
                textDecoration: 'none',
                fontWeight: 500,
              }}
            >
              ← All Products
            </a>
          </div>

          <div className="cj-product-detail-layout">
            <ProductGallery
              productName={product.name}
              images={product.images}
              primaryColor={theme.primaryColor}
            />

            <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
              <div>
                <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
                  {product.categoryName && (
                    <a
                      href={`/products?category=${encodeURIComponent(product.categoryName)}`}
                      style={{
                        borderRadius: '6px',
                        backgroundColor: '#eff6ff',
                        padding: '4px 10px',
                        fontSize: '0.78rem',
                        fontWeight: 600,
                        color: theme.primaryColor,
                        textDecoration: 'none',
                      }}
                    >
                      {product.categoryName}
                    </a>
                  )}
                  {product.modelNo && (
                    <span
                      style={{
                        borderRadius: '6px',
                        backgroundColor: '#f1f5f9',
                        padding: '4px 10px',
                        fontSize: '0.8rem',
                        fontFamily: 'monospace',
                        color: '#334155',
                      }}
                    >
                      Model: {product.modelNo}
                    </span>
                  )}
                  <span
                    style={{
                      borderRadius: '999px',
                      backgroundColor: '#eff6ff',
                      color: theme.primaryColor,
                      padding: '3px 10px',
                      fontSize: '0.75rem',
                      fontWeight: 600,
                    }}
                  >
                    v{product.publishedVersionNo}
                  </span>
                </div>

                <h1
                  style={{
                    margin: '12px 0 0',
                    fontSize: 'clamp(1.5rem, 4vw, 2.1rem)',
                    lineHeight: 1.25,
                    fontWeight: 700,
                  }}
                >
                  {product.name}
                </h1>

                {product.tags && product.tags.length > 0 && (
                  <div style={{ marginTop: '10px', display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
                    {product.tags.map((tag) => (
                      <a
                        key={tag}
                        href={`/products?tag=${encodeURIComponent(tag)}`}
                        style={{
                          borderRadius: '6px',
                          backgroundColor: '#f8fafc',
                          border: '1px solid #e2e8f0',
                          padding: '2px 8px',
                          fontSize: '0.75rem',
                          color: '#475569',
                          textDecoration: 'none',
                        }}
                      >
                        #{tag}
                      </a>
                    ))}
                  </div>
                )}
              </div>

              {product.specs && product.specs.length > 0 && (
                <div style={{ borderTop: '1px solid #e2e8f0', paddingTop: '16px' }}>
                  <div
                    style={{
                      fontSize: '0.78rem',
                      fontWeight: 600,
                      textTransform: 'uppercase',
                      letterSpacing: '0.06em',
                      color: '#64748b',
                      marginBottom: '10px',
                    }}
                  >
                    Specifications
                  </div>
                  <table
                    data-product-specs={product.slug}
                    style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.88rem' }}
                  >
                    <tbody>
                      {product.specs.map((spec, idx) => (
                        <tr key={`${spec.name}-${idx}`} style={{ borderBottom: '1px solid #f1f5f9' }}>
                          <th
                            style={{
                              textAlign: 'left',
                              padding: '8px 12px 8px 0',
                              color: '#64748b',
                              fontWeight: 500,
                              width: '38%',
                            }}
                          >
                            {spec.name}
                          </th>
                          <td style={{ padding: '8px 0', color: '#0f172a', fontWeight: 500 }}>
                            {spec.value}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}

              <div style={{ borderTop: '1px solid #e2e8f0', paddingTop: '16px' }}>
                <div
                  style={{
                    fontSize: '0.78rem',
                    fontWeight: 600,
                    textTransform: 'uppercase',
                    letterSpacing: '0.06em',
                    color: '#64748b',
                    marginBottom: '10px',
                  }}
                >
                  Product Details
                </div>
                <div
                  style={{
                    fontSize: '0.98rem',
                    lineHeight: 1.75,
                    color: '#334155',
                    whiteSpace: 'pre-wrap',
                    wordBreak: 'break-word',
                  }}
                >
                  {product.description || 'Contact us for complete technical specifications.'}
                </div>
              </div>

              <ProductInquiryForm
                productSlug={product.slug}
                productName={product.name}
                productModelNo={product.modelNo}
                primaryColor={theme.primaryColor}
              />
            </div>
          </div>
        </div>
      </article>
    </PublicSiteShell>
  );
}
