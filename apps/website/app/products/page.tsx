import type { Metadata } from 'next';
import { notFound } from 'next/navigation';
import { parseSiteBrandConfig, parseThemeConfig } from '@cj/shared';
import { PublicSiteShell } from '../components/PublicSiteShell';
import { fetchPublicProducts, resolveRequestHost } from '../lib/public-site';

export const dynamic = 'force-dynamic';
export const revalidate = 0;

interface ProductsPageProps {
  searchParams: Promise<{ category?: string; tag?: string; page?: string }>;
}

function buildProductsHref(params: { category?: string; tag?: string; page?: number }): string {
  const q = new URLSearchParams();
  if (params.category) q.set('category', params.category);
  if (params.tag) q.set('tag', params.tag);
  if (params.page && params.page > 1) q.set('page', String(params.page));
  const str = q.toString();
  return str ? `/products?${str}` : '/products';
}

export async function generateMetadata({ searchParams }: ProductsPageProps): Promise<Metadata> {
  const sp = await searchParams;
  const host = await resolveRequestHost();
  const pageNum = Math.max(1, Number(sp.page) || 1);
  const result = await fetchPublicProducts(host, sp.category, sp.tag, pageNum, 12);
  if (result.status !== 'ok') {
    return {
      title: 'Page Not Found',
      robots: { index: false, follow: false },
    };
  }
  const brand = parseSiteBrandConfig(result.data.siteBrandJson);
  const titlePrefix = sp.category ? `${sp.category} · Products` : 'Products';
  return {
    title: `${titlePrefix} | ${brand.brandName || result.data.siteName}`,
  };
}

export default async function PublicProductsListPage({ searchParams }: ProductsPageProps) {
  const sp = await searchParams;
  const host = await resolveRequestHost();
  const pageNum = Math.max(1, Number(sp.page) || 1);
  const activeCategory = (sp.category || '').trim();
  const activeTag = (sp.tag || '').trim();
  const result = await fetchPublicProducts(host, activeCategory || undefined, activeTag || undefined, pageNum, 12);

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
  const categories = data.categories || [];
  const availableTags = data.availableTags || [];
  const total = data.total ?? data.products.length;
  const pageSize = data.pageSize || 12;
  const currentPage = data.page || 1;
  const totalPages = Math.max(1, Math.ceil(total / pageSize));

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
              marginBottom: '20px',
            }}
          >
            <h1 style={{ margin: 0, fontSize: 'clamp(1.5rem, 3vw, 2rem)', fontWeight: 700 }}>
              {activeCategory || 'Products'}
            </h1>
            <span style={{ fontSize: '0.88rem', color: '#64748b' }}>
              {total} {total === 1 ? 'item' : 'items'}
            </span>
          </div>

          {categories.length > 0 && (
            <div
              aria-label="Categories"
              style={{ display: 'flex', flexWrap: 'wrap', gap: '8px', marginBottom: '16px' }}
            >
              <a
                href={buildProductsHref({ tag: activeTag || undefined })}
                style={{
                  padding: '6px 12px',
                  borderRadius: '999px',
                  fontSize: '0.82rem',
                  fontWeight: 500,
                  textDecoration: 'none',
                  border: `1px solid ${!activeCategory ? theme.primaryColor : '#cbd5e1'}`,
                  backgroundColor: !activeCategory ? theme.primaryColor : '#ffffff',
                  color: !activeCategory ? '#ffffff' : '#334155',
                }}
              >
                All Categories
              </a>
              {categories.map((cat) => {
                const isSelected =
                  activeCategory.toLowerCase() === cat.name.toLowerCase() ||
                  activeCategory.toLowerCase() === cat.slug.toLowerCase();
                return (
                  <a
                    key={cat.slug}
                    href={buildProductsHref({ category: cat.slug, tag: activeTag || undefined })}
                    data-category-slug={cat.slug}
                    data-category-count={cat.productCount}
                    style={{
                      padding: '6px 12px',
                      borderRadius: '999px',
                      fontSize: '0.82rem',
                      fontWeight: 500,
                      textDecoration: 'none',
                      border: `1px solid ${isSelected ? theme.primaryColor : '#cbd5e1'}`,
                      backgroundColor: isSelected ? theme.primaryColor : '#ffffff',
                      color: isSelected ? '#ffffff' : '#334155',
                    }}
                  >
                    {cat.name} ({cat.productCount})
                  </a>
                );
              })}
            </div>
          )}

          {availableTags.length > 0 && (
            <div
              aria-label="Tags"
              style={{ display: 'flex', flexWrap: 'wrap', gap: '6px', marginBottom: '22px' }}
            >
              {availableTags.map((tag) => {
                const isSelected = activeTag.toLowerCase() === tag.toLowerCase();
                return (
                  <a
                    key={tag}
                    href={buildProductsHref({
                      category: activeCategory || undefined,
                      tag: isSelected ? undefined : tag,
                    })}
                    style={{
                      padding: '3px 10px',
                      borderRadius: '6px',
                      fontSize: '0.76rem',
                      textDecoration: 'none',
                      border: `1px solid ${isSelected ? theme.primaryColor : '#e2e8f0'}`,
                      backgroundColor: isSelected ? '#eff6ff' : '#f8fafc',
                      color: isSelected ? theme.primaryColor : '#475569',
                    }}
                  >
                    #{tag}
                  </a>
                );
              })}
            </div>
          )}

          {data.products.length === 0 ? (
            <div
              data-empty-category={activeCategory || 'all'}
              style={{
                border: '1px dashed #cbd5e1',
                borderRadius: '12px',
                padding: '48px 16px',
                textAlign: 'center',
                color: '#64748b',
                fontSize: '0.95rem',
              }}
            >
              <div>
                {activeCategory || activeTag
                  ? `No published products found for ${[activeCategory, activeTag ? `#${activeTag}` : ''].filter(Boolean).join(' · ')}.`
                  : 'No published products yet.'}
              </div>
              {(activeCategory || activeTag) && (
                <div style={{ marginTop: '12px' }}>
                  <a
                    href="/products"
                    style={{ color: theme.primaryColor, fontSize: '0.86rem', fontWeight: 600, textDecoration: 'none' }}
                  >
                    View all products →
                  </a>
                </div>
              )}
            </div>
          ) : (
            <>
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
                      {product.categoryName && (
                        <div style={{ fontSize: '0.72rem', fontWeight: 600, color: theme.primaryColor }}>
                          {product.categoryName}
                        </div>
                      )}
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

              {totalPages > 1 && (
                <nav
                  aria-label="Pagination"
                  style={{
                    marginTop: '28px',
                    display: 'flex',
                    justifyContent: 'center',
                    alignItems: 'center',
                    gap: '12px',
                    fontSize: '0.86rem',
                  }}
                >
                  {currentPage > 1 && (
                    <a
                      href={buildProductsHref({
                        category: activeCategory || undefined,
                        tag: activeTag || undefined,
                        page: currentPage - 1,
                      })}
                      style={{
                        padding: '6px 12px',
                        borderRadius: '6px',
                        border: '1px solid #cbd5e1',
                        color: '#334155',
                        textDecoration: 'none',
                      }}
                    >
                      ← Prev
                    </a>
                  )}
                  <span style={{ color: '#64748b' }}>
                    Page {currentPage} / {totalPages}
                  </span>
                  {currentPage < totalPages && (
                    <a
                      href={buildProductsHref({
                        category: activeCategory || undefined,
                        tag: activeTag || undefined,
                        page: currentPage + 1,
                      })}
                      style={{
                        padding: '6px 12px',
                        borderRadius: '6px',
                        border: '1px solid #cbd5e1',
                        color: '#334155',
                        textDecoration: 'none',
                      }}
                    >
                      Next →
                    </a>
                  )}
                </nav>
              )}
            </>
          )}
        </div>
      </section>
    </PublicSiteShell>
  );
}
