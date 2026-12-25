import { ChangeEvent, FormEvent, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  ApiError,
  apiRequest,
  apiUpload,
  buildSitePublicUrl,
  formatBytes,
  formatUtcTime,
  MediaAssetResponse,
  parseThemeConfig,
  ProductDetailResponse,
  ProductImageItem,
  ProductSummaryResponse,
  PublishProductResponse,
  SaveProductDraftRequest,
} from '@cj/shared';
import { PrivateMediaImage } from './PrivateMediaImage';

interface SiteProductsPanelProps {
  token: string;
  siteId: string;
  siteName: string;
  testDomain: string;
  themeConfigJson: string;
  onAuthExpired: () => void;
  onStorageChanged: () => Promise<boolean>;
}

interface UploadQueueItem {
  localId: string;
  file: File;
  status: 'uploading' | 'error';
  errorMessage?: string;
}

function generateProductRequestKey(): string {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return `prod_${crypto.randomUUID().slice(0, 12)}`;
  }
  return `prod_${Date.now()}`;
}

export function SiteProductsPanel({
  token,
  siteId,
  siteName,
  testDomain,
  themeConfigJson,
  onAuthExpired,
  onStorageChanged,
}: SiteProductsPanelProps) {
  const [products, setProducts] = useState<ProductSummaryResponse[]>([]);
  const [listLoading, setListLoading] = useState(true);
  const [listError, setListError] = useState<string | null>(null);

  // 当前选中的产品 ID；null 表示新建产品草稿模式
  const [selectedProductId, setSelectedProductId] = useState<string | null>(null);
  const [mode, setMode] = useState<'edit' | 'preview'>('edit');
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState<string | null>(null);

  // 当前产品表单状态
  const [name, setName] = useState('');
  const [modelNo, setModelNo] = useState('');
  const [description, setDescription] = useState('');
  const [images, setImages] = useState<ProductImageItem[]>([]);
  const [draftVersion, setDraftVersion] = useState<number | null>(null);
  const [publishStatus, setPublishStatus] = useState<'DRAFT' | 'PUBLISHED'>('DRAFT');
  const [publishedVersionNo, setPublishedVersionNo] = useState(0);
  const [productSlug, setProductSlug] = useState<string | null>(null);
  const [lastPublishedTime, setLastPublishedTime] = useState<string | null>(null);
  const [lastUpdatedTime, setLastUpdatedTime] = useState<string | null>(null);
  const [dirty, setDirty] = useState(false);
  const [createRequestKey, setCreateRequestKey] = useState<string>(() => generateProductRequestKey());

  // 上传队列（保留失败文件以支持一键重试）
  const [uploadQueue, setUploadQueue] = useState<UploadQueueItem[]>([]);
  const [previewImageIdx, setPreviewImageIdx] = useState(0);

  // 提交状态与反馈
  const [saving, setSaving] = useState(false);
  const [publishing, setPublishing] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  // 防止切换产品时的并发竞态覆盖（确保标题、型号、描述和图片始终对应当前产品）
  const activeContextSeqRef = useRef(0);
  const activeUploadControllersRef = useRef<Map<string, AbortController>>(new Map());
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const theme = useMemo(() => parseThemeConfig(themeConfigJson), [themeConfigJson]);

  const abortInFlightUploads = useCallback(() => {
    for (const controller of activeUploadControllersRef.current.values()) {
      controller.abort();
    }
    activeUploadControllersRef.current.clear();
  }, []);

  const resetEditorState = useCallback(() => {
    abortInFlightUploads();
    setName('');
    setModelNo('');
    setDescription('');
    setImages([]);
    setDraftVersion(null);
    setPublishStatus('DRAFT');
    setPublishedVersionNo(0);
    setProductSlug(null);
    setLastPublishedTime(null);
    setLastUpdatedTime(null);
    setDirty(false);
    setUploadQueue([]);
    setPreviewImageIdx(0);
    setDetailError(null);
    setFeedback(null);
  }, [abortInFlightUploads]);

  const applyProductDetail = useCallback((detail: ProductDetailResponse) => {
    setName(detail.name);
    setModelNo(detail.modelNo);
    setDescription(detail.description);
    setImages(detail.images);
    setDraftVersion(detail.version);
    setPublishStatus(detail.publishStatus);
    setPublishedVersionNo(detail.publishedVersionNo);
    setProductSlug(detail.slug);
    setLastPublishedTime(detail.lastPublishedTime);
    setLastUpdatedTime(detail.updateTime);
    setDirty(false);
    setUploadQueue([]);
    setPreviewImageIdx(0);
  }, []);

  const loadProductList = useCallback(async (): Promise<ProductSummaryResponse[] | null> => {
    setListLoading(true);
    setListError(null);
    try {
      const res = await apiRequest<ProductSummaryResponse[]>(
        `/api/workspace/sites/${siteId}/products`,
        { token }
      );
      setProducts(res.data);
      return res.data;
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return null;
      }
      setListError(err instanceof Error ? err.message : '加载产品列表失败');
      return null;
    } finally {
      setListLoading(false);
    }
  }, [siteId, token, onAuthExpired]);

  const openExistingProduct = useCallback(
    async (productId: string, nextMode: 'edit' | 'preview' = 'edit') => {
      const seq = ++activeContextSeqRef.current;
      resetEditorState();
      setSelectedProductId(productId);
      setMode(nextMode);
      setDetailLoading(true);
      try {
        const endpoint =
          nextMode === 'preview'
            ? `/api/workspace/sites/${siteId}/products/${productId}/preview`
            : `/api/workspace/sites/${siteId}/products/${productId}`;
        const res = await apiRequest<ProductDetailResponse>(endpoint, { token });
        if (seq !== activeContextSeqRef.current) return;
        applyProductDetail(res.data);
      } catch (err) {
        if (seq !== activeContextSeqRef.current) return;
        if (err instanceof ApiError && err.status === 401) {
          onAuthExpired();
          return;
        }
        setDetailError(err instanceof Error ? err.message : '加载产品草稿失败');
      } finally {
        if (seq === activeContextSeqRef.current) {
          setDetailLoading(false);
        }
      }
    },
    [siteId, token, resetEditorState, applyProductDetail, onAuthExpired]
  );

  const openNewProduct = useCallback(() => {
    activeContextSeqRef.current += 1;
    resetEditorState();
    setSelectedProductId(null);
    setMode('edit');
    setCreateRequestKey(generateProductRequestKey());
  }, [resetEditorState]);

  useEffect(() => {
    let active = true;
    activeContextSeqRef.current += 1;
    resetEditorState();
    setSelectedProductId(null);
    setCreateRequestKey(generateProductRequestKey());

    async function init() {
      const list = await loadProductList();
      if (!active || !list) return;
      if (list.length > 0) {
        void openExistingProduct(list[0].id, 'edit');
      }
    }
    void init();

    return () => {
      active = false;
      abortInFlightUploads();
    };
  }, [siteId, loadProductList, openExistingProduct, resetEditorState, abortInFlightUploads]);

  const uploadSingleFile = useCallback(
    async (localId: string, file: File) => {
      const contextSeq = activeContextSeqRef.current;
      const controller = new AbortController();
      activeUploadControllersRef.current.set(localId, controller);

      setUploadQueue((prev) =>
        prev.map((item) =>
          item.localId === localId ? { ...item, status: 'uploading', errorMessage: undefined } : item
        )
      );

      try {
        const formData = new FormData();
        formData.append('file', file);
        const res = await apiUpload<MediaAssetResponse>(
          `/api/workspace/sites/${siteId}/media/images`,
          formData,
          { token, signal: controller.signal }
        );
        if (contextSeq !== activeContextSeqRef.current) return;

        const uploaded: ProductImageItem = {
          assetId: res.data.id,
          originalName: res.data.originalName,
          contentType: res.data.contentType,
          fileSizeBytes: res.data.fileSizeBytes,
          contentPath: res.data.contentPath,
        };
        setImages((prev) => {
          if (prev.some((img) => img.assetId === uploaded.assetId)) return prev;
          return [...prev, uploaded];
        });
        setUploadQueue((prev) => prev.filter((item) => item.localId !== localId));
        setDirty(true);
        void onStorageChanged();
      } catch (err) {
        if (controller.signal.aborted || contextSeq !== activeContextSeqRef.current) return;
        if (err instanceof ApiError && err.status === 401) {
          onAuthExpired();
          return;
        }
        const message = err instanceof Error ? err.message : '图片上传失败，请重试';
        setUploadQueue((prev) =>
          prev.map((item) =>
            item.localId === localId ? { ...item, status: 'error', errorMessage: message } : item
          )
        );
      } finally {
        activeUploadControllersRef.current.delete(localId);
      }
    },
    [siteId, token, onAuthExpired, onStorageChanged]
  );

  function handleSelectFiles(e: ChangeEvent<HTMLInputElement>) {
    const selected = Array.from(e.target.files || []);
    if (fileInputRef.current) {
      fileInputRef.current.value = '';
    }
    if (selected.length === 0) return;

    const remainingSlots = Math.max(0, 20 - images.length - uploadQueue.length);
    if (remainingSlots <= 0) {
      setFeedback({ type: 'error', text: '单个产品最多关联 20 张图片' });
      return;
    }

    const filesToUpload = selected.slice(0, remainingSlots);
    const queuedItems: UploadQueueItem[] = filesToUpload.map((file, idx) => ({
      localId: `up_${Date.now()}_${idx}_${Math.random().toString(36).slice(2, 7)}`,
      file,
      status: 'uploading',
    }));

    setUploadQueue((prev) => [...prev, ...queuedItems]);
    for (const item of queuedItems) {
      void uploadSingleFile(item.localId, item.file);
    }
  }

  function moveImage(index: number, delta: -1 | 1) {
    const target = index + delta;
    if (target < 0 || target >= images.length) return;
    setImages((prev) => {
      const next = [...prev];
      const [moved] = next.splice(index, 1);
      next.splice(target, 0, moved);
      return next;
    });
    setDirty(true);
  }

  function removeImage(assetId: string) {
    setImages((prev) => prev.filter((img) => img.assetId !== assetId));
    setPreviewImageIdx(0);
    setDirty(true);
  }

  function removeFailedUpload(localId: string) {
    const ctrl = activeUploadControllersRef.current.get(localId);
    if (ctrl) {
      ctrl.abort();
      activeUploadControllersRef.current.delete(localId);
    }
    setUploadQueue((prev) => prev.filter((item) => item.localId !== localId));
  }

  async function persistDraftOnly(): Promise<ProductDetailResponse | null> {
    const trimmedName = name.trim();
    if (!trimmedName) {
      setFeedback({ type: 'error', text: '请输入产品名称' });
      return null;
    }
    if (uploadQueue.some((item) => item.status === 'uploading')) {
      setFeedback({ type: 'error', text: '请等待图片上传完成后再保存' });
      return null;
    }

    const payload: SaveProductDraftRequest = {
      name: trimmedName,
      modelNo: modelNo.trim(),
      description,
      imageAssetIds: images.map((img) => img.assetId),
      ...(selectedProductId
        ? { expectedVersion: draftVersion ?? undefined }
        : { requestKey: createRequestKey }),
    };

    const res = selectedProductId
      ? await apiRequest<ProductDetailResponse>(
          `/api/workspace/sites/${siteId}/products/${selectedProductId}`,
          { method: 'PUT', token, body: payload }
        )
      : await apiRequest<ProductDetailResponse>(`/api/workspace/sites/${siteId}/products`, {
          method: 'POST',
          token,
          body: payload,
        });

    setSelectedProductId(res.data.id);
    applyProductDetail(res.data);
    if (!selectedProductId) {
      setCreateRequestKey(generateProductRequestKey());
    }
    return res.data;
  }

  async function saveDraft(switchToPreviewAfter: boolean) {
    const contextSeq = activeContextSeqRef.current;
    setSaving(true);
    setFeedback(null);
    try {
      const saved = await persistDraftOnly();
      if (!saved || contextSeq !== activeContextSeqRef.current) return;
      if (switchToPreviewAfter) {
        setMode('preview');
      }
      const refreshedList = await loadProductList();
      if (contextSeq !== activeContextSeqRef.current) return;
      const statusHint =
        saved.publishStatus === 'PUBLISHED'
          ? `产品草稿已保存（线上仍保持 v${saved.publishedVersionNo}）`
          : '产品草稿已保存（仅当前工作空间可见）';
      setFeedback({
        type: 'success',
        text: refreshedList
          ? statusHint
          : `${statusHint}；列表刷新失败，请手动刷新，勿重复提交`,
      });
    } catch (err) {
      if (contextSeq !== activeContextSeqRef.current) return;
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '保存产品草稿失败',
      });
    } finally {
      if (contextSeq === activeContextSeqRef.current) {
        setSaving(false);
      }
    }
  }

  async function handlePublishProduct() {
    const contextSeq = activeContextSeqRef.current;
    setPublishing(true);
    setFeedback(null);
    try {
      let targetProductId = selectedProductId;
      if (!targetProductId || dirty) {
        const saved = await persistDraftOnly();
        if (!saved || contextSeq !== activeContextSeqRef.current) return;
        targetProductId = saved.id;
      }
      const res = await apiRequest<PublishProductResponse>(
        `/api/workspace/sites/${siteId}/products/${targetProductId}/publish`,
        { method: 'POST', token }
      );
      if (contextSeq !== activeContextSeqRef.current) return;

      setPublishStatus('PUBLISHED');
      setPublishedVersionNo(res.data.publishedVersionNo);
      setProductSlug(res.data.slug);
      setLastPublishedTime(res.data.publishedTime);

      const [refreshedList, refreshedWorkspace] = await Promise.all([
        loadProductList(),
        onStorageChanged(),
      ]);
      if (contextSeq !== activeContextSeqRef.current) return;
      const publicUrl = buildSitePublicUrl(res.data.testDomain, res.data.publicPath);
      setFeedback({
        type: 'success',
        text:
          refreshedList && refreshedWorkspace
            ? `已单独发布 v${res.data.publishedVersionNo}（${publicUrl}）`
            : `已单独发布 v${res.data.publishedVersionNo}；列表刷新失败，请手动刷新，勿重复提交`,
      });
    } catch (err) {
      if (contextSeq !== activeContextSeqRef.current) return;
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '产品发布失败，线上版本未变更',
      });
    } finally {
      if (contextSeq === activeContextSeqRef.current) {
        setPublishing(false);
      }
    }
  }

  async function handleFormSubmit(e: FormEvent) {
    e.preventDefault();
    await saveDraft(false);
  }

  async function handleDeleteProduct() {
    if (!selectedProductId) return;
    const targetId = selectedProductId;
    setDeleting(true);
    setFeedback(null);
    try {
      await apiRequest<null>(`/api/workspace/sites/${siteId}/products/${targetId}`, {
        method: 'DELETE',
        token,
      });
      const list = await loadProductList();
      if (list && list.length > 0) {
        await openExistingProduct(list[0].id, 'edit');
      } else {
        openNewProduct();
      }
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '删除产品草稿失败',
      });
    } finally {
      setDeleting(false);
    }
  }

  const activePreviewImage = images[previewImageIdx] || images[0] || null;
  const uploadingCount = uploadQueue.filter((q) => q.status === 'uploading').length;
  const failedCount = uploadQueue.filter((q) => q.status === 'error').length;

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
      {/* 左侧产品列表 */}
      <aside className="lg:col-span-4 rounded-xl bg-white border border-slate-200 overflow-hidden">
        <div className="px-4 py-3.5 border-b border-slate-200 flex items-center justify-between gap-2">
          <h2 className="text-sm font-semibold text-slate-900">产品草稿（{products.length}）</h2>
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={() => void loadProductList()}
              disabled={listLoading}
              className="rounded border border-slate-300 px-2 py-1 text-xs text-slate-700 hover:bg-slate-50 cursor-pointer"
            >
              刷新
            </button>
            <button
              type="button"
              onClick={openNewProduct}
              className="rounded bg-blue-600 px-2.5 py-1 text-xs font-medium text-white hover:bg-blue-700 cursor-pointer"
            >
              + 新建产品
            </button>
          </div>
        </div>

        {listError && (
          <div className="m-3 rounded-lg bg-red-50 border border-red-200 px-3 py-2 text-xs text-red-700">
            {listError}
          </div>
        )}

        {listLoading && products.length === 0 ? (
          <div className="py-10 text-center text-xs text-slate-500">加载产品列表...</div>
        ) : products.length === 0 ? (
          <div className="py-10 px-4 text-center text-xs text-slate-500">
            暂无产品草稿，请在右侧录入首个产品
          </div>
        ) : (
          <ul className="divide-y divide-slate-100 max-h-[640px] overflow-y-auto">
            {products.map((item) => {
              const isSelected = selectedProductId === item.id;
              return (
                <li key={item.id}>
                  <button
                    type="button"
                    onClick={() => void openExistingProduct(item.id, mode)}
                    className={`w-full text-left px-4 py-3 flex items-center gap-3 transition-colors cursor-pointer ${
                      isSelected ? 'bg-blue-50/80' : 'hover:bg-slate-50'
                    }`}
                  >
                    <div className="w-12 h-12 rounded-lg overflow-hidden border border-slate-200 shrink-0 bg-slate-100">
                      {item.coverImageContentPath ? (
                        <PrivateMediaImage
                          contentPath={item.coverImageContentPath}
                          token={token}
                          alt={item.name}
                          className="w-full h-full object-cover"
                        />
                      ) : (
                        <div className="w-full h-full flex items-center justify-center text-[11px] text-slate-400">
                          无图
                        </div>
                      )}
                    </div>
                    <div className="min-w-0 flex-1">
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-sm font-medium text-slate-900 truncate">{item.name}</span>
                        <span
                          className={`shrink-0 rounded-full px-2 py-0.5 text-[11px] font-medium ${
                            item.publishStatus === 'PUBLISHED'
                              ? 'bg-emerald-50 text-emerald-700'
                              : 'bg-amber-50 text-amber-700'
                          }`}
                        >
                          {item.publishStatus === 'PUBLISHED' ? `已发布 v${item.publishedVersionNo}` : '草稿'}
                        </span>
                      </div>
                      <div className="mt-1 flex items-center gap-2 text-xs text-slate-500">
                        <span className="truncate font-mono">{item.modelNo || '无型号'}</span>
                        <span>·</span>
                        <span>{item.imageCount} 图</span>
                      </div>
                    </div>
                  </button>
                </li>
              );
            })}
          </ul>
        )}
      </aside>

      {/* 右侧编辑 / 私有预览区 */}
      <section className="lg:col-span-8 rounded-xl bg-white border border-slate-200 overflow-hidden">
        <div className="px-5 py-3.5 border-b border-slate-200 flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <h3 className="text-sm font-semibold text-slate-900">
              {selectedProductId ? '产品草稿' : '新建产品草稿'}
            </h3>
            {selectedProductId && (
              <span
                className={`rounded-full px-2 py-0.5 text-xs font-medium ${
                  publishStatus === 'PUBLISHED'
                    ? 'bg-emerald-50 text-emerald-700'
                    : 'bg-amber-50 text-amber-700'
                }`}
              >
                {publishStatus === 'PUBLISHED' ? `已发布 v${publishedVersionNo}` : '草稿未发布'}
              </span>
            )}
            {dirty && <span className="text-xs font-medium text-amber-600">未保存修改</span>}
          </div>

          <div className="flex flex-wrap items-center gap-2">
            {publishStatus === 'PUBLISHED' && productSlug && (
              <>
                <a
                  href={buildSitePublicUrl(testDomain, `/products/${productSlug}`)}
                  target="_blank"
                  rel="noreferrer"
                  className="rounded-md border border-emerald-300 px-2.5 py-1 text-xs font-medium text-emerald-700 hover:bg-emerald-50"
                >
                  线上详情 ↗
                </a>
                <a
                  href={buildSitePublicUrl(testDomain, '/products')}
                  target="_blank"
                  rel="noreferrer"
                  className="rounded-md border border-slate-300 px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50"
                >
                  产品列表 ↗
                </a>
              </>
            )}
            <div className="inline-flex rounded-lg border border-slate-300 bg-slate-50 p-0.5 text-xs">
              <button
                type="button"
                onClick={() => setMode('edit')}
                className={`rounded-md px-3 py-1 font-medium cursor-pointer ${
                  mode === 'edit' ? 'bg-white text-slate-900 shadow-xs' : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                编辑草稿
              </button>
              <button
                type="button"
                onClick={() => setMode('preview')}
                className={`rounded-md px-3 py-1 font-medium cursor-pointer ${
                  mode === 'preview'
                    ? 'bg-white text-slate-900 shadow-xs'
                    : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                私有预览
              </button>
            </div>
          </div>
        </div>

        <div className="p-5 space-y-4">
          {detailError && (
            <div className="rounded-lg bg-red-50 border border-red-200 px-4 py-3 text-sm text-red-700">
              {detailError}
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

          {detailLoading ? (
            <div className="py-16 text-center text-sm text-slate-500">加载当前产品草稿...</div>
          ) : mode === 'edit' ? (
            <form onSubmit={handleFormSubmit} className="space-y-5">
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">产品名称 *</label>
                  <input
                    type="text"
                    required
                    maxLength={160}
                    value={name}
                    onChange={(e) => {
                      setName(e.target.value);
                      setDirty(true);
                    }}
                    placeholder="例如：Industrial Hydraulic Press"
                    className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">产品型号</label>
                  <input
                    type="text"
                    maxLength={100}
                    value={modelNo}
                    onChange={(e) => {
                      setModelNo(e.target.value);
                      setDirty(true);
                    }}
                    placeholder="例如：HP-500T"
                    className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm font-mono focus:border-blue-500 focus:outline-none"
                  />
                </div>
              </div>

              {/* 图片上传与失败重试 */}
              <div className="space-y-3">
                <div className="flex items-center justify-between">
                  <label className="text-xs font-medium text-slate-700">
                    产品图片（{images.length}/20）
                  </label>
                  <div>
                    <input
                      ref={fileInputRef}
                      type="file"
                      accept="image/png,image/jpeg,image/webp,image/gif"
                      multiple
                      onChange={handleSelectFiles}
                      className="hidden"
                      id={`product-image-upload-${siteId}`}
                    />
                    <label
                      htmlFor={`product-image-upload-${siteId}`}
                      className="inline-block rounded-md border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 cursor-pointer"
                    >
                      上传图片
                    </label>
                  </div>
                </div>

                {uploadQueue.length > 0 && (
                  <div className="space-y-2">
                    {uploadQueue.map((item) => (
                      <div
                        key={item.localId}
                        className={`rounded-lg border px-3 py-2 text-xs flex items-center justify-between gap-3 ${
                          item.status === 'error'
                            ? 'bg-red-50 border-red-200 text-red-700'
                            : 'bg-blue-50 border-blue-200 text-blue-700'
                        }`}
                      >
                        <div className="min-w-0">
                          <div className="font-medium truncate">{item.file.name}</div>
                          <div className="mt-0.5 opacity-85">
                            {item.status === 'uploading'
                              ? '正在上传...'
                              : item.errorMessage || '上传失败'}
                          </div>
                        </div>
                        <div className="flex items-center gap-2 shrink-0">
                          {item.status === 'error' && (
                            <button
                              type="button"
                              onClick={() => void uploadSingleFile(item.localId, item.file)}
                              className="rounded bg-red-600 px-2.5 py-1 text-xs font-medium text-white hover:bg-red-700 cursor-pointer"
                            >
                              重试
                            </button>
                          )}
                          <button
                            type="button"
                            onClick={() => removeFailedUpload(item.localId)}
                            className="rounded border border-current px-2 py-1 text-xs hover:bg-white/60 cursor-pointer"
                          >
                            移除
                          </button>
                        </div>
                      </div>
                    ))}
                  </div>
                )}

                {images.length === 0 ? (
                  <div className="rounded-lg border border-dashed border-slate-300 py-8 text-center text-xs text-slate-500">
                    支持 PNG / JPG / WebP / GIF，单张最大 10 MB
                  </div>
                ) : (
                  <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-3">
                    {images.map((img, idx) => (
                      <div
                        key={img.assetId}
                        className="rounded-lg border border-slate-200 overflow-hidden bg-white flex flex-col"
                      >
                        <div className="relative h-28 bg-slate-100">
                          <PrivateMediaImage
                            contentPath={img.contentPath}
                            token={token}
                            alt={img.originalName}
                            className="w-full h-full object-cover"
                          />
                          {idx === 0 && (
                            <span className="absolute top-1.5 left-1.5 rounded bg-slate-900/80 px-1.5 py-0.5 text-[10px] font-medium text-white">
                              主图
                            </span>
                          )}
                        </div>
                        <div className="p-2 space-y-1.5">
                          <div className="text-[11px] text-slate-700 truncate" title={img.originalName}>
                            {img.originalName}
                          </div>
                          <div className="flex items-center justify-between text-[11px] text-slate-400">
                            <span>{formatBytes(img.fileSizeBytes)}</span>
                            <div className="flex items-center gap-1">
                              <button
                                type="button"
                                disabled={idx === 0}
                                onClick={() => moveImage(idx, -1)}
                                className="px-1 text-slate-600 hover:text-slate-900 disabled:opacity-30 cursor-pointer"
                                title="前移"
                              >
                                ←
                              </button>
                              <button
                                type="button"
                                disabled={idx === images.length - 1}
                                onClick={() => moveImage(idx, 1)}
                                className="px-1 text-slate-600 hover:text-slate-900 disabled:opacity-30 cursor-pointer"
                                title="后移"
                              >
                                →
                              </button>
                              <button
                                type="button"
                                onClick={() => removeImage(img.assetId)}
                                className="px-1 text-rose-600 hover:text-rose-800 cursor-pointer"
                                title="移除"
                              >
                                ×
                              </button>
                            </div>
                          </div>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">产品描述</label>
                <textarea
                  rows={6}
                  maxLength={20000}
                  value={description}
                  onChange={(e) => {
                    setDescription(e.target.value);
                    setDirty(true);
                  }}
                  placeholder="请输入产品规格、应用场景、交付说明等"
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none"
                />
              </div>

              <div className="pt-2 border-t border-slate-100 flex flex-wrap items-center justify-between gap-3">
                <div className="text-xs text-slate-400">
                  {lastUpdatedTime ? `最近保存：${formatUtcTime(lastUpdatedTime)}` : '尚未保存'}
                  {lastPublishedTime && (
                    <span className="ml-2 text-emerald-600">最近发布：{formatUtcTime(lastPublishedTime)}</span>
                  )}
                  {failedCount > 0 && (
                    <span className="ml-2 text-rose-600">{failedCount} 张图片上传失败</span>
                  )}
                </div>

                <div className="flex flex-wrap items-center gap-2">
                  {selectedProductId && publishStatus === 'DRAFT' && (
                    <button
                      type="button"
                      disabled={deleting || saving || publishing}
                      onClick={() => void handleDeleteProduct()}
                      className="rounded-md border border-rose-200 px-3 py-1.5 text-xs font-medium text-rose-700 hover:bg-rose-50 disabled:opacity-50 cursor-pointer"
                    >
                      {deleting ? '删除中...' : '删除草稿'}
                    </button>
                  )}
                  <button
                    type="submit"
                    disabled={saving || publishing || uploadingCount > 0}
                    className="rounded-md border border-slate-300 bg-white px-3.5 py-1.5 text-xs font-medium text-slate-800 hover:bg-slate-50 disabled:opacity-50 cursor-pointer"
                  >
                    {saving ? '保存中...' : '保存草稿'}
                  </button>
                  <button
                    type="button"
                    disabled={saving || publishing || uploadingCount > 0}
                    onClick={() => void saveDraft(true)}
                    className="rounded-md border border-blue-200 bg-blue-50 px-3.5 py-1.5 text-xs font-medium text-blue-700 hover:bg-blue-100 disabled:opacity-50 cursor-pointer"
                  >
                    保存并预览
                  </button>
                  <button
                    type="button"
                    disabled={saving || publishing || uploadingCount > 0}
                    onClick={() => void handlePublishProduct()}
                    className="rounded-md bg-blue-600 px-4 py-1.5 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
                  >
                    {publishing ? '发布中...' : dirty || !selectedProductId ? '保存并发布' : '发布产品'}
                  </button>
                </div>
              </div>
            </form>
          ) : (
            /* 私有预览画布 */
            <div className="rounded-xl border border-slate-200 overflow-hidden">
              <div className="px-4 py-2.5 bg-slate-900 text-slate-200 flex items-center justify-between text-xs">
                <span className="font-medium">私有预览 · 仅当前工作空间可见</span>
                <code className="text-slate-400">{testDomain}</code>
              </div>

              <div style={{ fontFamily: theme.fontFamily, backgroundColor: theme.surfaceColor, color: theme.accentColor }}>
                <div className="px-6 h-12 border-b border-slate-200 flex items-center justify-between text-sm">
                  <span className="font-bold">{siteName}</span>
                  <span className="text-xs text-slate-500">Product Preview</span>
                </div>

                <div className="p-6 grid grid-cols-1 md:grid-cols-12 gap-6">
                  <div className="md:col-span-6 space-y-3">
                    <div className="aspect-4/3 rounded-xl overflow-hidden border border-slate-200 bg-slate-100">
                      {activePreviewImage ? (
                        <PrivateMediaImage
                          contentPath={activePreviewImage.contentPath}
                          token={token}
                          alt={name || activePreviewImage.originalName}
                          className="w-full h-full object-contain bg-white"
                        />
                      ) : (
                        <div className="w-full h-full flex items-center justify-center text-xs text-slate-400">
                          暂无产品图片
                        </div>
                      )}
                    </div>

                    {images.length > 1 && (
                      <div className="grid grid-cols-5 gap-2">
                        {images.map((img, idx) => (
                          <button
                            key={img.assetId}
                            type="button"
                            onClick={() => setPreviewImageIdx(idx)}
                            className={`aspect-square rounded-lg overflow-hidden border cursor-pointer ${
                              idx === previewImageIdx ? 'border-blue-600 ring-2 ring-blue-100' : 'border-slate-200'
                            }`}
                          >
                            <PrivateMediaImage
                              contentPath={img.contentPath}
                              token={token}
                              alt={img.originalName}
                              className="w-full h-full object-cover"
                            />
                          </button>
                        ))}
                      </div>
                    )}
                  </div>

                  <div className="md:col-span-6 space-y-4">
                    <div>
                      <h1 className="text-2xl font-bold leading-snug">{name || '未命名产品'}</h1>
                      {modelNo && (
                        <div className="mt-2 inline-block rounded bg-slate-100 px-2.5 py-1 font-mono text-xs text-slate-700">
                          Model: {modelNo}
                        </div>
                      )}
                    </div>

                    <div className="border-t border-slate-200 pt-4">
                      <div className="text-xs font-semibold uppercase tracking-wider text-slate-400 mb-2">
                        Description
                      </div>
                      <div className="text-sm leading-relaxed text-slate-700 whitespace-pre-wrap break-words">
                        {description || '暂无产品描述'}
                      </div>
                    </div>

                    <div className="pt-2">
                      <span
                        className="inline-block rounded-lg px-5 py-2.5 text-sm font-semibold text-white"
                        style={{ backgroundColor: theme.primaryColor }}
                      >
                        Request a Quote
                      </span>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          )}
        </div>
      </section>
    </div>
  );
}
