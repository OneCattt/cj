import type { Metadata } from 'next';
import { notFound } from 'next/navigation';
import { parseSiteBrandConfig, parseThemeConfig } from '@cj/shared';
import { PublicSiteShell } from '../components/PublicSiteShell';
import { fetchPublicArticles, resolveRequestHost } from '../lib/public-site';

export const dynamic = 'force-dynamic';
export const revalidate = 0;

interface ArticlesPageProps {
  searchParams: Promise<{ category?: string; tag?: string; page?: string }>;
}

function buildArticlesHref(params: { category?: string; tag?: string; page?: number }): string {
  const q = new URLSearchParams();
  if (params.category) q.set('category', params.category);
  if (params.tag) q.set('tag', params.tag);
  if (params.page && params.page > 1) q.set('page', String(params.page));
  const str = q.toString();
  return str ? `/articles?${str}` : '/articles';
}

export async function generateMetadata({ searchParams }: ArticlesPageProps): Promise<Metadata> {
  const sp = await searchParams;
  const host = await resolveRequestHost();
  const pageNum = Math.max(1, Number(sp.page) || 1);
  const result = await fetchPublicArticles(host, sp.category, sp.tag, pageNum, 12);
  if (result.status !== 'ok') {
    return { title: 'Page Not Found', robots: { index: false, follow: false } };
  }
  const brand = parseSiteBrandConfig(result.data.siteBrandJson);
  return {
    title: `${sp.category ? `${sp.category} · ` : ''}Articles | ${brand.brandName || result.data.siteName}`,
  };
}

export default async function PublicArticlesListPage({ searchParams }: ArticlesPageProps) {
  const sp = await searchParams;
  const host = await resolveRequestHost();
  const pageNum = Math.max(1, Number(sp.page) || 1);
  const activeCategory = (sp.category || '').trim();
  const activeTag = (sp.tag || '').trim();
  const result = await fetchPublicArticles(host, activeCategory || undefined, activeTag || undefined, pageNum, 12);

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
  const totalPages = Math.max(1, Math.ceil(data.total / (data.pageSize || 12)));

  return (
    <PublicSiteShell
      siteId={data.siteId}
      siteName={data.siteName}
      host={data.host}
      activePath="/articles"
      navPages={data.navPages}
      theme={theme}
      siteBrandJson={data.siteBrandJson}
    >
      <section style={{ padding: '32px 0 56px' }}>
        <div className="cj-container">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'baseline', gap: '12px', marginBottom: '20px', flexWrap: 'wrap' }}>
            <h1 style={{ margin: 0, fontSize: 'clamp(1.5rem, 3vw, 2rem)', fontWeight: 700 }}>
              {activeCategory || 'Articles'}
            </h1>
            <span style={{ fontSize: '0.88rem', color: '#64748b' }}>
              {data.total} {data.total === 1 ? 'article' : 'articles'}
            </span>
          </div>

          {data.categories.length > 0 && (
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: '8px', marginBottom: '16px' }}>
              <a
                href={buildArticlesHref({ tag: activeTag || undefined })}
                style={{
                  padding: '6px 12px',
                  borderRadius: '999px',
                  fontSize: '0.82rem',
                  textDecoration: 'none',
                  border: `1px solid ${!activeCategory ? theme.primaryColor : '#cbd5e1'}`,
                  backgroundColor: !activeCategory ? theme.primaryColor : '#ffffff',
                  color: !activeCategory ? '#ffffff' : '#334155',
                }}
              >
                All Categories
              </a>
              {data.categories.map((cat) => {
                const selected =
                  activeCategory.toLowerCase() === cat.name.toLowerCase() ||
                  activeCategory.toLowerCase() === cat.slug.toLowerCase();
                return (
                  <a
                    key={cat.slug}
                    href={buildArticlesHref({ category: cat.slug, tag: activeTag || undefined })}
                    style={{
                      padding: '6px 12px',
                      borderRadius: '999px',
                      fontSize: '0.82rem',
                      textDecoration: 'none',
                      border: `1px solid ${selected ? theme.primaryColor : '#cbd5e1'}`,
                      backgroundColor: selected ? theme.primaryColor : '#ffffff',
                      color: selected ? '#ffffff' : '#334155',
                    }}
                  >
                    {cat.name} ({cat.productCount})
                  </a>
                );
              })}
            </div>
          )}

          {data.availableTags.length > 0 && (
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: '6px', marginBottom: '22px' }}>
              {data.availableTags.map((tag) => {
                const selected = activeTag.toLowerCase() === tag.toLowerCase();
                return (
                  <a
                    key={tag}
                    href={buildArticlesHref({ category: activeCategory || undefined, tag: selected ? undefined : tag })}
                    style={{
                      padding: '3px 10px',
                      borderRadius: '6px',
                      fontSize: '0.76rem',
                      textDecoration: 'none',
                      border: `1px solid ${selected ? theme.primaryColor : '#e2e8f0'}`,
                      backgroundColor: selected ? '#eff6ff' : '#f8fafc',
                      color: selected ? theme.primaryColor : '#475569',
                    }}
                  >
                    #{tag}
                  </a>
                );
              })}
            </div>
          )}

          {data.articles.length === 0 ? (
            <div style={{ border: '1px dashed #cbd5e1', borderRadius: '12px', padding: '48px 16px', textAlign: 'center', color: '#64748b' }}>
              No published articles found.
            </div>
          ) : (
            <>
              <div className="cj-product-grid">
                {data.articles.map((article) => (
                  <a
                    key={article.id}
                    href={`/articles/${encodeURIComponent(article.slug)}`}
                    className="cj-product-card"
                    data-article-slug={article.slug}
                    data-published-version={article.publishedVersionNo}
                  >
                    {article.coverImageUrl && (
                      <div style={{ aspectRatio: '16 / 9', backgroundColor: '#f8fafc', overflow: 'hidden' }}>
                        <img
                          src={article.coverImageUrl}
                          alt={article.title}
                          style={{ width: '100%', height: '100%', objectFit: 'cover', display: 'block' }}
                        />
                      </div>
                    )}
                    <div style={{ padding: '16px', display: 'flex', flexDirection: 'column', gap: '8px', flex: 1 }}>
                      {article.categoryName && (
                        <div style={{ fontSize: '0.74rem', fontWeight: 600, color: theme.primaryColor }}>
                          {article.categoryName}
                        </div>
                      )}
                      <h2 style={{ margin: 0, fontSize: '1.08rem', fontWeight: 600, lineHeight: 1.35 }}>
                        {article.title}
                      </h2>
                      {article.summary && (
                        <p style={{ margin: 0, fontSize: '0.88rem', color: '#64748b', lineHeight: 1.55, flex: 1 }}>
                          {article.summary}
                        </p>
                      )}
                      <div style={{ fontSize: '0.84rem', fontWeight: 600, color: theme.primaryColor }}>
                        Read Article →
                      </div>
                    </div>
                  </a>
                ))}
              </div>

              {totalPages > 1 && (
                <nav style={{ marginTop: '28px', display: 'flex', justifyContent: 'center', gap: '12px', fontSize: '0.86rem' }}>
                  {data.page > 1 && (
                    <a
                      href={buildArticlesHref({ category: activeCategory || undefined, tag: activeTag || undefined, page: data.page - 1 })}
                      style={{ padding: '6px 12px', borderRadius: '6px', border: '1px solid #cbd5e1', color: '#334155', textDecoration: 'none' }}
                    >
                      ← Prev
                    </a>
                  )}
                  <span style={{ color: '#64748b', alignSelf: 'center' }}>
                    Page {data.page} / {totalPages}
                  </span>
                  {data.page < totalPages && (
                    <a
                      href={buildArticlesHref({ category: activeCategory || undefined, tag: activeTag || undefined, page: data.page + 1 })}
                      style={{ padding: '6px 12px', borderRadius: '6px', border: '1px solid #cbd5e1', color: '#334155', textDecoration: 'none' }}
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
