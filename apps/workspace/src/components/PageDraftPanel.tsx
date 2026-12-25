import { DragEvent, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  ApiError,
  apiRequest,
  BLOCK_CATALOG,
  BLOCK_CATALOG_MAP,
  BLOCK_CATEGORY_LABELS,
  BlockAspectRatio,
  BlockCategoryKey,
  buildSitePublicUrl,
  createBlockFromCatalog,
  DeviceBlockStyle,
  EditorDevice,
  formatUtcTime,
  PageBlock,
  PageSharedOverrideResponse,
  parseBlocksJson,
  parseThemeConfig,
  PublishPageResponse,
  resolveBlockDeviceStyle,
  sanitizeBlockText,
  sanitizeHref,
  SitePageDraftResponse,
  UpdateSitePageDraftRequest,
  WorkspaceSavedBlockResponse,
} from '@cj/shared';

interface PageDraftPanelProps {
  token: string;
  siteId: string;
  pageId: string;
  onClose: () => void;
  onAuthExpired: () => void;
  onChanged: () => Promise<boolean>;
}

interface EditorSnapshot {
  title: string;
  blocks: PageBlock[];
}

interface LocalRecoveryPayload {
  title: string;
  blocks: PageBlock[];
  baseDraftVersion: number;
  savedAt: string;
}

const BLOCK_TYPE_LABELS: Record<string, string> = Object.fromEntries(
  BLOCK_CATALOG.map((item) => [item.type, item.label])
);

const CATEGORY_KEYS = Object.keys(BLOCK_CATEGORY_LABELS) as BlockCategoryKey[];

const DEVICE_META: Array<{ id: EditorDevice; label: string; widthClass: string }> = [
  { id: 'desktop', label: '桌面', widthClass: 'w-full' },
  { id: 'tablet', label: '平板', widthClass: 'w-full max-w-[768px] mx-auto' },
  { id: 'mobile', label: '手机', widthClass: 'w-full max-w-[390px] mx-auto' },
];

const ASPECT_RATIO_OPTIONS: BlockAspectRatio[] = ['auto', '16/9', '4/3', '1/1', '3/4'];

function getEditableFields(blockType: string) {
  const catalog = BLOCK_CATALOG_MAP[blockType];
  if (catalog) return catalog.fields;
  return [
    { key: 'title', label: '标题' },
    { key: 'summary', label: '内容', multiline: true },
  ];
}

function asString(value: unknown, fallback = ''): string {
  return typeof value === 'string' ? value : fallback;
}

function recoveryKey(siteId: string, pageId: string): string {
  return `cj_draft_recovery_${siteId}_${pageId}`;
}

function cloneSnapshot(snap: EditorSnapshot): EditorSnapshot {
  return {
    title: snap.title,
    blocks: JSON.parse(JSON.stringify(snap.blocks)) as PageBlock[],
  };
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
  const [selectedBlockId, setSelectedBlockId] = useState<string | null>(null);
  const [device, setDevice] = useState<EditorDevice>('desktop');
  const [catalogCategory, setCatalogCategory] = useState<BlockCategoryKey>('hero');
  const [dragIndex, setDragIndex] = useState<number | null>(null);

  // 撤销 / 重做历史栈（#24）
  const [past, setPast] = useState<EditorSnapshot[]>([]);
  const [future, setFuture] = useState<EditorSnapshot[]>([]);

  // 自动保存与冲突恢复状态（#24）
  const [dirty, setDirty] = useState(false);
  const [autoSaveState, setAutoSaveState] = useState<'idle' | 'saving' | 'saved' | 'error' | 'conflict'>('idle');
  const [autoSaveError, setAutoSaveError] = useState<string | null>(null);
  const [recoveredLocal, setRecoveredLocal] = useState(false);

  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [publishing, setPublishing] = useState(false);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  // 我的区块共享设计库（#32）与单页公共区块策略（#31）
  const [savedBlocks, setSavedBlocks] = useState<WorkspaceSavedBlockResponse[]>([]);
  const [saveLibName, setSaveLibName] = useState('');
  const [sharedOverrides, setSharedOverrides] = useState<PageSharedOverrideResponse[]>([]);

  const draftVersionRef = useRef<number>(0);
  const saveSeqRef = useRef<number>(0);
  const titleRef = useRef(title);
  const blocksRef = useRef(blocks);
  titleRef.current = title;
  blocksRef.current = blocks;

  const loadServerDraft = useCallback(
    async (ignoreLocalRecovery = false) => {
      setLoading(true);
      setLoadError(null);
      setFeedback(null);
      setAutoSaveError(null);
      try {
        const res = await apiRequest<SitePageDraftResponse>(
          `/api/workspace/sites/${siteId}/pages/${pageId}/draft`,
          { token }
        );
        const serverData = res.data;
        const serverBlocks = parseBlocksJson(serverData.draftBlocksJson);
        draftVersionRef.current = serverData.draftVersion ?? 0;
        setDraft(serverData);
        setPast([]);
        setFuture([]);

        if (!ignoreLocalRecovery && typeof window !== 'undefined') {
          const rawLocal = localStorage.getItem(recoveryKey(siteId, pageId));
          if (rawLocal) {
            try {
              const parsed = JSON.parse(rawLocal) as LocalRecoveryPayload;
              const serverJson = JSON.stringify(serverBlocks);
              const localJson = JSON.stringify(parsed.blocks || []);
              if (
                typeof parsed.title === 'string' &&
                Array.isArray(parsed.blocks) &&
                (parsed.title !== serverData.title || localJson !== serverJson)
              ) {
                setTitle(parsed.title);
                setBlocks(parsed.blocks);
                setSelectedBlockId(parsed.blocks[0]?.id || null);
                setDirty(true);
                setRecoveredLocal(true);
                setAutoSaveState('idle');
                return;
              }
            } catch {
              localStorage.removeItem(recoveryKey(siteId, pageId));
            }
          }
        }

        if (ignoreLocalRecovery && typeof window !== 'undefined') {
          localStorage.removeItem(recoveryKey(siteId, pageId));
        }
        setTitle(serverData.title);
        setBlocks(serverBlocks);
        setSelectedBlockId(serverBlocks[0]?.id || null);
        setDirty(false);
        setRecoveredLocal(false);
        setAutoSaveState('saved');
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
  }, [loadServerDraft]);

  const loadAuxData = useCallback(async () => {
    try {
      const [libRes, ovRes] = await Promise.all([
        apiRequest<WorkspaceSavedBlockResponse[]>('/api/workspace/block-library', { token }),
        apiRequest<PageSharedOverrideResponse[]>(
          `/api/workspace/sites/${siteId}/pages/${pageId}/shared-overrides`,
          { token }
        ),
      ]);
      setSavedBlocks(libRes.data);
      setSharedOverrides(ovRes.data);
    } catch {
      // 辅助数据加载失败不阻断画布编辑
    }
  }, [token, siteId, pageId]);

  useEffect(() => {
    void loadAuxData();
  }, [loadAuxData]);

  // 每次内容变化写入本地恢复缓存（刷新不丢未提交草稿，#24）
  useEffect(() => {
    if (!draft || !dirty || typeof window === 'undefined') return;
    const payload: LocalRecoveryPayload = {
      title,
      blocks,
      baseDraftVersion: draftVersionRef.current,
      savedAt: new Date().toISOString(),
    };
    localStorage.setItem(recoveryKey(siteId, pageId), JSON.stringify(payload));
  }, [draft, dirty, title, blocks, siteId, pageId]);

  const commitChange = useCallback((nextTitle: string, nextBlocks: PageBlock[]) => {
    setPast((prev) => {
      const next = [...prev, cloneSnapshot({ title: titleRef.current, blocks: blocksRef.current })];
      return next.length > 50 ? next.slice(next.length - 50) : next;
    });
    setFuture([]);
    setTitle(nextTitle);
    setBlocks(nextBlocks);
    setDirty(true);
    setAutoSaveState((curr) => (curr === 'conflict' ? 'conflict' : 'idle'));
  }, []);

  const handleUndo = useCallback(() => {
    setPast((prev) => {
      if (prev.length === 0) return prev;
      const target = prev[prev.length - 1];
      setFuture((f) => [cloneSnapshot({ title: titleRef.current, blocks: blocksRef.current }), ...f].slice(0, 50));
      setTitle(target.title);
      setBlocks(target.blocks);
      setDirty(true);
      return prev.slice(0, -1);
    });
  }, []);

  const handleRedo = useCallback(() => {
    setFuture((prev) => {
      if (prev.length === 0) return prev;
      const target = prev[0];
      setPast((p) => [...p, cloneSnapshot({ title: titleRef.current, blocks: blocksRef.current })].slice(-50));
      setTitle(target.title);
      setBlocks(target.blocks);
      setDirty(true);
      return prev.slice(1);
    });
  }, []);

  // 键盘快捷键 Cmd/Ctrl+Z 与 Cmd/Ctrl+Shift+Z
  useEffect(() => {
    function onKeyDown(e: KeyboardEvent) {
      if (!(e.metaKey || e.ctrlKey)) return;
      const tag = (e.target as HTMLElement | null)?.tagName;
      if (tag === 'INPUT' || tag === 'TEXTAREA') return;
      if (e.key.toLowerCase() === 'z' && !e.shiftKey) {
        e.preventDefault();
        handleUndo();
      } else if ((e.key.toLowerCase() === 'z' && e.shiftKey) || e.key.toLowerCase() === 'y') {
        e.preventDefault();
        handleRedo();
      }
    }
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [handleUndo, handleRedo]);

  const performSave = useCallback(
    async (isAuto: boolean): Promise<SitePageDraftResponse | null> => {
      const trimmedTitle = titleRef.current.trim();
      if (!trimmedTitle) {
        if (!isAuto) setFeedback({ type: 'error', text: '请输入页面标题' });
        return null;
      }
      const seq = ++saveSeqRef.current;
      if (isAuto) {
        setAutoSaveState('saving');
      } else {
        setSaving(true);
        setFeedback(null);
      }
      setAutoSaveError(null);

      try {
        const payload: UpdateSitePageDraftRequest = {
          title: trimmedTitle,
          draftBlocksJson: JSON.stringify(blocksRef.current),
          expectedDraftVersion: draftVersionRef.current,
        };
        const res = await apiRequest<SitePageDraftResponse>(
          `/api/workspace/sites/${siteId}/pages/${pageId}/draft`,
          { method: 'PUT', token, body: payload }
        );
        // 丢弃乱序返回的旧请求响应（#24）
        if (seq !== saveSeqRef.current) {
          return res.data;
        }
        draftVersionRef.current = res.data.draftVersion ?? draftVersionRef.current + 1;
        setDraft(res.data);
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
        if (seq !== saveSeqRef.current) return null;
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
        const msg = err instanceof Error ? err.message : '保存草稿失败';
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
  }, [draft, dirty, title, blocks, saving, publishing, autoSaveState, performSave]);

  const theme = useMemo(() => parseThemeConfig(draft?.themeConfigJson), [draft?.themeConfigJson]);
  const selectedBlock = useMemo(
    () => blocks.find((b) => b.id === selectedBlockId) || blocks[0] || null,
    [blocks, selectedBlockId]
  );

  function handleInsertBlock(type: string) {
    const created = createBlockFromCatalog(type);
    const nextBlocks = [...blocks, created];
    commitChange(title, nextBlocks);
    setSelectedBlockId(created.id);
  }

  async function handleSaveBlockToLibrary(block: PageBlock) {
    const name = saveLibName.trim() || `${BLOCK_TYPE_LABELS[block.type] || block.type} 设计`;
    try {
      await apiRequest<WorkspaceSavedBlockResponse>('/api/workspace/block-library', {
        method: 'POST',
        token,
        body: {
          sourceSiteId: Number(siteId),
          name,
          category: block.type,
          blockJson: JSON.stringify(block),
        },
      });
      setSaveLibName('');
      await loadAuxData();
      setFeedback({ type: 'success', text: `已保存「${name}」到我的区块` });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '保存到我的区块失败' });
    }
  }

  async function handleInsertFromLibrary(savedId: string) {
    try {
      const res = await apiRequest<WorkspaceSavedBlockResponse>(
        `/api/workspace/block-library/${savedId}/instantiate?targetSiteId=${siteId}`,
        { method: 'POST', token }
      );
      const parsed = JSON.parse(res.data.blockJson) as PageBlock;
      const next = [...blocks, parsed];
      commitChange(title, next);
      setSelectedBlockId(parsed.id);
      if (res.data.requiresRebind && res.data.rebindHints.length > 0) {
        setFeedback({ type: 'success', text: `已插入独立副本；${res.data.rebindHints[0]}` });
      }
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '插入我的区块失败' });
    }
  }

  async function handleDeleteFromLibrary(savedId: string) {
    try {
      await apiRequest(`/api/workspace/block-library/${savedId}`, { method: 'DELETE', token });
      await loadAuxData();
    } catch {
      // ignore
    }
  }

  async function handleChangeSharedOverride(slotKey: 'header' | 'footer', mode: 'FOLLOW' | 'HIDDEN' | 'DETACHED') {
    try {
      await apiRequest(
        `/api/workspace/sites/${siteId}/pages/${pageId}/shared-overrides/${slotKey}`,
        { method: 'PUT', token, body: { overrideMode: mode } }
      );
      await loadAuxData();
      setFeedback({ type: 'success', text: `本页${slotKey === 'header' ? '页眉' : '页脚'}策略已切换为 ${mode}` });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '更新公共区块策略失败' });
    }
  }

  function handleDuplicateBlock(block: PageBlock) {
    const copy: PageBlock = {
      ...JSON.parse(JSON.stringify(block)),
      id: `${block.type.split('-')[0]}-${Math.random().toString(36).slice(2, 8)}`,
    };
    const idx = blocks.findIndex((b) => b.id === block.id);
    const next = [...blocks];
    next.splice(idx + 1, 0, copy);
    commitChange(title, next);
    setSelectedBlockId(copy.id);
  }

  function handleDeleteBlock(blockId: string) {
    const next = blocks.filter((b) => b.id !== blockId);
    commitChange(title, next);
    if (selectedBlockId === blockId) {
      setSelectedBlockId(next[0]?.id || null);
    }
  }

  function handleMoveBlock(fromIndex: number, toIndex: number) {
    if (fromIndex === toIndex || toIndex < 0 || toIndex >= blocks.length) return;
    const next = [...blocks];
    const [moved] = next.splice(fromIndex, 1);
    next.splice(toIndex, 0, moved);
    commitChange(title, next);
  }

  function handleDragStart(e: DragEvent<HTMLDivElement>, index: number) {
    setDragIndex(index);
    e.dataTransfer.effectAllowed = 'move';
  }

  function handleDrop(e: DragEvent<HTMLDivElement>, targetIndex: number) {
    e.preventDefault();
    if (dragIndex !== null && dragIndex !== targetIndex) {
      handleMoveBlock(dragIndex, targetIndex);
    }
    setDragIndex(null);
  }

  function updateBlockProp(blockId: string, key: string, value: string) {
    const next = blocks.map((block) =>
      block.id === blockId ? { ...block, props: { ...(block.props || {}), [key]: value } } : block
    );
    commitChange(title, next);
  }

  function updateBlockDeviceStyle(blockId: string, patch: Partial<DeviceBlockStyle>) {
    const next = blocks.map((block) => {
      if (block.id !== blockId) return block;
      const existingStyles = block.styles || {};
      const currentDev = existingStyles[device] || {};
      return {
        ...block,
        styles: {
          ...existingStyles,
          [device]: {
            ...currentDev,
            ...patch,
          },
        },
      };
    });
    commitChange(title, next);
  }

  function resetBlockDeviceStyle(blockId: string) {
    const next = blocks.map((block) => {
      if (block.id !== blockId || !block.styles) return block;
      const updated = { ...block.styles };
      delete updated[device];
      return {
        ...block,
        styles: Object.keys(updated).length > 0 ? updated : undefined,
      };
    });
    commitChange(title, next);
  }

  async function handlePublish() {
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
  }

  if (loading) {
    return (
      <div className="rounded-xl bg-white border border-slate-200 p-10 text-center text-sm text-slate-500">
        加载可视化页面编辑器...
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
  const activeDeviceMeta = DEVICE_META.find((d) => d.id === device) || DEVICE_META[0];
  const hiddenCountOnDevice = blocks.filter((b) => resolveBlockDeviceStyle(b, device).hidden).length;

  return (
    <div className="space-y-4">
      {/* 顶部工具栏：设备切换、撤销重做、自动保存状态、保存与发布 */}
      <div className="rounded-xl bg-white border border-slate-200 px-5 py-3.5 flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-2.5 min-w-0">
          <button
            type="button"
            onClick={onClose}
            className="text-sm text-blue-600 hover:text-blue-700 cursor-pointer shrink-0"
          >
            ← 返回页面
          </button>
          <span className="text-slate-300">|</span>
          <span className="font-semibold text-slate-900 truncate max-w-[180px]">{title || draft.title}</span>
          <code className="rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-700">{draft.path}</code>
          <span
            className={`rounded-full px-2 py-0.5 text-xs font-medium ${
              draft.publishStatus === 'PUBLISHED'
                ? 'bg-emerald-50 text-emerald-700'
                : 'bg-amber-50 text-amber-700'
            }`}
          >
            {draft.publishStatus === 'PUBLISHED' ? `线上 v${draft.publishedVersionNo}` : '未发布'}
          </span>
          <span className="text-xs text-slate-400">草稿 v{draft.draftVersion}</span>
        </div>

        {/* 三端切换 + 撤销/重做 */}
        <div className="flex flex-wrap items-center gap-2">
          <div className="inline-flex rounded-lg border border-slate-200 bg-slate-50 p-0.5">
            {DEVICE_META.map((item) => (
              <button
                key={item.id}
                type="button"
                onClick={() => setDevice(item.id)}
                className={`rounded-md px-2.5 py-1 text-xs font-medium transition-colors cursor-pointer ${
                  device === item.id
                    ? 'bg-white text-slate-900 shadow-xs'
                    : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                {item.label}
              </button>
            ))}
          </div>

          <div className="inline-flex items-center gap-1">
            <button
              type="button"
              disabled={past.length === 0}
              onClick={handleUndo}
              title="撤销 (Ctrl/Cmd+Z)"
              className="rounded border border-slate-300 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-40 cursor-pointer"
            >
              撤销
            </button>
            <button
              type="button"
              disabled={future.length === 0}
              onClick={handleRedo}
              title="重做 (Ctrl/Cmd+Shift+Z)"
              className="rounded border border-slate-300 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-40 cursor-pointer"
            >
              重做
            </button>
          </div>
        </div>

        {/* 自动保存状态与提交按钮 */}
        <div className="flex flex-wrap items-center gap-2">
          {autoSaveState === 'saving' && <span className="text-xs text-slate-500">自动保存中...</span>}
          {autoSaveState === 'saved' && !dirty && (
            <span className="text-xs text-emerald-700">已自动保存</span>
          )}
          {autoSaveState === 'error' && (
            <button
              type="button"
              onClick={() => void performSave(false)}
              className="rounded bg-rose-50 border border-rose-200 px-2.5 py-1 text-xs font-medium text-rose-700 hover:bg-rose-100 cursor-pointer"
            >
              保存失败，点击重试
            </button>
          )}
          {autoSaveState === 'conflict' && (
            <button
              type="button"
              onClick={() => void loadServerDraft(true)}
              className="rounded bg-rose-600 px-2.5 py-1 text-xs font-medium text-white hover:bg-rose-700 cursor-pointer"
            >
              发现新版本，加载最新
            </button>
          )}

          {draft.publishStatus === 'PUBLISHED' && (
            <a
              href={publicUrl}
              target="_blank"
              rel="noreferrer"
              className="rounded-md border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
            >
              线上页 ↗
            </a>
          )}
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
      </div>

      {recoveredLocal && (
        <div className="rounded-lg bg-amber-50 border border-amber-200 px-4 py-2.5 text-xs text-amber-900 flex items-center justify-between">
          <span>已自动恢复上次未同步的本地草稿。</span>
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
        <div className="rounded-lg bg-rose-50 border border-rose-200 px-4 py-2.5 text-xs text-rose-800 flex items-center justify-between gap-2">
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

      {/* 三栏可视化编辑区：左图层 / 中画布 / 右属性与三端样式 */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-4 items-start">
        {/* 左栏：页面标题 + 插入区块 + 拖拽图层列表 */}
        <div className="xl:col-span-3 rounded-xl bg-white border border-slate-200 p-4 space-y-4">
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">页面标题</label>
            <input
              type="text"
              value={title}
              maxLength={128}
              onChange={(e) => commitChange(e.target.value, blocks)}
              className="w-full rounded-lg border border-slate-300 px-2.5 py-1.5 text-sm focus:border-blue-500 focus:outline-none"
            />
          </div>

          <div className="space-y-2">
            <div className="flex items-center justify-between text-xs">
              <span className="font-semibold text-slate-700">区块库（50 款）</span>
              <select
                value={catalogCategory}
                onChange={(e) => setCatalogCategory(e.target.value as BlockCategoryKey)}
                className="rounded border border-slate-300 bg-white px-1.5 py-0.5 text-[11px]"
              >
                {CATEGORY_KEYS.map((cat) => (
                  <option key={cat} value={cat}>
                    {BLOCK_CATEGORY_LABELS[cat]}
                  </option>
                ))}
              </select>
            </div>
            <div className="flex flex-wrap gap-1.5">
              {BLOCK_CATALOG.filter((item) => item.category === catalogCategory).map((item) => (
                <button
                  key={item.type}
                  type="button"
                  onClick={() => handleInsertBlock(item.type)}
                  className="rounded-md border border-slate-200 bg-slate-50 px-2 py-1 text-xs font-medium text-slate-700 hover:border-blue-400 hover:text-blue-700 cursor-pointer"
                >
                  + {item.label}
                </button>
              ))}
            </div>
          </div>

          <div className="space-y-2">
            <div className="flex items-center justify-between text-xs">
              <span className="font-semibold text-slate-700">图层（{blocks.length}）</span>
              <span className="text-slate-400">可拖拽排序</span>
            </div>
            {blocks.length === 0 ? (
              <div className="rounded-lg border border-dashed border-slate-300 p-4 text-center text-xs text-slate-400">
                暂无区块，点击上方按钮插入
              </div>
            ) : (
              <div className="space-y-1.5">
                {blocks.map((block, index) => {
                  const isSelected = selectedBlock?.id === block.id;
                  const resolved = resolveBlockDeviceStyle(block, device);
                  return (
                    <div
                      key={block.id}
                      draggable
                      onDragStart={(e) => handleDragStart(e, index)}
                      onDragOver={(e) => e.preventDefault()}
                      onDrop={(e) => handleDrop(e, index)}
                      onClick={() => setSelectedBlockId(block.id)}
                      className={`rounded-lg border px-2.5 py-2 text-xs transition-colors cursor-pointer ${
                        isSelected
                          ? 'border-blue-500 bg-blue-50/70'
                          : 'border-slate-200 bg-white hover:bg-slate-50'
                      }`}
                    >
                      <div className="flex items-center justify-between gap-1">
                        <span className="font-medium text-slate-800 truncate">
                          ⋮⋮ {index + 1}. {BLOCK_TYPE_LABELS[block.type] || block.type}
                        </span>
                        {resolved.hidden && (
                          <span className="rounded bg-slate-200 px-1.5 py-0.5 text-[10px] text-slate-600 shrink-0">
                            {activeDeviceMeta.label}隐藏
                          </span>
                        )}
                      </div>
                      <div className="mt-1.5 flex items-center justify-end gap-1">
                        <button
                          type="button"
                          disabled={index === 0}
                          onClick={(e) => {
                            e.stopPropagation();
                            handleMoveBlock(index, index - 1);
                          }}
                          className="rounded border border-slate-200 px-1.5 py-0.5 text-[11px] text-slate-600 hover:bg-white disabled:opacity-30 cursor-pointer"
                        >
                          ↑
                        </button>
                        <button
                          type="button"
                          disabled={index === blocks.length - 1}
                          onClick={(e) => {
                            e.stopPropagation();
                            handleMoveBlock(index, index + 1);
                          }}
                          className="rounded border border-slate-200 px-1.5 py-0.5 text-[11px] text-slate-600 hover:bg-white disabled:opacity-30 cursor-pointer"
                        >
                          ↓
                        </button>
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            handleDuplicateBlock(block);
                          }}
                          className="rounded border border-slate-200 px-1.5 py-0.5 text-[11px] text-slate-600 hover:bg-white cursor-pointer"
                        >
                          复制
                        </button>
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            handleDeleteBlock(block.id);
                          }}
                          className="rounded border border-rose-200 px-1.5 py-0.5 text-[11px] text-rose-600 hover:bg-rose-50 cursor-pointer"
                        >
                          删
                        </button>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
          <div className="text-[11px] text-slate-400">
            服务端更新：{formatUtcTime(draft.updateTime)}
          </div>

          {/* 我的区块设计库（#32） */}
          <div className="border-t border-slate-200 pt-3 space-y-2">
            <div className="text-xs font-semibold text-slate-700">我的区块（{savedBlocks.length}）</div>
            {savedBlocks.length === 0 ? (
              <div className="text-[11px] text-slate-400">可在右侧属性区将选中区块存为我的区块</div>
            ) : (
              <div className="space-y-1.5 max-h-40 overflow-y-auto">
                {savedBlocks.map((sb) => (
                  <div key={sb.id} className="rounded border border-slate-200 p-2 text-xs flex items-center justify-between gap-1">
                    <div className="min-w-0">
                      <div className="font-medium text-slate-800 truncate">{sb.name}</div>
                      <div className="text-[10px] text-slate-400 truncate">{sb.previewSummary}</div>
                    </div>
                    <div className="flex items-center gap-1 shrink-0">
                      <button
                        type="button"
                        onClick={() => void handleInsertFromLibrary(sb.id)}
                        className="rounded bg-blue-50 px-1.5 py-0.5 text-[11px] text-blue-700 hover:bg-blue-100 cursor-pointer"
                      >
                        插入
                      </button>
                      <button
                        type="button"
                        onClick={() => void handleDeleteFromLibrary(sb.id)}
                        className="rounded px-1 py-0.5 text-[11px] text-rose-600 hover:bg-rose-50 cursor-pointer"
                      >
                        删
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* 单页公共页眉/页脚覆盖策略（#31） */}
          <div className="border-t border-slate-200 pt-3 space-y-2">
            <div className="text-xs font-semibold text-slate-700">本页公共页眉/页脚</div>
            {(['header', 'footer'] as const).map((slot) => {
              const cur = sharedOverrides.find((o) => o.slotKey === slot)?.overrideMode || 'FOLLOW';
              return (
                <div key={slot} className="flex items-center justify-between text-xs gap-2">
                  <span className="text-slate-600">{slot === 'header' ? '页眉' : '页脚'}</span>
                  <select
                    value={cur}
                    onChange={(e) =>
                      void handleChangeSharedOverride(slot, e.target.value as 'FOLLOW' | 'HIDDEN' | 'DETACHED')
                    }
                    className="rounded border border-slate-300 bg-white px-2 py-0.5 text-xs"
                  >
                    <option value="FOLLOW">跟随全站</option>
                    <option value="HIDDEN">单页隐藏</option>
                    <option value="DETACHED">解除关联</option>
                  </select>
                </div>
              );
            })}
          </div>
        </div>

        {/* 中栏：三端响应式实时画布（复用 @cj/shared 渲染规则，#23、#25） */}
        <div className="xl:col-span-6 rounded-xl bg-slate-100 border border-slate-200 p-4 overflow-x-auto">
          <div className={`${activeDeviceMeta.widthClass} rounded-xl bg-white border border-slate-200 overflow-hidden shadow-xs transition-all`}>
            <div className="px-4 py-2 bg-slate-900 text-slate-200 flex items-center justify-between text-xs">
              <span className="font-medium">
                {activeDeviceMeta.label}预览 · {draft.siteName}
              </span>
              <code className="text-slate-400">
                {draft.testDomain}
                {draft.path === '/' ? '' : draft.path}
              </code>
            </div>

            {hiddenCountOnDevice > 0 && (
              <div className="px-4 py-1.5 bg-slate-50 border-b border-slate-200 text-[11px] text-slate-500">
                {hiddenCountOnDevice} 个区块在{activeDeviceMeta.label}端隐藏（可在左侧图层重新选中恢复显示）
              </div>
            )}

            <div style={{ fontFamily: theme.fontFamily, backgroundColor: theme.surfaceColor, color: theme.accentColor }}>
              <div className="px-5 h-12 border-b border-slate-200 flex items-center justify-between text-sm">
                <span className="font-bold truncate">{draft.siteName}</span>
                <span className="text-xs font-medium truncate" style={{ color: theme.primaryColor }}>
                  {sanitizeBlockText(title || draft.title)}
                </span>
              </div>

              {blocks.map((block) => {
                const resolved = resolveBlockDeviceStyle(block, device);
                if (resolved.hidden) {
                  return null;
                }
                const props = block.props || {};
                const isSelected = selectedBlock?.id === block.id;
                const outlineCls = isSelected
                  ? 'ring-2 ring-inset ring-blue-500 cursor-pointer'
                  : 'hover:ring-1 hover:ring-inset hover:ring-blue-300 cursor-pointer';

                if (block.type === 'hero-banner') {
                  return (
                    <section
                      key={block.id}
                      onClick={() => setSelectedBlockId(block.id)}
                      className={outlineCls}
                      style={{
                        background: `linear-gradient(135deg, ${theme.accentColor} 0%, ${theme.primaryColor} 100%)`,
                        color: '#ffffff',
                        padding: `${resolved.paddingY}px 24px`,
                      }}
                    >
                      <h1
                        style={{
                          margin: 0,
                          fontSize: `${resolved.fontSize}px`,
                          lineHeight: 1.15,
                          fontWeight: 700,
                        }}
                      >
                        {sanitizeBlockText(asString(props.headline, draft.siteName))}
                      </h1>
                      {asString(props.subheadline) && (
                        <p className="mt-4 text-base text-white/85 max-w-xl leading-relaxed">
                          {sanitizeBlockText(asString(props.subheadline))}
                        </p>
                      )}
                      {asString(props.ctaText) && (
                        <span
                          className="mt-6 inline-block rounded-lg bg-white px-5 py-2.5 text-sm font-semibold"
                          style={{ color: theme.accentColor }}
                          data-href={sanitizeHref(props.ctaHref, '#contact')}
                        >
                          {sanitizeBlockText(asString(props.ctaText))}
                        </span>
                      )}
                    </section>
                  );
                }

                if (block.type === 'product-grid' || block.type === 'product-catalog') {
                  const previewItems = Array.from({ length: Math.max(resolved.columns, 3) }, (_, i) => i + 1);
                  return (
                    <section
                      key={block.id}
                      onClick={() => setSelectedBlockId(block.id)}
                      className={`${outlineCls} border-b border-slate-200`}
                      style={{ padding: `${resolved.paddingY}px 24px`, backgroundColor: theme.surfaceColor }}
                    >
                      <h2 style={{ margin: 0, fontSize: `${resolved.fontSize}px`, fontWeight: 700, color: theme.accentColor }}>
                        {sanitizeBlockText(asString(props.title, 'Products'))}
                      </h2>
                      <div
                        className="mt-5 grid gap-4"
                        style={{ gridTemplateColumns: `repeat(${resolved.columns}, minmax(0, 1fr))` }}
                      >
                        {previewItems.map((idx) => (
                          <div key={idx} className="rounded-lg border border-slate-200 overflow-hidden bg-white">
                            <div
                              className="bg-slate-100 grid place-items-center text-xs text-slate-400"
                              style={{ aspectRatio: resolved.aspectRatio === 'auto' ? '4/3' : resolved.aspectRatio }}
                            >
                              Product {idx}
                            </div>
                            <div className="p-3 text-xs font-medium text-slate-700">Sample Item {idx}</div>
                          </div>
                        ))}
                      </div>
                    </section>
                  );
                }

                if (block.type === 'brand-story') {
                  return (
                    <section
                      key={block.id}
                      onClick={() => setSelectedBlockId(block.id)}
                      className={`${outlineCls} bg-slate-50 border-b border-slate-200`}
                      style={{ padding: `${resolved.paddingY}px 24px` }}
                    >
                      <h2 style={{ margin: 0, fontSize: `${resolved.fontSize}px`, fontWeight: 700, color: theme.accentColor }}>
                        {sanitizeBlockText(asString(props.title, `About ${draft.siteName}`))}
                      </h2>
                      {asString(props.summary) && (
                        <p className="mt-3 text-sm text-slate-600 leading-relaxed max-w-2xl">
                          {sanitizeBlockText(asString(props.summary))}
                        </p>
                      )}
                    </section>
                  );
                }

                if (block.type === 'contact-cta') {
                  return (
                    <section
                      key={block.id}
                      onClick={() => setSelectedBlockId(block.id)}
                      className={outlineCls}
                      style={{ padding: `${resolved.paddingY}px 24px`, backgroundColor: theme.surfaceColor }}
                    >
                      <div
                        className="rounded-xl px-6 py-7 text-white flex flex-wrap items-center justify-between gap-4"
                        style={{ backgroundColor: theme.accentColor }}
                      >
                        <h2 style={{ margin: 0, fontSize: `${resolved.fontSize}px`, fontWeight: 700 }}>
                          {sanitizeBlockText(asString(props.title, 'Ready to get started?'))}
                        </h2>
                        <span
                          className="rounded-lg px-5 py-2.5 text-sm font-semibold text-white"
                          style={{ backgroundColor: theme.primaryColor }}
                        >
                          {sanitizeBlockText(asString(props.buttonText, 'Contact Us'))}
                        </span>
                      </div>
                    </section>
                  );
                }

                return (
                  <section
                    key={block.id}
                    onClick={() => setSelectedBlockId(block.id)}
                    className={`${outlineCls} border-b border-slate-200`}
                    style={{ padding: `${resolved.paddingY}px 24px` }}
                  >
                    <h2 style={{ margin: 0, fontSize: `${resolved.fontSize}px`, fontWeight: 600, color: theme.accentColor }}>
                      {sanitizeBlockText(asString(props.title, BLOCK_TYPE_LABELS[block.type] || block.type))}
                    </h2>
                    {asString(props.submitText) && (
                      <div className="mt-3 inline-block rounded-md px-4 py-1.5 text-xs font-semibold text-white" style={{ backgroundColor: theme.primaryColor }}>
                        {sanitizeBlockText(asString(props.submitText))}
                      </div>
                    )}
                  </section>
                );
              })}
            </div>
          </div>
        </div>

        {/* 右栏：选中区块内容属性（三端同步） + 当前端独立样式（互不覆盖） */}
        <div className="xl:col-span-3 rounded-xl bg-white border border-slate-200 p-4 space-y-5">
          {!selectedBlock ? (
            <div className="text-xs text-slate-400 text-center py-8">选中一个区块以编辑属性与样式</div>
          ) : (
            <>
              <div className="space-y-3">
                <div className="flex items-center justify-between">
                  <h3 className="text-xs font-semibold text-slate-900">
                    内容属性 · {BLOCK_TYPE_LABELS[selectedBlock.type] || selectedBlock.type}
                  </h3>
                  <span className="text-[11px] text-slate-400">三端同步</span>
                </div>
                <div className="flex gap-1.5">
                  <input
                    type="text"
                    value={saveLibName}
                    onChange={(e) => setSaveLibName(e.target.value)}
                    placeholder="命名存为我的区块"
                    className="flex-1 rounded border border-slate-300 px-2 py-1 text-xs"
                  />
                  <button
                    type="button"
                    onClick={() => void handleSaveBlockToLibrary(selectedBlock)}
                    className="rounded border border-blue-300 bg-blue-50 px-2 py-1 text-xs font-medium text-blue-700 hover:bg-blue-100 shrink-0 cursor-pointer"
                  >
                    存为我的区块
                  </button>
                </div>
                {getEditableFields(selectedBlock.type).map((field) => {
                  const value = asString(selectedBlock.props?.[field.key]);
                  return (
                    <div key={field.key}>
                      <label className="block text-xs font-medium text-slate-600 mb-1">
                        {field.label}
                      </label>
                      {field.multiline ? (
                        <textarea
                          rows={3}
                          value={value}
                          onChange={(e) => updateBlockProp(selectedBlock.id, field.key, e.target.value)}
                          className="w-full rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-xs focus:border-blue-500 focus:outline-none"
                        />
                      ) : (
                        <input
                          type="text"
                          value={value}
                          onChange={(e) => updateBlockProp(selectedBlock.id, field.key, e.target.value)}
                          className="w-full rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-xs focus:border-blue-500 focus:outline-none"
                        />
                      )}
                    </div>
                  );
                })}
              </div>

              <div className="border-t border-slate-200 pt-4 space-y-3">
                <div className="flex items-center justify-between">
                  <h3 className="text-xs font-semibold text-slate-900">
                    {activeDeviceMeta.label}端样式
                  </h3>
                  <button
                    type="button"
                    onClick={() => resetBlockDeviceStyle(selectedBlock.id)}
                    className="text-[11px] text-blue-600 hover:underline cursor-pointer"
                  >
                    恢复本端默认
                  </button>
                </div>

                {(() => {
                  const resolved = resolveBlockDeviceStyle(selectedBlock, device);
                  const isGrid =
                    selectedBlock.type === 'product-grid' || selectedBlock.type === 'product-catalog';
                  return (
                    <div className="space-y-3 text-xs">
                      <label className="flex items-center justify-between rounded-lg border border-slate-200 px-3 py-2 cursor-pointer">
                        <span className="text-slate-700">在{activeDeviceMeta.label}端隐藏此区块</span>
                        <input
                          type="checkbox"
                          checked={resolved.hidden}
                          onChange={(e) =>
                            updateBlockDeviceStyle(selectedBlock.id, { hidden: e.target.checked })
                          }
                          className="h-4 w-4 rounded border-slate-300 text-blue-600"
                        />
                      </label>

                      <div>
                        <div className="flex justify-between text-slate-600 mb-1">
                          <span>标题字号</span>
                          <span className="font-mono">{resolved.fontSize}px</span>
                        </div>
                        <input
                          type="range"
                          min={16}
                          max={72}
                          value={resolved.fontSize}
                          onChange={(e) =>
                            updateBlockDeviceStyle(selectedBlock.id, { fontSize: Number(e.target.value) })
                          }
                          className="w-full"
                        />
                      </div>

                      <div>
                        <div className="flex justify-between text-slate-600 mb-1">
                          <span>上下间距</span>
                          <span className="font-mono">{resolved.paddingY}px</span>
                        </div>
                        <input
                          type="range"
                          min={0}
                          max={160}
                          step={4}
                          value={resolved.paddingY}
                          onChange={(e) =>
                            updateBlockDeviceStyle(selectedBlock.id, { paddingY: Number(e.target.value) })
                          }
                          className="w-full"
                        />
                      </div>

                      {isGrid && (
                        <>
                          <div>
                            <label className="block text-slate-600 mb-1">每行列数</label>
                            <div className="grid grid-cols-4 gap-1">
                              {[1, 2, 3, 4].map((col) => (
                                <button
                                  key={col}
                                  type="button"
                                  onClick={() => updateBlockDeviceStyle(selectedBlock.id, { columns: col })}
                                  className={`rounded border py-1 font-medium cursor-pointer ${
                                    resolved.columns === col
                                      ? 'border-blue-600 bg-blue-50 text-blue-700'
                                      : 'border-slate-200 text-slate-600 hover:bg-slate-50'
                                  }`}
                                >
                                  {col} 列
                                </button>
                              ))}
                            </div>
                          </div>

                          <div>
                            <label className="block text-slate-600 mb-1">卡片比例</label>
                            <select
                              value={resolved.aspectRatio}
                              onChange={(e) =>
                                updateBlockDeviceStyle(selectedBlock.id, {
                                  aspectRatio: e.target.value as BlockAspectRatio,
                                })
                              }
                              className="w-full rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-xs"
                            >
                              {ASPECT_RATIO_OPTIONS.map((ar) => (
                                <option key={ar} value={ar}>
                                  {ar}
                                </option>
                              ))}
                            </select>
                          </div>
                        </>
                      )}
                    </div>
                  );
                })()}
              </div>
            </>
          )}
        </div>
      </div>
    </div>
  );
}
