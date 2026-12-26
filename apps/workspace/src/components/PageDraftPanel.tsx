import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Puck } from '@puckeditor/core';
import type { Data, Overrides } from '@puckeditor/core';
import '@puckeditor/core/puck.css';
import {
  ApiError,
  apiRequest,
  buildSitePublicUrl,
  cjBlocksToPuckData,
  cjBlockToPuckItem,
  PageBlock,
  PageSharedOverrideResponse,
  parseBlocksJson,
  parseThemeConfig,
  ProductSummaryResponse,
  PublicArticleSummaryItem,
  PublicContactFormResponse,
  PublicProductSummaryItem,
  puckDataToCjBlocks,
  puckItemToCjBlock,
  PublishPageResponse,
  PuckPageData,
  SiteContactFormResponse,
  SitePageDraftResponse,
  SitePageSummary,
  SiteSharedBlockResponse,
  SiteThemePresetResponse,
  UpdateSitePageDraftRequest,
  WorkspaceSavedBlockResponse,
  ArticleSummaryResponse,
} from '@cj/shared';
import {
  buildCjPuckConfig,
  CJ_PUCK_VIEWPORTS,
  CJ_PUCK_ZH_DICTIONARY,
  CJ_REGISTERED_BLOCK_TYPES,
  CjPuckMetadata,
  useCjPuck,
} from '../puck/cjPuckConfig';

import { PuckAiAssistantDrawer } from './PuckAiAssistantDrawer';

interface PageDraftPanelProps {
  token: string;
  siteId: string;
  pageId: string;
  sitePages?: SitePageSummary[];
  onSelectPage?: (nextPageId: string) => void;
  onClose: () => void;
  onAuthExpired: () => void;
  onChanged: () => Promise<boolean>;
}

interface LocalRecoveryPayload {
  title: string;
  blocks: PageBlock[];
  baseDraftVersion: number;
  savedAt: string;
}

const CJ_PUCK_IFRAME = { enabled: true, waitForStyles: false } as const;

function recoveryKey(siteId: string, pageId: string): string {
  return `cj_draft_recovery_${siteId}_${pageId}`;
}

/**
 * 嵌入 Puck 顶栏右侧的操作区：我的区块（保存/插入）、单页公共区块策略、保存草稿与手动发布（#23–#26、#31–#33）。
 */
function PuckToolboxDrawer({
  token,
  siteId,
  pageId,
  savedBlocks,
  sharedOverrides,
  onRefreshAux,
  onFeedback,
}: {
  token: string;
  siteId: string;
  pageId: string;
  savedBlocks: WorkspaceSavedBlockResponse[];
  sharedOverrides: PageSharedOverrideResponse[];
  onRefreshAux: () => Promise<void>;
  onFeedback: (fb: { type: 'success' | 'error'; text: string }) => void;
}) {
  const selectedItem = useCjPuck((s) => s.selectedItem);
  const dispatch = useCjPuck((s) => s.dispatch);

  const [open, setOpen] = useState(false);
  const [saveName, setSaveName] = useState('');
  const [busy, setBusy] = useState(false);

  async function handleSaveSelected() {
    if (!selectedItem) {
      onFeedback({ type: 'error', text: '请先在画布或图层中选中一个区块' });
      return;
    }
    setBusy(true);
    try {
      const cjBlock = puckItemToCjBlock({
        type: selectedItem.type,
        props: selectedItem.props as Record<string, unknown> & { id: string },
      });
      const name = saveName.trim() || `${cjBlock.type} 设计`;
      await apiRequest<WorkspaceSavedBlockResponse>('/api/workspace/block-library', {
        method: 'POST',
        token,
        body: {
          sourceSiteId: Number(siteId),
          name,
          category: cjBlock.type,
          blockJson: JSON.stringify(cjBlock),
        },
      });
      setSaveName('');
      await onRefreshAux();
      onFeedback({ type: 'success', text: `已将选中区块保存为「${name}」` });
    } catch (err) {
      onFeedback({ type: 'error', text: err instanceof Error ? err.message : '保存到我的区块失败' });
    } finally {
      setBusy(false);
    }
  }

  async function handleInsertSaved(savedId: string) {
    setBusy(true);
    try {
      const res = await apiRequest<WorkspaceSavedBlockResponse>(
        `/api/workspace/block-library/${savedId}/instantiate?targetSiteId=${siteId}`,
        { method: 'POST', token }
      );
      const cjBlock = JSON.parse(res.data.blockJson) as PageBlock;
      const puckItem = cjBlockToPuckItem(cjBlock, CJ_REGISTERED_BLOCK_TYPES);
      dispatch({
        type: 'setData',
        recordHistory: true,
        data: (prev: Data) => ({
          ...prev,
          content: [...(prev.content || []), puckItem as any],
        }),
      });
      if (res.data.requiresRebind && res.data.rebindHints.length > 0) {
        onFeedback({ type: 'success', text: `已插入独立副本；${res.data.rebindHints[0]}` });
      } else {
        onFeedback({ type: 'success', text: `已插入「${res.data.name}」独立副本` });
      }
    } catch (err) {
      onFeedback({ type: 'error', text: err instanceof Error ? err.message : '插入我的区块失败' });
    } finally {
      setBusy(false);
    }
  }

  async function handleDeleteSaved(savedId: string) {
    try {
      await apiRequest(`/api/workspace/block-library/${savedId}`, { method: 'DELETE', token });
      await onRefreshAux();
      onFeedback({ type: 'success', text: '已从我的区块移除（页面已有区块不受影响）' });
    } catch {
      // ignore
    }
  }

  async function handleChangeOverride(slotKey: 'header' | 'footer', mode: 'FOLLOW' | 'HIDDEN' | 'DETACHED') {
    try {
      await apiRequest(`/api/workspace/sites/${siteId}/pages/${pageId}/shared-overrides/${slotKey}`, {
        method: 'PUT',
        token,
        body: { overrideMode: mode },
      });
      await onRefreshAux();
      onFeedback({
        type: 'success',
        text: `本页${slotKey === 'header' ? '页眉' : '页脚'}已切换为「${
          mode === 'FOLLOW' ? '跟随全站' : mode === 'HIDDEN' ? '单页隐藏' : '解除关联独立编辑'
        }」`,
      });
    } catch (err) {
      onFeedback({ type: 'error', text: err instanceof Error ? err.message : '切换公共区块策略失败' });
    }
  }

  return (
    <div className="relative">
      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        className="rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 cursor-pointer"
      >
        我的区块 / 公共页眉页脚
      </button>

      {open && (
        <div className="absolute right-0 top-10 z-50 w-80 rounded-xl bg-white border border-slate-200 shadow-lg p-4 space-y-4 text-xs">
          <div className="flex items-center justify-between">
            <span className="font-semibold text-slate-900">我的区块与公共区块</span>
            <button type="button" onClick={() => setOpen(false)} className="text-slate-400 hover:text-slate-700 cursor-pointer">
              关闭
            </button>
          </div>

          {/* 公共区块单页覆盖策略（#31） */}
          <div className="space-y-2 border-b border-slate-200 pb-3">
            <div className="font-semibold text-slate-800">本页公共页眉 / 页脚</div>
            <div className="text-[11px] text-slate-500">
              跟随全站将在公共区块发布后自动同步；单页隐藏恢复后仍跟随；解除关联后独立编辑。
            </div>
            {(['header', 'footer'] as const).map((slot) => {
              const cur = sharedOverrides.find((o) => o.slotKey === slot)?.overrideMode || 'FOLLOW';
              return (
                <div key={slot} className="flex items-center justify-between gap-2">
                  <span className="text-slate-700">{slot === 'header' ? '全站页眉' : '全站页脚'}</span>
                  <select
                    value={cur}
                    onChange={(e) =>
                      void handleChangeOverride(slot, e.target.value as 'FOLLOW' | 'HIDDEN' | 'DETACHED')
                    }
                    className="rounded border border-slate-300 bg-white px-2 py-1 text-xs"
                  >
                    <option value="FOLLOW">跟随全站</option>
                    <option value="HIDDEN">单页隐藏</option>
                    <option value="DETACHED">解除关联</option>
                  </select>
                </div>
              );
            })}
          </div>

          {/* 我的区块（#32） */}
          <div className="space-y-2">
            <div className="font-semibold text-slate-800">我的区块（工作空间共享 · {savedBlocks.length}）</div>
            <div className="flex gap-1.5">
              <input
                type="text"
                value={saveName}
                onChange={(e) => setSaveName(e.target.value)}
                placeholder={selectedItem ? `命名保存「${selectedItem.type}」` : '请先选中画布区块'}
                className="flex-1 rounded border border-slate-300 px-2 py-1 text-xs"
              />
              <button
                type="button"
                disabled={busy || !selectedItem}
                onClick={() => void handleSaveSelected()}
                className="rounded bg-blue-600 px-2.5 py-1 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-40 cursor-pointer shrink-0"
              >
                保存选中
              </button>
            </div>

            {savedBlocks.length === 0 ? (
              <div className="text-[11px] text-slate-400 py-1">暂无已保存设计</div>
            ) : (
              <div className="space-y-1.5 max-h-44 overflow-y-auto">
                {savedBlocks.map((sb) => (
                  <div key={sb.id} className="rounded border border-slate-200 p-2 flex items-center justify-between gap-2">
                    <div className="min-w-0">
                      <div className="font-medium text-slate-800 truncate">{sb.name}</div>
                      <div className="text-[10px] text-slate-400 truncate">{sb.previewSummary}</div>
                    </div>
                    <div className="flex items-center gap-1 shrink-0">
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => void handleInsertSaved(sb.id)}
                        className="rounded bg-blue-50 px-2 py-0.5 text-[11px] font-medium text-blue-700 hover:bg-blue-100 cursor-pointer"
                      >
                        插入
                      </button>
                      <button
                        type="button"
                        onClick={() => void handleDeleteSaved(sb.id)}
                        className="rounded px-1.5 py-0.5 text-[11px] text-rose-600 hover:bg-rose-50 cursor-pointer"
                      >
                        删
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}

export function PageDraftPanel({
  token,
  siteId,
  pageId,
  sitePages = [],
  onSelectPage,
  onClose,
  onAuthExpired,
  onChanged,
}: PageDraftPanelProps) {
  const puckConfig = useMemo(() => buildCjPuckConfig(), []);

  const [draft, setDraft] = useState<SitePageDraftResponse | null>(null);
  const [puckInstanceKey, setPuckInstanceKey] = useState(0);
  const [initialPuckData, setInitialPuckData] = useState<PuckPageData>({
    root: { props: { title: '' } },
    content: [],
  });

  // 实时草稿引用（绝不在保存回调中用旧响应覆盖期间产生的新编辑，#24）
  const latestCjRef = useRef<{ title: string; blocks: PageBlock[] }>({ title: '', blocks: [] });
  const draftVersionRef = useRef<number>(0);
  const editSeqRef = useRef<number>(0);
  const savedSeqRef = useRef<number>(0);
  const saveReqSeqRef = useRef<number>(0);
  const hydratedRef = useRef<boolean>(false);

  const [dirty, setDirty] = useState(false);
  const [editTick, setEditTick] = useState(0);
  const [autoSaveState, setAutoSaveState] = useState<'idle' | 'saving' | 'saved' | 'error' | 'conflict'>('idle');
  const [autoSaveError, setAutoSaveError] = useState<string | null>(null);
  const [recoveredLocal, setRecoveredLocal] = useState(false);

  // 多主题预设实时预览、共享区块、我的区块及当前站真实业务数据（#26、#31、#32、#33）
  const [themePresets, setThemePresets] = useState<SiteThemePresetResponse[]>([]);
  const [previewPresetId, setPreviewPresetId] = useState<string>('active');
  const [sharedBlocks, setSharedBlocks] = useState<SiteSharedBlockResponse[]>([]);
  const [sharedOverrides, setSharedOverrides] = useState<PageSharedOverrideResponse[]>([]);
  const [savedBlocks, setSavedBlocks] = useState<WorkspaceSavedBlockResponse[]>([]);
  const [siteProducts, setSiteProducts] = useState<PublicProductSummaryItem[]>([]);
  const [siteArticles, setSiteArticles] = useState<PublicArticleSummaryItem[]>([]);
  const [siteForm, setSiteForm] = useState<PublicContactFormResponse | null>(null);

  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [publishing, setPublishing] = useState(false);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  const loadAuxData = useCallback(async () => {
    try {
      const [presetsRes, sharedRes, ovRes, libRes, prodsRes, artsRes, formsRes] = await Promise.all([
        apiRequest<SiteThemePresetResponse[]>(`/api/workspace/sites/${siteId}/themes`, { token }).catch(() => null),
        apiRequest<SiteSharedBlockResponse[]>(`/api/workspace/sites/${siteId}/shared-blocks`, { token }).catch(() => null),
        apiRequest<PageSharedOverrideResponse[]>(
          `/api/workspace/sites/${siteId}/pages/${pageId}/shared-overrides`,
          { token }
        ).catch(() => null),
        apiRequest<WorkspaceSavedBlockResponse[]>('/api/workspace/block-library', { token }).catch(() => null),
        apiRequest<ProductSummaryResponse[]>(`/api/workspace/sites/${siteId}/products`, { token }).catch(() => null),
        apiRequest<ArticleSummaryResponse[]>(`/api/workspace/sites/${siteId}/articles`, { token }).catch(() => null),
        apiRequest<SiteContactFormResponse[]>(`/api/workspace/sites/${siteId}/forms`, { token }).catch(() => null),
      ]);

      if (presetsRes) setThemePresets(presetsRes.data);
      if (sharedRes) setSharedBlocks(sharedRes.data);
      if (ovRes) setSharedOverrides(ovRes.data);
      if (libRes) setSavedBlocks(libRes.data);

      // 仅展示当前站点已上架产品与文章（绝不回读源站数据，#33、#37、#39）
      if (prodsRes) {
        setSiteProducts(
          prodsRes.data
            .filter((p) => p.publishStatus === 'PUBLISHED')
            .map((p) => ({
              id: p.id,
              slug: p.slug,
              name: p.name,
              modelNo: p.modelNo,
              categoryName: p.categoryName,
              tags: p.tags,
              summary: '',
              coverImageUrl: null,
              imageCount: p.imageCount,
              publishedVersionNo: p.publishedVersionNo,
              lastPublishedTime: p.updateTime,
            }))
        );
      }
      if (artsRes) {
        setSiteArticles(
          artsRes.data
            .filter((a) => a.publishStatus === 'PUBLISHED')
            .map((a) => ({
              id: a.id,
              slug: a.slug,
              title: a.title,
              summary: a.summary,
              categoryName: a.categoryName,
              tags: a.tags,
              coverImageUrl: null,
              publishedVersionNo: a.publishedVersionNo,
              lastPublishedTime: a.lastPublishedTime,
            }))
        );
      }
      if (formsRes && formsRes.data.length > 0) {
        const contact = formsRes.data.find((f) => f.formKey === 'contact') || formsRes.data[0];
        setSiteForm({
          formId: contact.id,
          formKey: contact.formKey,
          name: contact.name,
          publishedVersionNo: contact.publishedVersionNo,
          fields: contact.publishedFields.length > 0 ? contact.publishedFields : contact.draftFields,
        });
      }
    } catch {
      // 辅助数据失败不阻断编辑器主链路
    }
  }, [token, siteId, pageId]);

  const loadServerDraft = useCallback(
    async (ignoreLocalRecovery = false) => {
      setLoading(true);
      setLoadError(null);
      setFeedback(null);
      setAutoSaveError(null);
      hydratedRef.current = false;

      try {
        const res = await apiRequest<SitePageDraftResponse>(
          `/api/workspace/sites/${siteId}/pages/${pageId}/draft`,
          { token }
        );
        const serverData = res.data;
        const serverBlocks = parseBlocksJson(serverData.draftBlocksJson);
        draftVersionRef.current = serverData.draftVersion ?? 0;
        setDraft(serverData);

        let chosenTitle = serverData.title;
        let chosenBlocks = serverBlocks;
        let isRecovered = false;

        if (!ignoreLocalRecovery && typeof window !== 'undefined') {
          const rawLocal = localStorage.getItem(recoveryKey(siteId, pageId));
          if (rawLocal) {
            try {
              const parsed = JSON.parse(rawLocal) as LocalRecoveryPayload;
              if (
                typeof parsed.title === 'string' &&
                Array.isArray(parsed.blocks) &&
                (parsed.title !== serverData.title || JSON.stringify(parsed.blocks) !== JSON.stringify(serverBlocks))
              ) {
                chosenTitle = parsed.title;
                chosenBlocks = parsed.blocks;
                isRecovered = true;
              }
            } catch {
              localStorage.removeItem(recoveryKey(siteId, pageId));
            }
          }
        } else if (typeof window !== 'undefined') {
          localStorage.removeItem(recoveryKey(siteId, pageId));
        }

        const nextPuckData = cjBlocksToPuckData(chosenTitle, chosenBlocks, CJ_REGISTERED_BLOCK_TYPES);
        latestCjRef.current = puckDataToCjBlocks(nextPuckData);
        setInitialPuckData(nextPuckData);
        setPuckInstanceKey((k) => k + 1);

        if (isRecovered) {
          editSeqRef.current += 1;
          setDirty(true);
          setRecoveredLocal(true);
          setAutoSaveState('idle');
          setEditTick((t) => t + 1);
        } else {
          savedSeqRef.current = editSeqRef.current;
          setDirty(false);
          setRecoveredLocal(false);
          setAutoSaveState('saved');
        }
        hydratedRef.current = true;
      } catch (err) {
        if (err instanceof ApiError && err.status === 401) {
          onAuthExpired();
          return;
        }
        setLoadError(err instanceof Error ? err.message : '加载页面草稿失败');
      } finally {
        setLoading(false);
      }
    },
    [token, siteId, pageId, onAuthExpired]
  );

  useEffect(() => {
    void loadServerDraft(false);
    void loadAuxData();
  }, [loadServerDraft, loadAuxData]);

  const handlePuckChange = useCallback(
    (nextData: Data) => {
      if (!hydratedRef.current) return;
      const converted = puckDataToCjBlocks(nextData as unknown as PuckPageData);
      const prev = latestCjRef.current;
      const prevJson = JSON.stringify(prev.blocks);
      const nextJson = JSON.stringify(converted.blocks);
      if (prev.title === converted.title && prevJson === nextJson) {
        return;
      }
      latestCjRef.current = converted;
      editSeqRef.current += 1;
      setDirty(true);
      setEditTick((t) => t + 1);
      setAutoSaveState((curr) => (curr === 'conflict' ? 'conflict' : 'idle'));

      if (typeof window !== 'undefined') {
        const payload: LocalRecoveryPayload = {
          title: converted.title,
          blocks: converted.blocks,
          baseDraftVersion: draftVersionRef.current,
          savedAt: new Date().toISOString(),
        };
        localStorage.setItem(recoveryKey(siteId, pageId), JSON.stringify(payload));
      }
    },
    [siteId, pageId]
  );

  const performSave = useCallback(
    async (isAuto: boolean): Promise<SitePageDraftResponse | null> => {
      const snapshot = {
        title: latestCjRef.current.title.trim(),
        blocks: latestCjRef.current.blocks,
      };
      if (!snapshot.title) {
        if (!isAuto) setFeedback({ type: 'error', text: '请输入页面标题' });
        return null;
      }

      const capturedEditSeq = editSeqRef.current;
      const reqSeq = ++saveReqSeqRef.current;
      if (isAuto) {
        setAutoSaveState('saving');
      } else {
        setSaving(true);
        setFeedback(null);
      }
      setAutoSaveError(null);

      try {
        const payload: UpdateSitePageDraftRequest = {
          title: snapshot.title,
          draftBlocksJson: JSON.stringify(snapshot.blocks),
          expectedDraftVersion: draftVersionRef.current,
        };
        const res = await apiRequest<SitePageDraftResponse>(
          `/api/workspace/sites/${siteId}/pages/${pageId}/draft`,
          { method: 'PUT', token, body: payload }
        );

        // 总是推进服务端已知版本；但若期间用户继续编辑（editSeqRef > capturedEditSeq），绝不清除新修改（#24）
        if (res.data.draftVersion >= draftVersionRef.current) {
          draftVersionRef.current = res.data.draftVersion;
        }
        setDraft(res.data);

        if (reqSeq !== saveReqSeqRef.current || editSeqRef.current > capturedEditSeq) {
          // 仍有更新的本地改动待保存
          setDirty(true);
          setAutoSaveState('idle');
          return res.data;
        }

        savedSeqRef.current = capturedEditSeq;
        setDirty(false);
        setRecoveredLocal(false);
        setAutoSaveState('saved');
        if (typeof window !== 'undefined') {
          localStorage.removeItem(recoveryKey(siteId, pageId));
        }
        if (!isAuto) {
          const refreshed = await onChanged();
          setFeedback({
            type: 'success',
            text: refreshed
              ? `草稿已保存 v${draftVersionRef.current}（线上版本未变更）`
              : `草稿已保存 v${draftVersionRef.current}；站点列表刷新失败，请手动刷新`,
          });
        }
        return res.data;
      } catch (err) {
        if (reqSeq !== saveReqSeqRef.current) return null;
        if (err instanceof ApiError && err.status === 401) {
          onAuthExpired();
          return null;
        }
        if (err instanceof ApiError && err.status === 409) {
          setAutoSaveState('conflict');
          setAutoSaveError(err.message);
          if (!isAuto) setFeedback({ type: 'error', text: err.message });
          return null;
        }
        const msg = err instanceof Error ? err.message : '保存草稿失败，请重试';
        setAutoSaveState('error');
        setAutoSaveError(msg);
        if (!isAuto) setFeedback({ type: 'error', text: msg });
        return null;
      } finally {
        if (!isAuto) setSaving(false);
      }
    },
    [token, siteId, pageId, onAuthExpired, onChanged]
  );

  // 防抖自动保存（1.2s，#24）
  useEffect(() => {
    if (!draft || !dirty || saving || publishing || autoSaveState === 'conflict') {
      return;
    }
    const timer = window.setTimeout(() => {
      void performSave(true);
    }, 1200);
    return () => window.clearTimeout(timer);
  }, [draft, dirty, editTick, saving, publishing, autoSaveState, performSave]);

  const handlePublish = useCallback(async () => {
    setPublishing(true);
    setFeedback(null);
    try {
      if (dirty) {
        const saved = await performSave(false);
        if (!saved) return;
      }
      const res = await apiRequest<PublishPageResponse>(
        `/api/workspace/sites/${siteId}/pages/${pageId}/publish`,
        { method: 'POST', token }
      );
      setDraft((prev) =>
        prev
          ? {
              ...prev,
              publishStatus: 'PUBLISHED',
              publishedTitle: latestCjRef.current.title.trim(),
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
          : `已发布 v${res.data.publishedVersionNo}；站点列表刷新失败，请手动刷新`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '发布失败' });
    } finally {
      setPublishing(false);
    }
  }, [dirty, performSave, siteId, pageId, token, onChanged, onAuthExpired]);

  const effectiveTheme = useMemo(() => {
    if (previewPresetId !== 'active') {
      const preset = themePresets.find((p) => p.id === previewPresetId);
      if (preset) return parseThemeConfig(preset.themeConfigJson);
    }
    return parseThemeConfig(draft?.themeConfigJson);
  }, [previewPresetId, themePresets, draft?.themeConfigJson]);

  const puckMetadata: CjPuckMetadata = useMemo(
    () => ({
      siteName: draft?.siteName || 'Site',
      theme: effectiveTheme,
      featuredProducts: siteProducts,
      featuredArticles: siteArticles,
      contactForm: siteForm,
      sharedBlocks,
      sharedOverrides,
    }),
    [draft?.siteName, effectiveTheme, siteProducts, siteArticles, siteForm, sharedBlocks, sharedOverrides]
  );

  const puckOverrides: Partial<Overrides> = useMemo(
    () => ({
      headerActions: () => (
        <div className="flex flex-wrap items-center gap-2">
          <PuckAiAssistantDrawer
            token={token}
            siteId={siteId}
            pageId={pageId}
            siteName={draft?.siteName || ''}
            draftVersion={draft?.draftVersion ?? 0}
            isHome={Boolean(draft?.home)}
            onDraftVersionSynced={async () => {
              await loadServerDraft(true);
              await onChanged();
            }}
            onFeedback={setFeedback}
          />
          <PuckToolboxDrawer
            token={token}
            siteId={siteId}
            pageId={pageId}
            savedBlocks={savedBlocks}
            sharedOverrides={sharedOverrides}
            onRefreshAux={loadAuxData}
            onFeedback={setFeedback}
          />
          <button
            type="button"
            onClick={() => void performSave(false)}
            disabled={saving || publishing || autoSaveState === 'conflict'}
            className="rounded-md border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-800 hover:bg-slate-50 disabled:opacity-50 cursor-pointer"
          >
            {saving ? '保存中...' : '保存草稿'}
          </button>
          <button
            type="button"
            onClick={() => void handlePublish()}
            disabled={saving || publishing || autoSaveState === 'conflict'}
            className="rounded-md bg-blue-600 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
          >
            {publishing ? '发布中...' : dirty ? '保存并发布' : '发布页面'}
          </button>
        </div>
      ),
    }),
    [token, siteId, pageId, draft?.siteName, draft?.draftVersion, draft?.home, loadServerDraft, onChanged, savedBlocks, sharedOverrides, loadAuxData, performSave, handlePublish, saving, publishing, autoSaveState, dirty]
  );

  // 检测当前页中依赖产品/表单但目标站点尚未绑定或尚未上架的提示（#33 跨站复制主题与区块重绑提示）
  const missingBindingHints = useMemo(() => {
    const hints: string[] = [];
    const prodSlugs = new Set(siteProducts.map((p) => p.slug));
    const currentBlocks = latestCjRef.current.blocks;
    let needsProductHint = false;
    let missingSlugHint = false;
    for (const blk of currentBlocks) {
      if (blk.type.startsWith('product-detail-')) {
        const boundSlug = typeof blk.props?.productSlug === 'string' ? blk.props.productSlug.trim() : '';
        if (boundSlug && !prodSlugs.has(boundSlug)) {
          missingSlugHint = true;
        } else if (!boundSlug && siteProducts.length === 0) {
          needsProductHint = true;
        }
      } else if (
        (blk.type === 'product-grid' || blk.type === 'product-catalog' || blk.type.startsWith('catalog-')) &&
        siteProducts.length === 0
      ) {
        needsProductHint = true;
      }
    }
    if (missingSlugHint) {
      hints.push('部分商品详情区块绑定的产品 Slug 在当前站点未找到，请在右侧属性面板重新绑定当前站已上架产品。');
    } else if (needsProductHint) {
      hints.push('当前页面包含商品区块，但当前站点尚无已上架产品（绝不回读其他站点产品），请在「产品管理」发布后自动展示。');
    }
    return hints;
  }, [siteProducts, editTick]);

  if (loading) {
    return (
      <div className="rounded-xl bg-white border border-slate-200 p-10 text-center text-sm text-slate-500">
        正在初始化 Puck 可视化编辑器...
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
    <div className="space-y-3">
      {/* 顶部 CJ 状态栏：返回/切页、主题预设预览、草稿版本与断网/冲突恢复 */}
      <div className="rounded-xl bg-white border border-slate-200 px-4 py-2.5 flex flex-wrap items-center justify-between gap-3 text-xs">
        <div className="flex flex-wrap items-center gap-2.5 min-w-0">
          <button
            type="button"
            onClick={onClose}
            className="text-blue-600 hover:text-blue-700 font-medium cursor-pointer shrink-0"
          >
            ← 返回页面
          </button>
          <span className="text-slate-300">|</span>

          {sitePages.length > 1 && onSelectPage ? (
            <select
              aria-label="切换编辑页面"
              value={pageId}
              onChange={(e) => onSelectPage(e.target.value)}
              className="rounded border border-slate-300 bg-white px-2 py-1 text-xs font-medium text-slate-800"
            >
              {sitePages.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.title} ({p.path})
                </option>
              ))}
            </select>
          ) : (
            <span className="font-semibold text-slate-900">{draft.title}</span>
          )}

          <code className="rounded bg-slate-100 px-1.5 py-0.5 text-slate-700">{draft.path}</code>
          <span
            className={`rounded-full px-2 py-0.5 font-medium ${
              draft.publishStatus === 'PUBLISHED'
                ? 'bg-emerald-50 text-emerald-700'
                : 'bg-amber-50 text-amber-700'
            }`}
          >
            {draft.publishStatus === 'PUBLISHED' ? `线上 v${draft.publishedVersionNo}` : '未发布'}
          </span>
          <span className="text-slate-400">草稿 v{draft.draftVersion}</span>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          {/* 在 Puck 画布中实时预览不同主题预设（仅预览不改线上，#26） */}
          {themePresets.length > 0 && (
            <label className="inline-flex items-center gap-1.5 text-slate-600">
              <span>画布主题预览</span>
              <select
                value={previewPresetId}
                onChange={(e) => setPreviewPresetId(e.target.value)}
                className="rounded border border-slate-300 bg-white px-2 py-1 text-xs text-slate-800"
              >
                <option value="active">当前启用主题</option>
                {themePresets.map((tp) => (
                  <option key={tp.id} value={tp.id}>
                    {tp.name}
                    {tp.active ? '（启用中）' : '（仅预览）'}
                  </option>
                ))}
              </select>
            </label>
          )}

          {autoSaveState === 'saving' && <span className="text-slate-500">自动保存中...</span>}
          {autoSaveState === 'saved' && !dirty && <span className="text-emerald-700 font-medium">已自动保存</span>}
          {dirty && autoSaveState === 'idle' && <span className="text-amber-600">待自动保存...</span>}
          {autoSaveState === 'error' && (
            <button
              type="button"
              onClick={() => void performSave(false)}
              className="rounded bg-rose-50 border border-rose-200 px-2 py-1 font-medium text-rose-700 hover:bg-rose-100 cursor-pointer"
            >
              保存失败，点击重试
            </button>
          )}
          {autoSaveState === 'conflict' && (
            <button
              type="button"
              onClick={() => void loadServerDraft(true)}
              className="rounded bg-rose-600 px-2 py-1 font-medium text-white hover:bg-rose-700 cursor-pointer"
            >
              版本冲突，加载最新
            </button>
          )}

          {draft.publishStatus === 'PUBLISHED' && (
            <a
              href={publicUrl}
              target="_blank"
              rel="noreferrer"
              className="rounded border border-slate-300 px-2.5 py-1 font-medium text-slate-700 hover:bg-slate-50"
            >
              线上页 ↗
            </a>
          )}
        </div>
      </div>

      {recoveredLocal && (
        <div className="rounded-lg bg-amber-50 border border-amber-200 px-4 py-2 text-xs text-amber-900 flex items-center justify-between">
          <span>已自动恢复本地未同步草稿。</span>
          <button
            type="button"
            onClick={() => void loadServerDraft(true)}
            className="underline font-medium hover:text-amber-700 cursor-pointer"
          >
            放弃并加载服务端版本
          </button>
        </div>
      )}

      {autoSaveError && (
        <div className="rounded-lg bg-rose-50 border border-rose-200 px-4 py-2 text-xs text-rose-800 flex items-center justify-between gap-2">
          <span>{autoSaveError}</span>
          {autoSaveState === 'conflict' ? (
            <button
              type="button"
              onClick={() => void loadServerDraft(true)}
              className="rounded bg-rose-600 px-2.5 py-1 text-white font-medium cursor-pointer shrink-0"
            >
              加载最新草稿
            </button>
          ) : (
            <button
              type="button"
              onClick={() => void performSave(false)}
              className="rounded bg-rose-600 px-2.5 py-1 text-white font-medium cursor-pointer shrink-0"
            >
              立即重试
            </button>
          )}
        </div>
      )}

      {missingBindingHints.length > 0 && (
        <div className="rounded-lg bg-sky-50 border border-sky-200 px-4 py-2 text-xs text-sky-900">
          {missingBindingHints.join(' ')}
        </div>
      )}

      {feedback && (
        <div
          className={`rounded-lg px-4 py-2.5 text-xs border flex items-center justify-between ${
            feedback.type === 'success'
              ? 'bg-emerald-50 border-emerald-200 text-emerald-800'
              : 'bg-red-50 border-red-200 text-red-700'
          }`}
        >
          <span>{feedback.text}</span>
          <button type="button" onClick={() => setFeedback(null)} className="opacity-70 hover:opacity-100 cursor-pointer">
            关闭
          </button>
        </div>
      )}

      {/* Puck 核心画布（原生管理选区、图层、拖拽、复制删除、撤销重做与三端视口切换） */}
      <div className="rounded-xl border border-slate-200 overflow-hidden bg-white shadow-xs" style={{ height: '78vh', minHeight: '620px' }}>
        <Puck
          key={`${siteId}-${pageId}-${puckInstanceKey}`}
          config={puckConfig}
          data={initialPuckData as unknown as Data}
          metadata={puckMetadata}
          viewports={CJ_PUCK_VIEWPORTS}
          dictionary={CJ_PUCK_ZH_DICTIONARY}
          headerTitle={draft.siteName}
          headerPath={draft.path}
          iframe={CJ_PUCK_IFRAME}
          height="100%"
          overrides={puckOverrides}
          onChange={handlePuckChange}
          onPublish={() => void handlePublish()}
        />
      </div>
    </div>
  );
}
