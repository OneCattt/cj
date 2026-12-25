import { useEffect, useMemo, useState } from 'react';
import {
  ApiError,
  apiRequest,
  buildSitePublicUrl,
  formatUtcTime,
  PageBlock,
  parseBlocksJson,
  parseThemeConfig,
  PublishPageResponse,
  sanitizeHref,
  SitePageDraftResponse,
  UpdateSitePageDraftRequest,
} from '@cj/shared';

interface PageDraftPanelProps {
  token: string;
  siteId: string;
  pageId: string;
  onClose: () => void;
  onAuthExpired: () => void;
  onChanged: () => Promise<boolean>;
}

const BLOCK_TYPE_LABELS: Record<string, string> = {
  'hero-banner': '首屏横幅',
  'product-grid': '推荐产品',
  'product-catalog': '产品列表',
  'brand-story': '品牌介绍',
  'contact-cta': '询盘引导',
  'inquiry-form': '询盘表单',
};

interface EditableField {
  key: string;
  label: string;
  multiline?: boolean;
}

function getEditableFields(blockType: string): EditableField[] {
  switch (blockType) {
    case 'hero-banner':
      return [
        { key: 'headline', label: '主标题' },
        { key: 'subheadline', label: '副标题', multiline: true },
        { key: 'ctaText', label: '按钮文案' },
        { key: 'ctaHref', label: '按钮链接' },
      ];
    case 'brand-story':
      return [
        { key: 'title', label: '区块标题' },
        { key: 'summary', label: '简介内容', multiline: true },
      ];
    case 'product-grid':
    case 'product-catalog':
      return [{ key: 'title', label: '区块标题' }];
    case 'contact-cta':
      return [
        { key: 'title', label: '引导标题' },
        { key: 'buttonText', label: '按钮文案' },
      ];
    case 'inquiry-form':
      return [
        { key: 'title', label: '表单标题' },
        { key: 'submitText', label: '提交按钮' },
      ];
    default:
      return [
        { key: 'title', label: '标题' },
        { key: 'summary', label: '内容', multiline: true },
      ];
  }
}

function asString(value: unknown, fallback = ''): string {
  return typeof value === 'string' ? value : fallback;
}

export function PageDraftPanel({
  token,
  siteId,
  pageId,
  onClose,
  onAuthExpired,
  onChanged,
}: PageDraftPanelProps) {
  const [draft, setDraft] = useState<SitePageDraftResponse | null>(null);
  const [title, setTitle] = useState('');
  const [blocks, setBlocks] = useState<PageBlock[]>([]);
  const [dirty, setDirty] = useState(false);

  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [publishing, setPublishing] = useState(false);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  useEffect(() => {
    let active = true;
    async function fetchDraft() {
      setLoading(true);
      setLoadError(null);
      setFeedback(null);
      try {
        const res = await apiRequest<SitePageDraftResponse>(
          `/api/workspace/sites/${siteId}/pages/${pageId}/draft`,
          { token }
        );
        if (!active) return;
        setDraft(res.data);
        setTitle(res.data.title);
        setBlocks(parseBlocksJson(res.data.draftBlocksJson));
        setDirty(false);
      } catch (err) {
        if (!active) return;
        if (err instanceof ApiError && err.status === 401) {
          onAuthExpired();
          return;
        }
        setLoadError(err instanceof Error ? err.message : '加载页面草稿失败');
      } finally {
        if (active) setLoading(false);
      }
    }
    void fetchDraft();
    return () => {
      active = false;
    };
  }, [token, siteId, pageId, onAuthExpired]);

  const theme = useMemo(() => parseThemeConfig(draft?.themeConfigJson), [draft?.themeConfigJson]);

  function updateBlockProp(blockId: string, key: string, value: string) {
    setBlocks((prev) =>
      prev.map((block) =>
        block.id === blockId
          ? { ...block, props: { ...(block.props || {}), [key]: value } }
          : block
      )
    );
    setDirty(true);
  }

  async function saveDraftInternal(): Promise<SitePageDraftResponse | null> {
    const trimmedTitle = title.trim();
    if (!trimmedTitle) {
      setFeedback({ type: 'error', text: '请输入页面标题' });
      return null;
    }
    const payload: UpdateSitePageDraftRequest = {
      title: trimmedTitle,
      draftBlocksJson: JSON.stringify(blocks),
    };
    const res = await apiRequest<SitePageDraftResponse>(
      `/api/workspace/sites/${siteId}/pages/${pageId}/draft`,
      {
        method: 'PUT',
        token,
        body: payload,
      }
    );
    setDraft(res.data);
    setTitle(res.data.title);
    setBlocks(parseBlocksJson(res.data.draftBlocksJson));
    setDirty(false);
    return res.data;
  }

  async function handleSaveDraft() {
    setSaving(true);
    setFeedback(null);
    try {
      const saved = await saveDraftInternal();
      if (!saved) return;
      const refreshed = await onChanged();
      setFeedback({
        type: 'success',
        text: refreshed
          ? '草稿已保存（线上版本未变更）'
          : '草稿已保存；站点列表刷新失败，请手动刷新，勿重复提交',
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '保存草稿失败',
      });
    } finally {
      setSaving(false);
    }
  }

  async function handlePublish() {
    setPublishing(true);
    setFeedback(null);
    try {
      if (dirty) {
        const saved = await saveDraftInternal();
        if (!saved) return;
      }
      const res = await apiRequest<PublishPageResponse>(
        `/api/workspace/sites/${siteId}/pages/${pageId}/publish`,
        {
          method: 'POST',
          token,
        }
      );
      setDraft((prev) =>
        prev
          ? {
              ...prev,
              publishStatus: 'PUBLISHED',
              publishedTitle: title.trim(),
              publishedVersionNo: res.data.publishedVersionNo,
              lastPublishedTime: res.data.publishedTime,
            }
          : prev
      );
      const refreshed = await onChanged();
      const publicUrl = buildSitePublicUrl(res.data.testDomain, res.data.path);
      setFeedback({
        type: 'success',
        text: refreshed
          ? `已发布 v${res.data.publishedVersionNo}（${publicUrl}）`
          : `已发布 v${res.data.publishedVersionNo}；站点列表刷新失败，请手动刷新，勿重复提交`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '发布失败',
      });
    } finally {
      setPublishing(false);
    }
  }

  if (loading) {
    return (
      <div className="rounded-xl bg-white border border-slate-200 p-10 text-center text-sm text-slate-500">
        加载页面草稿...
      </div>
    );
  }

  if (loadError || !draft) {
    return (
      <div className="rounded-xl bg-white border border-slate-200 p-6 space-y-4">
        <div className="rounded-lg bg-red-50 border border-red-200 px-4 py-3 text-sm text-red-700">
          {loadError || '无法加载页面草稿'}
        </div>
        <button
          type="button"
          onClick={onClose}
          className="rounded-md border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 cursor-pointer"
        >
          返回页面列表
        </button>
      </div>
    );
  }

  const publicUrl = buildSitePublicUrl(draft.testDomain, draft.path);

  return (
    <div className="space-y-4">
      <div className="rounded-xl bg-white border border-slate-200 px-5 py-4 flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-3 min-w-0">
          <button
            type="button"
            onClick={onClose}
            className="text-sm text-blue-600 hover:text-blue-700 cursor-pointer shrink-0"
          >
            ← 返回页面列表
          </button>
          <span className="text-slate-300">|</span>
          <span className="font-semibold text-slate-900 truncate">{draft.title}</span>
          <code className="rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-700">{draft.path}</code>
          <span
            className={`rounded-full px-2.5 py-0.5 text-xs font-medium ${
              draft.publishStatus === 'PUBLISHED'
                ? 'bg-emerald-50 text-emerald-700'
                : 'bg-amber-50 text-amber-700'
            }`}
          >
            {draft.publishStatus === 'PUBLISHED' ? `已发布 v${draft.publishedVersionNo}` : '未发布'}
          </span>
          {dirty && <span className="text-xs font-medium text-amber-600">未保存修改</span>}
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {draft.publishStatus === 'PUBLISHED' && (
            <a
              href={publicUrl}
              target="_blank"
              rel="noreferrer"
              className="rounded-md border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
            >
              访问线上页 ↗
            </a>
          )}
          <button
            type="button"
            onClick={() => void handleSaveDraft()}
            disabled={saving || publishing}
            className="rounded-md border border-slate-300 bg-white px-3.5 py-1.5 text-xs font-medium text-slate-800 hover:bg-slate-50 disabled:opacity-50 cursor-pointer"
          >
            {saving ? '保存中...' : '保存草稿'}
          </button>
          <button
            type="button"
            onClick={() => void handlePublish()}
            disabled={saving || publishing}
            className="rounded-md bg-blue-600 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
          >
            {publishing ? '发布中...' : dirty ? '保存并发布' : '发布页面'}
          </button>
        </div>
      </div>

      {feedback && (
        <div
          className={`rounded-lg px-4 py-3 text-sm border flex items-center justify-between ${
            feedback.type === 'success'
              ? 'bg-emerald-50 border-emerald-200 text-emerald-800'
              : 'bg-red-50 border-red-200 text-red-700'
          }`}
        >
          <span>{feedback.text}</span>
          <button
            type="button"
            onClick={() => setFeedback(null)}
            className="text-xs opacity-70 hover:opacity-100 cursor-pointer"
          >
            关闭
          </button>
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
        <div className="lg:col-span-5 rounded-xl bg-white border border-slate-200 p-5 space-y-5">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-900">草稿内容</h3>
            <span className="text-xs text-slate-400">更新于 {formatUtcTime(draft.updateTime)}</span>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">页面标题</label>
            <input
              type="text"
              value={title}
              maxLength={128}
              onChange={(e) => {
                setTitle(e.target.value);
                setDirty(true);
              }}
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none"
            />
          </div>

          <div className="space-y-4">
            {blocks.map((block, index) => {
              const fields = getEditableFields(block.type);
              return (
                <div key={block.id} className="rounded-lg border border-slate-200 bg-slate-50/70 p-4 space-y-3">
                  <div className="flex items-center justify-between text-xs">
                    <span className="font-semibold text-slate-800">
                      {index + 1}. {BLOCK_TYPE_LABELS[block.type] || block.type}
                    </span>
                    <code className="text-slate-400">{block.id}</code>
                  </div>
                  {fields.map((field) => {
                    const value = asString(block.props?.[field.key]);
                    return (
                      <div key={field.key}>
                        <label className="block text-xs font-medium text-slate-600 mb-1">
                          {field.label}
                        </label>
                        {field.multiline ? (
                          <textarea
                            rows={2}
                            value={value}
                            onChange={(e) => updateBlockProp(block.id, field.key, e.target.value)}
                            className="w-full rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-sm focus:border-blue-500 focus:outline-none"
                          />
                        ) : (
                          <input
                            type="text"
                            value={value}
                            onChange={(e) => updateBlockProp(block.id, field.key, e.target.value)}
                            className="w-full rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-sm focus:border-blue-500 focus:outline-none"
                          />
                        )}
                      </div>
                    );
                  })}
                </div>
              );
            })}
          </div>
        </div>

        <div className="lg:col-span-7 rounded-xl bg-white border border-slate-200 overflow-hidden">
          <div className="px-4 py-2.5 bg-slate-900 text-slate-200 flex items-center justify-between text-xs">
            <span className="font-medium">私有草稿预览 · {draft.siteName}</span>
            <code className="text-slate-400">
              {draft.testDomain}
              {draft.path === '/' ? '' : draft.path}
            </code>
          </div>

          <div style={{ fontFamily: theme.fontFamily, backgroundColor: theme.surfaceColor, color: theme.accentColor }}>
            <div className="px-6 h-12 border-b border-slate-200 flex items-center justify-between text-sm">
              <span className="font-bold">{draft.siteName}</span>
              <span className="text-xs font-medium" style={{ color: theme.primaryColor }}>
                {title || draft.title}
              </span>
            </div>

            {blocks.map((block) => {
              const props = block.props || {};
              if (block.type === 'hero-banner') {
                return (
                  <div
                    key={block.id}
                    className="px-6 py-10 text-white"
                    style={{ background: `linear-gradient(135deg, ${theme.accentColor} 0%, ${theme.primaryColor} 100%)` }}
                  >
                    <div className="text-2xl font-bold leading-snug">
                      {asString(props.headline, draft.siteName)}
                    </div>
                    {asString(props.subheadline) && (
                      <p className="mt-2.5 text-sm text-white/85 max-w-xl">{asString(props.subheadline)}</p>
                    )}
                    {asString(props.ctaText) && (
                      <span
                        className="mt-5 inline-block rounded-md bg-white px-4 py-2 text-xs font-semibold"
                        style={{ color: theme.accentColor }}
                        data-href={sanitizeHref(props.ctaHref, '#')}
                      >
                        {asString(props.ctaText)}
                      </span>
                    )}
                  </div>
                );
              }
              if (block.type === 'brand-story') {
                return (
                  <div key={block.id} className="px-6 py-8 bg-slate-50 border-b border-slate-200">
                    <div className="text-lg font-bold">{asString(props.title, 'About Us')}</div>
                    {asString(props.summary) && (
                      <p className="mt-2 text-sm text-slate-600 leading-relaxed">{asString(props.summary)}</p>
                    )}
                  </div>
                );
              }
              if (block.type === 'product-grid' || block.type === 'product-catalog') {
                return (
                  <div key={block.id} className="px-6 py-8 border-b border-slate-200">
                    <div className="text-lg font-bold">{asString(props.title, 'Products')}</div>
                    <div className="mt-4 grid grid-cols-3 gap-3">
                      {[1, 2, 3].map((idx) => (
                        <div key={idx} className="rounded-lg border border-slate-200 p-3">
                          <div className="h-16 rounded bg-slate-100 mb-2" />
                          <div className="text-xs font-medium text-slate-700">Product {idx}</div>
                        </div>
                      ))}
                    </div>
                  </div>
                );
              }
              if (block.type === 'contact-cta') {
                return (
                  <div key={block.id} className="px-6 py-8">
                    <div
                      className="rounded-xl px-5 py-6 text-white flex items-center justify-between gap-4"
                      style={{ backgroundColor: theme.accentColor }}
                    >
                      <span className="font-semibold">{asString(props.title, 'Ready to source?')}</span>
                      <span
                        className="rounded-md px-3.5 py-2 text-xs font-semibold text-white"
                        style={{ backgroundColor: theme.primaryColor }}
                      >
                        {asString(props.buttonText, 'Send Inquiry')}
                      </span>
                    </div>
                  </div>
                );
              }
              return (
                <div key={block.id} className="px-6 py-6 border-b border-slate-200">
                  <div className="text-base font-semibold">{asString(props.title, block.type)}</div>
                </div>
              );
            })}
          </div>
        </div>
      </div>
    </div>
  );
}
