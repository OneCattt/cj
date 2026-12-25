import { ChangeEvent, FormEvent, useCallback, useEffect, useRef, useState } from 'react';
import {
  ApiError,
  apiRequest,
  apiUpload,
  BatchMediaUploadResponse,
  formatBytes,
  formatUtcTime,
  MediaAssetResponse,
  MediaReferenceItemResponse,
  SiteSummaryResponse,
  WorkspaceMediaLibraryResponse,
} from '@cj/shared';
import { PrivateMediaImage } from './PrivateMediaImage';

interface MediaLibraryPanelProps {
  token: string;
  sites: SiteSummaryResponse[];
  onAuthExpired: () => void;
  onStorageChanged: () => Promise<boolean>;
}

const REF_TYPE_LABELS: Record<string, string> = {
  PRODUCT_DRAFT: '产品草稿',
  PRODUCT_PUBLISHED: '已发布产品',
  ARTICLE_DRAFT: '文章草稿',
  ARTICLE_PUBLISHED: '已发布文章',
};

export function MediaLibraryPanel({
  token,
  sites,
  onAuthExpired,
  onStorageChanged,
}: MediaLibraryPanelProps) {
  const [library, setLibrary] = useState<WorkspaceMediaLibraryResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [filterSiteId, setFilterSiteId] = useState('');
  const [filterFolder, setFilterFolder] = useState('');
  const [keyword, setKeyword] = useState('');
  const [uploadSiteId, setUploadSiteId] = useState<string>(() => sites[0]?.id || '');
  const [uploadFolder, setUploadFolder] = useState('');
  const [uploading, setUploading] = useState(false);
  const [batchReport, setBatchReport] = useState<BatchMediaUploadResponse | null>(null);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  // 引用详情弹窗状态
  const [refTarget, setRefTarget] = useState<MediaAssetResponse | null>(null);
  const [references, setReferences] = useState<MediaReferenceItemResponse[]>([]);
  const [refLoading, setRefLoading] = useState(false);

  // 裁剪面板状态
  const [cropTarget, setCropTarget] = useState<MediaAssetResponse | null>(null);
  const [cropX, setCropX] = useState('0');
  const [cropY, setCropY] = useState('0');
  const [cropW, setCropW] = useState('400');
  const [cropH, setCropH] = useState('300');
  const [cropping, setCropping] = useState(false);

  const batchInputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    if (!uploadSiteId && sites.length > 0) {
      setUploadSiteId(sites[0].id);
    }
  }, [sites, uploadSiteId]);

  const loadLibrary = useCallback(async () => {
    setLoading(true);
    try {
      const params = new URLSearchParams();
      if (filterSiteId) params.set('siteId', filterSiteId);
      if (filterFolder) params.set('folder', filterFolder);
      if (keyword.trim()) params.set('keyword', keyword.trim());
      const qs = params.toString();
      const res = await apiRequest<WorkspaceMediaLibraryResponse>(
        `/api/workspace/media${qs ? `?${qs}` : ''}`,
        { token }
      );
      setLibrary(res.data);
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '加载共享素材库失败' });
    } finally {
      setLoading(false);
    }
  }, [token, filterSiteId, filterFolder, keyword, onAuthExpired]);

  useEffect(() => {
    void loadLibrary();
  }, [loadLibrary]);

  async function handleBatchUpload(e: ChangeEvent<HTMLInputElement>) {
    const files = Array.from(e.target.files || []);
    if (batchInputRef.current) batchInputRef.current.value = '';
    if (files.length === 0) return;
    const targetSiteId = uploadSiteId || sites[0]?.id;
    if (!targetSiteId) {
      setFeedback({ type: 'error', text: '请先创建一个站点后再上传素材' });
      return;
    }

    setUploading(true);
    setFeedback(null);
    setBatchReport(null);
    try {
      const formData = new FormData();
      files.forEach((f, idx) => {
        formData.append('files', f);
        formData.append('uploadKeys', `batch_${Date.now()}_${idx}_${f.size}`);
      });
      if (uploadFolder.trim()) {
        formData.append('folder', uploadFolder.trim());
      }
      const res = await apiUpload<BatchMediaUploadResponse>(
        `/api/workspace/sites/${targetSiteId}/media/images/batch`,
        formData,
        { token }
      );
      setBatchReport(res.data);
      await Promise.all([loadLibrary(), onStorageChanged()]);
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '批量上传失败' });
    } finally {
      setUploading(false);
    }
  }

  async function handleViewReferences(asset: MediaAssetResponse) {
    setRefTarget(asset);
    setRefLoading(true);
    try {
      const res = await apiRequest<MediaReferenceItemResponse[]>(
        `/api/workspace/media/${asset.id}/references`,
        { token }
      );
      setReferences(res.data);
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '加载引用关系失败' });
    } finally {
      setRefLoading(false);
    }
  }

  async function handleDelete(asset: MediaAssetResponse) {
    setFeedback(null);
    try {
      await apiRequest(`/api/workspace/media/${asset.id}`, { method: 'DELETE', token });
      if (refTarget?.id === asset.id) setRefTarget(null);
      await Promise.all([loadLibrary(), onStorageChanged()]);
      setFeedback({ type: 'success', text: `已删除「${asset.originalName}」并释放原图配额` });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '删除素材失败' });
    }
  }

  async function handleCropSubmit(e: FormEvent) {
    e.preventDefault();
    if (!cropTarget) return;
    setCropping(true);
    setFeedback(null);
    try {
      await apiRequest<MediaAssetResponse>(`/api/workspace/media/${cropTarget.id}/crop`, {
        method: 'POST',
        token,
        body: {
          x: Math.max(0, Number(cropX) || 0),
          y: Math.max(0, Number(cropY) || 0),
          width: Math.max(1, Number(cropW) || 100),
          height: Math.max(1, Number(cropH) || 100),
        },
      });
      setCropTarget(null);
      await loadLibrary();
      setFeedback({ type: 'success', text: '裁剪完成（原图已完整保留，派生图不另计存储额度）' });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '图片裁剪失败' });
    } finally {
      setCropping(false);
    }
  }

  const used = library?.usedStorageBytes ?? 0;
  const max = library?.maxStorageBytes ?? 1;
  const pct = max > 0 ? Math.min(100, Math.round((used / max) * 100)) : 0;

  return (
    <div className="space-y-4">
      {/* 配额与批量上传栏 */}
      <div className="rounded-xl bg-white border border-slate-200 p-5 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-base font-semibold text-slate-900">工作空间共享素材库</h2>
            <div className="mt-1 text-xs text-slate-600">
              共享存储：{formatBytes(used)} / {formatBytes(max)}（{pct}%，仅计原图一次，跨站复用与派生压缩图不重复计额）
            </div>
          </div>
          <div className="w-48 h-2 rounded-full bg-slate-100 overflow-hidden">
            <div
              className={`h-full ${pct >= 90 ? 'bg-rose-500' : 'bg-blue-600'}`}
              style={{ width: `${pct}%` }}
            />
          </div>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-3 pt-3 border-t border-slate-100">
          <div className="flex flex-wrap items-center gap-2">
            <select
              aria-label="按来源站点筛选素材"
              value={filterSiteId}
              onChange={(e) => setFilterSiteId(e.target.value)}
              className="rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
            >
              <option value="">全部站点</option>
              {sites.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name}
                </option>
              ))}
            </select>
            <select
              aria-label="按文件夹筛选素材"
              value={filterFolder}
              onChange={(e) => setFilterFolder(e.target.value)}
              className="rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
            >
              <option value="">全部文件夹</option>
              {(library?.folders || []).map((f) => (
                <option key={f} value={f}>
                  {f}
                </option>
              ))}
            </select>
            <input
              type="text"
              value={keyword}
              onChange={(e) => setKeyword(e.target.value)}
              placeholder="搜文件名或文件夹"
              className="w-40 rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
            />
          </div>

          <div className="flex flex-wrap items-center gap-2">
            {sites.length > 0 && (
              <select
                aria-label="归属站点"
                value={uploadSiteId}
                onChange={(e) => setUploadSiteId(e.target.value)}
                className="rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
              >
                {sites.map((s) => (
                  <option key={s.id} value={s.id}>
                    上传至：{s.name}
                  </option>
                ))}
              </select>
            )}
            <input
              type="text"
              maxLength={64}
              value={uploadFolder}
              onChange={(e) => setUploadFolder(e.target.value)}
              placeholder="文件夹（选填）"
              className="w-32 rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
            />
            <input
              ref={batchInputRef}
              type="file"
              accept="image/png,image/jpeg,image/webp,image/gif"
              multiple
              onChange={(e) => void handleBatchUpload(e)}
              className="hidden"
              id="workspace-media-batch-upload"
            />
            <label
              htmlFor="workspace-media-batch-upload"
              className="rounded-md bg-blue-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-blue-700 cursor-pointer"
            >
              {uploading ? '上传中...' : '批量上传图片'}
            </label>
          </div>
        </div>
      </div>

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

      {batchReport && (
        <div className="rounded-xl bg-white border border-slate-200 p-4 text-xs space-y-2">
          <div className="flex items-center justify-between font-medium text-slate-900">
            <span>
              批量上传结果：共 {batchReport.total} 张 · 成功 {batchReport.successCount} · 失败 {batchReport.failedCount}
            </span>
            <button type="button" onClick={() => setBatchReport(null)} className="text-slate-500 cursor-pointer">
              关闭
            </button>
          </div>
          <ul className="space-y-1">
            {batchReport.items.map((it) => (
              <li key={it.index} className={it.success ? 'text-emerald-700' : 'text-rose-700'}>
                {it.originalName || `文件 #${it.index + 1}`}：
                {it.success ? '上传成功（已生成压缩版）' : it.errorMessage}
              </li>
            ))}
          </ul>
        </div>
      )}

      {cropTarget && (
        <form
          onSubmit={handleCropSubmit}
          className="rounded-xl bg-white border border-blue-200 p-4 grid grid-cols-2 md:grid-cols-6 gap-3 items-end"
        >
          <div className="col-span-2 md:col-span-6 flex items-center justify-between text-xs font-semibold text-slate-900">
            <span>
              裁剪「{cropTarget.originalName}」（原图尺寸：{cropTarget.width || '?'} × {cropTarget.height || '?'}，原图保留）
            </span>
            <button type="button" onClick={() => setCropTarget(null)} className="text-slate-500 cursor-pointer">
              取消
            </button>
          </div>
          <div>
            <label className="block text-[11px] text-slate-600 mb-1">X</label>
            <input type="number" min={0} value={cropX} onChange={(e) => setCropX(e.target.value)} className="w-full rounded border border-slate-300 px-2 py-1 text-xs" />
          </div>
          <div>
            <label className="block text-[11px] text-slate-600 mb-1">Y</label>
            <input type="number" min={0} value={cropY} onChange={(e) => setCropY(e.target.value)} className="w-full rounded border border-slate-300 px-2 py-1 text-xs" />
          </div>
          <div>
            <label className="block text-[11px] text-slate-600 mb-1">宽 (px)</label>
            <input type="number" min={1} value={cropW} onChange={(e) => setCropW(e.target.value)} className="w-full rounded border border-slate-300 px-2 py-1 text-xs" />
          </div>
          <div>
            <label className="block text-[11px] text-slate-600 mb-1">高 (px)</label>
            <input type="number" min={1} value={cropH} onChange={(e) => setCropH(e.target.value)} className="w-full rounded border border-slate-300 px-2 py-1 text-xs" />
          </div>
          <button
            type="submit"
            disabled={cropping}
            className="col-span-2 rounded-md bg-blue-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
          >
            {cropping ? '裁剪中...' : '生成裁剪展示图'}
          </button>
        </form>
      )}

      {refTarget && (
        <div className="rounded-xl bg-white border border-slate-200 p-4 text-xs space-y-2">
          <div className="flex items-center justify-between">
            <span className="font-semibold text-slate-900">
              引用详情：{refTarget.originalName}（ID: {refTarget.id}）
            </span>
            <button type="button" onClick={() => setRefTarget(null)} className="text-slate-500 cursor-pointer">
              关闭
            </button>
          </div>
          {refLoading ? (
            <div className="text-slate-500">加载引用明细...</div>
          ) : references.length === 0 ? (
            <div className="text-emerald-700">当前无引用，可安全删除</div>
          ) : (
            <ul className="space-y-1 text-slate-700">
              {references.map((r, i) => (
                <li key={i}>
                  [{REF_TYPE_LABELS[r.refType] || r.refType}] {r.siteName} · {r.targetTitle}
                </li>
              ))}
            </ul>
          )}
        </div>
      )}

      {/* 素材网格 */}
      {loading && !library ? (
        <div className="rounded-xl bg-white border border-slate-200 py-12 text-center text-sm text-slate-500">
          加载素材库...
        </div>
      ) : !library || library.items.length === 0 ? (
        <div className="rounded-xl bg-white border border-dashed border-slate-300 py-14 text-center text-sm text-slate-500">
          暂无素材
        </div>
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {library.items.map((item) => (
            <div key={item.id} className="rounded-xl bg-white border border-slate-200 overflow-hidden flex flex-col">
              <div className="aspect-4/3 bg-slate-100 overflow-hidden">
                <PrivateMediaImage
                  contentPath={item.hasCompressedVariant && item.compressedContentPath ? item.compressedContentPath : item.contentPath}
                  token={token}
                  alt={item.originalName}
                  className="w-full h-full object-cover"
                />
              </div>
              <div className="p-3 space-y-1.5 text-xs flex-1 flex flex-col justify-between">
                <div>
                  <div className="font-medium text-slate-900 truncate" title={item.originalName}>
                    {item.originalName}
                  </div>
                  <div className="mt-1 text-slate-500 flex flex-wrap gap-x-2">
                    <span>原图 {formatBytes(item.fileSizeBytes)}</span>
                    {item.hasCompressedVariant && (
                      <span className="text-emerald-700">压缩 {formatBytes(item.compressedSizeBytes || 0)}</span>
                    )}
                  </div>
                  <div className="mt-0.5 text-[11px] text-slate-400">
                    {item.siteName || '工作空间'}
                    {item.folderName ? ` / ${item.folderName}` : ''} · {formatUtcTime(item.createTime)}
                  </div>
                </div>
                <div className="pt-2 border-t border-slate-100 flex items-center justify-between gap-1">
                  <button
                    type="button"
                    onClick={() => void handleViewReferences(item)}
                    className="text-blue-600 hover:underline cursor-pointer"
                  >
                    引用({item.referenceCount ?? 0})
                  </button>
                  <div className="flex items-center gap-2">
                    <button
                      type="button"
                      onClick={() => {
                        setCropTarget(item);
                        setCropX('0');
                        setCropY('0');
                        setCropW(String(Math.min(400, item.width || 400)));
                        setCropH(String(Math.min(300, item.height || 300)));
                      }}
                      className="text-slate-600 hover:text-slate-900 cursor-pointer"
                    >
                      裁剪
                    </button>
                    <button
                      type="button"
                      onClick={() => void handleDelete(item)}
                      className="text-rose-600 hover:text-rose-800 cursor-pointer"
                    >
                      删除
                    </button>
                  </div>
                </div>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
