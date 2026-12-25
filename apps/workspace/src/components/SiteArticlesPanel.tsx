import { FormEvent, useCallback, useEffect, useState } from 'react';
import {
  ApiError,
  apiRequest,
  ArticleDetailResponse,
  ArticleSummaryResponse,
  buildSitePublicUrl,
  formatUtcTime,
  MediaAssetResponse,
  ProductCategoryResponse,
  PublishArticleResponse,
  SaveArticleDraftRequest,
  WorkspaceMediaLibraryResponse,
} from '@cj/shared';
import { PrivateMediaImage } from './PrivateMediaImage';

interface SiteArticlesPanelProps {
  token: string;
  siteId: string;
  testDomain: string;
  onAuthExpired: () => void;
}

export function SiteArticlesPanel({ token, siteId, testDomain, onAuthExpired }: SiteArticlesPanelProps) {
  const [articles, setArticles] = useState<ArticleSummaryResponse[]>([]);
  const [categories, setCategories] = useState<ProductCategoryResponse[]>([]);
  const [mediaAssets, setMediaAssets] = useState<MediaAssetResponse[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [publishing, setPublishing] = useState(false);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  // 编辑字段
  const [title, setTitle] = useState('');
  const [summary, setSummary] = useState('');
  const [categoryName, setCategoryName] = useState('');
  const [tagsInput, setTagsInput] = useState('');
  const [coverImageAssetId, setCoverImageAssetId] = useState<string>('');
  const [bodyContent, setBodyContent] = useState('');
  const [publishStatus, setPublishStatus] = useState<'DRAFT' | 'PUBLISHED'>('DRAFT');
  const [publishedVersionNo, setPublishedVersionNo] = useState(0);
  const [slug, setSlug] = useState('');
  const [version, setVersion] = useState<number | null>(null);

  const [newCatName, setNewCatName] = useState('');

  const resetForm = useCallback(() => {
    setSelectedId(null);
    setTitle('');
    setSummary('');
    setCategoryName('');
    setTagsInput('');
    setCoverImageAssetId('');
    setBodyContent('');
    setPublishStatus('DRAFT');
    setPublishedVersionNo(0);
    setSlug('');
    setVersion(null);
  }, []);

  const applyDetail = useCallback((d: ArticleDetailResponse) => {
    setSelectedId(d.id);
    setTitle(d.title);
    setSummary(d.summary);
    setCategoryName(d.categoryName);
    setTagsInput(d.tags.join(', '));
    setCoverImageAssetId(d.coverImageAssetId || '');
    setBodyContent(d.bodyContent);
    setPublishStatus(d.publishStatus);
    setPublishedVersionNo(d.publishedVersionNo);
    setSlug(d.slug);
    setVersion(d.version);
  }, []);

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const [artRes, catRes, mediaRes] = await Promise.all([
        apiRequest<ArticleSummaryResponse[]>(`/api/workspace/sites/${siteId}/articles`, { token }),
        apiRequest<ProductCategoryResponse[]>(`/api/workspace/sites/${siteId}/article-categories`, { token }),
        apiRequest<WorkspaceMediaLibraryResponse>('/api/workspace/media', { token }),
      ]);
      setArticles(artRes.data);
      setCategories(catRes.data);
      setMediaAssets(mediaRes.data.items);
      return artRes.data;
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return null;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '加载文章列表失败' });
      return null;
    } finally {
      setLoading(false);
    }
  }, [siteId, token, onAuthExpired]);

  const openArticle = useCallback(
    async (id: string) => {
      try {
        const res = await apiRequest<ArticleDetailResponse>(
          `/api/workspace/sites/${siteId}/articles/${id}`,
          { token }
        );
        applyDetail(res.data);
      } catch (err) {
        if (err instanceof ApiError && err.status === 401) onAuthExpired();
      }
    },
    [siteId, token, applyDetail, onAuthExpired]
  );

  useEffect(() => {
    resetForm();
    void loadAll().then((list) => {
      if (list && list.length > 0) {
        void openArticle(list[0].id);
      }
    });
  }, [siteId, resetForm, loadAll, openArticle]);

  async function persistDraft(): Promise<ArticleDetailResponse | null> {
    const trimmedTitle = title.trim();
    if (!trimmedTitle) {
      setFeedback({ type: 'error', text: '请输入文章标题' });
      return null;
    }
    const payload: SaveArticleDraftRequest = {
      title: trimmedTitle,
      summary: summary.trim(),
      categoryName: categoryName.trim(),
      tags: tagsInput
        .split(/[,，]/)
        .map((t) => t.trim())
        .filter(Boolean),
      coverImageAssetId: coverImageAssetId || null,
      bodyContent,
      ...(selectedId ? { expectedVersion: version ?? undefined } : {}),
    };
    const res = selectedId
      ? await apiRequest<ArticleDetailResponse>(`/api/workspace/sites/${siteId}/articles/${selectedId}`, {
          method: 'PUT',
          token,
          body: payload,
        })
      : await apiRequest<ArticleDetailResponse>(`/api/workspace/sites/${siteId}/articles`, {
          method: 'POST',
          token,
          body: payload,
        });
    applyDetail(res.data);
    return res.data;
  }

  async function handleSave(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setFeedback(null);
    try {
      const saved = await persistDraft();
      if (!saved) return;
      await loadAll();
      setFeedback({ type: 'success', text: '文章草稿已保存（发布前不影响线上）' });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '保存文章草稿失败' });
    } finally {
      setSaving(false);
    }
  }

  async function handlePublish() {
    setPublishing(true);
    setFeedback(null);
    try {
      const saved = await persistDraft();
      if (!saved) return;
      const res = await apiRequest<PublishArticleResponse>(
        `/api/workspace/sites/${siteId}/articles/${saved.id}/publish`,
        { method: 'POST', token }
      );
      setPublishStatus('PUBLISHED');
      setPublishedVersionNo(res.data.publishedVersionNo);
      setSlug(res.data.slug);
      await loadAll();
      setFeedback({
        type: 'success',
        text: `文章已独立发布 v${res.data.publishedVersionNo}（${buildSitePublicUrl(res.data.testDomain, res.data.publicPath)}）`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '发布文章失败' });
    } finally {
      setPublishing(false);
    }
  }

  async function handleAddCategory(e: FormEvent) {
    e.preventDefault();
    if (!newCatName.trim()) return;
    try {
      await apiRequest(`/api/workspace/sites/${siteId}/article-categories`, {
        method: 'POST',
        token,
        body: { name: newCatName.trim() },
      });
      setNewCatName('');
      await loadAll();
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) onAuthExpired();
    }
  }

  const selectedCover = mediaAssets.find((m) => m.id === coverImageAssetId) || null;

  return (
    <div className="space-y-4">
      <form
        onSubmit={handleAddCategory}
        className="rounded-xl bg-white border border-slate-200 p-3.5 flex flex-wrap items-center gap-2"
      >
        <span className="text-xs text-slate-500">文章分类：</span>
        {categories.map((c) => (
          <span key={c.slug} className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs text-slate-700">
            {c.name} ({c.productCount})
          </span>
        ))}
        <input
          type="text"
          maxLength={128}
          value={newCatName}
          onChange={(e) => setNewCatName(e.target.value)}
          placeholder="新增文章分类"
          className="w-32 rounded border border-slate-300 px-2 py-1 text-xs"
        />
        <button
          type="submit"
          className="rounded border border-slate-300 px-2 py-1 text-xs text-slate-700 hover:bg-slate-50 cursor-pointer"
        >
          + 添加
        </button>
      </form>

      {feedback && (
        <div
          className={`rounded-lg px-4 py-2.5 text-sm border flex items-center justify-between ${
            feedback.type === 'success'
              ? 'bg-emerald-50 border-emerald-200 text-emerald-800'
              : 'bg-red-50 border-red-200 text-red-700'
          }`}
        >
          <span>{feedback.text}</span>
          <button type="button" onClick={() => setFeedback(null)} className="text-xs opacity-70 cursor-pointer">
            关闭
          </button>
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
        <aside className="lg:col-span-4 rounded-xl bg-white border border-slate-200 overflow-hidden">
          <div className="px-4 py-3 border-b border-slate-200 flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-900">站点文章（{articles.length}）</h3>
            <button
              type="button"
              onClick={resetForm}
              className="rounded bg-blue-600 px-2.5 py-1 text-xs font-medium text-white hover:bg-blue-700 cursor-pointer"
            >
              + 新建文章
            </button>
          </div>
          {loading && articles.length === 0 ? (
            <div className="py-10 text-center text-xs text-slate-500">加载中...</div>
          ) : articles.length === 0 ? (
            <div className="py-10 text-center text-xs text-slate-500">暂无文章</div>
          ) : (
            <ul className="divide-y divide-slate-100">
              {articles.map((a) => (
                <li key={a.id}>
                  <button
                    type="button"
                    onClick={() => void openArticle(a.id)}
                    className={`w-full text-left px-4 py-3 cursor-pointer ${
                      selectedId === a.id ? 'bg-blue-50/80' : 'hover:bg-slate-50'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-sm font-medium text-slate-900 truncate">{a.title}</span>
                      <span
                        className={`shrink-0 rounded-full px-2 py-0.5 text-[11px] font-medium ${
                          a.publishStatus === 'PUBLISHED'
                            ? 'bg-emerald-50 text-emerald-700'
                            : 'bg-amber-50 text-amber-700'
                        }`}
                      >
                        {a.publishStatus === 'PUBLISHED' ? `v${a.publishedVersionNo}` : '草稿'}
                      </span>
                    </div>
                    <div className="mt-1 text-xs text-slate-500">
                      {a.categoryName || '未分类'} · {formatUtcTime(a.updateTime)}
                    </div>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </aside>

        <section className="lg:col-span-8 rounded-xl bg-white border border-slate-200 p-5">
          <form onSubmit={handleSave} className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="text-sm font-semibold text-slate-900">
                {selectedId ? '编辑文章草稿' : '新建文章草稿'}
              </div>
              <div className="flex items-center gap-2">
                {publishStatus === 'PUBLISHED' && slug && (
                  <a
                    href={buildSitePublicUrl(testDomain, `/articles/${slug}`)}
                    target="_blank"
                    rel="noreferrer"
                    className="rounded border border-emerald-300 px-2.5 py-1 text-xs font-medium text-emerald-700 hover:bg-emerald-50"
                  >
                    阅读线上版 v{publishedVersionNo} ↗
                  </a>
                )}
                <button
                  type="submit"
                  disabled={saving}
                  className="rounded border border-slate-300 px-3 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50 cursor-pointer"
                >
                  {saving ? '保存中...' : '保存草稿'}
                </button>
                <button
                  type="button"
                  disabled={publishing}
                  onClick={() => void handlePublish()}
                  className="rounded bg-blue-600 px-3 py-1 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
                >
                  {publishing ? '发布中...' : '单独发布文章'}
                </button>
              </div>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">文章标题 *</label>
              <input
                type="text"
                required
                maxLength={200}
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                placeholder="例如：How to Choose Industrial Ball Valves"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">文章分类</label>
                <input
                  type="text"
                  list={`art-cats-${siteId}`}
                  maxLength={128}
                  value={categoryName}
                  onChange={(e) => setCategoryName(e.target.value)}
                  placeholder="例如：Industry News"
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                />
                <datalist id={`art-cats-${siteId}`}>
                  {categories.map((c) => (
                    <option key={c.slug} value={c.name} />
                  ))}
                </datalist>
              </div>
              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">标签（逗号分隔）</label>
                <input
                  type="text"
                  value={tagsInput}
                  onChange={(e) => setTagsInput(e.target.value)}
                  placeholder="Guide, Export, Valve"
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                />
              </div>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                封面图（从工作空间共享素材库复用）
              </label>
              <div className="flex items-center gap-3">
                <select
                  value={coverImageAssetId}
                  onChange={(e) => setCoverImageAssetId(e.target.value)}
                  className="flex-1 rounded-lg border border-slate-300 px-3 py-2 text-xs"
                >
                  <option value="">无封面图</option>
                  {mediaAssets.map((m) => (
                    <option key={m.id} value={m.id}>
                      {m.originalName} ({m.siteName || '共享库'})
                    </option>
                  ))}
                </select>
                {selectedCover && (
                  <div className="w-16 h-10 rounded overflow-hidden border border-slate-200 shrink-0">
                    <PrivateMediaImage
                      contentPath={selectedCover.contentPath}
                      token={token}
                      alt={selectedCover.originalName}
                      className="w-full h-full object-cover"
                    />
                  </div>
                )}
              </div>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">文章摘要</label>
              <input
                type="text"
                maxLength={500}
                value={summary}
                onChange={(e) => setSummary(e.target.value)}
                placeholder="简短摘要，展示于文章列表页"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">文章正文</label>
              <textarea
                rows={9}
                value={bodyContent}
                onChange={(e) => setBodyContent(e.target.value)}
                placeholder="输入文章正文内容..."
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
          </form>
        </section>
      </div>
    </div>
  );
}
