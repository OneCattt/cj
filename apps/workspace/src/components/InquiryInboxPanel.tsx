import { FormEvent, useCallback, useEffect, useRef, useState } from 'react';
import {
  ApiError,
  apiRequest,
  formatUtcTime,
  SiteSummaryResponse,
  WorkspaceInquiryItem,
  WorkspaceInquiryPageResponse,
} from '@cj/shared';

interface InquiryInboxPanelProps {
  token: string;
  sites: SiteSummaryResponse[];
  fixedSiteId?: string | null;
  onAuthExpired: () => void;
}

const STATUS_LABELS: Record<string, { text: string; className: string }> = {
  NEW: { text: '未读', className: 'bg-blue-50 text-blue-700' },
  READ: { text: '已读', className: 'bg-slate-100 text-slate-600' },
  REPLIED: { text: '已跟进', className: 'bg-emerald-50 text-emerald-700' },
};

const PAGE_SIZE = 10;

export function InquiryInboxPanel({
  token,
  sites,
  fixedSiteId = null,
  onAuthExpired,
}: InquiryInboxPanelProps) {
  const [filterSiteId, setFilterSiteId] = useState<string>(fixedSiteId || '');
  const [filterFormKey, setFilterFormKey] = useState<string>('');
  const [filterStatus, setFilterStatus] = useState<string>('');
  const [onlyStarred, setOnlyStarred] = useState<boolean>(false);
  const [keywordInput, setKeywordInput] = useState('');
  const [appliedKeyword, setAppliedKeyword] = useState('');
  const [page, setPage] = useState(1);

  const [data, setData] = useState<WorkspaceInquiryPageResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [exporting, setExporting] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [selectedInquiry, setSelectedInquiry] = useState<WorkspaceInquiryItem | null>(null);
  const latestQueryRef = useRef(0);

  useEffect(() => {
    setFilterSiteId(fixedSiteId || '');
    setPage(1);
    setSelectedInquiry(null);
  }, [fixedSiteId]);

  const effectiveSiteId = fixedSiteId || filterSiteId;

  const buildFilterParams = useCallback(
    (includePaging: boolean) => {
      const params = new URLSearchParams();
      if (includePaging) {
        params.set('page', String(page));
        params.set('pageSize', String(PAGE_SIZE));
      }
      if (effectiveSiteId) params.set('siteId', effectiveSiteId);
      if (filterFormKey) params.set('formKey', filterFormKey);
      if (filterStatus) params.set('status', filterStatus);
      if (onlyStarred) params.set('starred', 'true');
      if (appliedKeyword) params.set('keyword', appliedKeyword);
      return params;
    },
    [page, effectiveSiteId, filterFormKey, filterStatus, onlyStarred, appliedKeyword]
  );

  const loadInquiries = useCallback(async () => {
    const seq = ++latestQueryRef.current;
    setLoading(true);
    setLoadError(null);
    try {
      const params = buildFilterParams(true);
      const res = await apiRequest<WorkspaceInquiryPageResponse>(
        `/api/workspace/inquiries?${params.toString()}`,
        { token }
      );
      if (seq !== latestQueryRef.current) return;
      setData(res.data);
      setSelectedInquiry((prev) => {
        if (!prev) return res.data.items[0] || null;
        return res.data.items.find((item) => item.id === prev.id) || res.data.items[0] || null;
      });
    } catch (err) {
      if (seq !== latestQueryRef.current) return;
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setLoadError(err instanceof Error ? err.message : '加载询盘失败');
    } finally {
      if (seq === latestQueryRef.current) {
        setLoading(false);
      }
    }
  }, [token, buildFilterParams, onAuthExpired]);

  useEffect(() => {
    void loadInquiries();
  }, [loadInquiries]);

  async function handleSelectInquiry(item: WorkspaceInquiryItem) {
    setSelectedInquiry(item);
    if (item.status !== 'NEW') return;
    try {
      const res = await apiRequest<WorkspaceInquiryItem>(`/api/workspace/inquiries/${item.id}/read`, {
        method: 'PATCH',
        token,
      });
      setSelectedInquiry(res.data);
      setData((prev) =>
        prev
          ? {
              ...prev,
              unreadCount: Math.max(0, (prev.unreadCount ?? 0) - 1),
              items: prev.items.map((row) => (row.id === res.data.id ? res.data : row)),
            }
          : prev
      );
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
      }
    }
  }

  async function handleToggleStar(item: WorkspaceInquiryItem) {
    const nextStarred = !item.starred;
    try {
      const res = await apiRequest<WorkspaceInquiryItem>(`/api/workspace/inquiries/${item.id}/star`, {
        method: 'PATCH',
        token,
        body: { starred: nextStarred },
      });
      if (selectedInquiry?.id === item.id) {
        setSelectedInquiry(res.data);
      }
      setData((prev) =>
        prev
          ? {
              ...prev,
              starredCount: Math.max(0, (prev.starredCount ?? 0) + (nextStarred ? 1 : -1)),
              items: prev.items.map((row) => (row.id === res.data.id ? res.data : row)),
            }
          : prev
      );
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
      } else {
        setLoadError(err instanceof Error ? err.message : '更新星标失败');
      }
    }
  }

  async function handleExportExcel() {
    setExporting(true);
    setLoadError(null);
    try {
      const params = buildFilterParams(false);
      const resp = await fetch(`/api/workspace/inquiries/export?${params.toString()}`, {
        headers: { Authorization: `Bearer ${token}` },
      });
      if (resp.status === 401) {
        onAuthExpired();
        return;
      }
      if (!resp.ok) {
        const json = (await resp.json().catch(() => null)) as { message?: string } | null;
        throw new Error(json?.message || `导出失败 (${resp.status})`);
      }
      const blob = await resp.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'inquiries-export.xlsx';
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
    } catch (err) {
      setLoadError(err instanceof Error ? err.message : '导出询盘失败');
    } finally {
      setExporting(false);
    }
  }

  function handleSearchSubmit(e: FormEvent) {
    e.preventDefault();
    setPage(1);
    setAppliedKeyword(keywordInput.trim());
  }

  const total = data?.total ?? 0;
  const unreadCount = data?.unreadCount ?? 0;
  const starredCount = data?.starredCount ?? 0;
  const availableForms = data?.availableForms || [];
  const totalPages = Math.max(1, Math.ceil(total / PAGE_SIZE));

  return (
    <div className="space-y-4">
      {/* 筛选与统计栏 */}
      <div className="rounded-xl bg-white border border-slate-200 p-4 space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-2.5">
            <h2 className="text-base font-semibold text-slate-900">
              {fixedSiteId ? '站点询盘' : '跨站询盘箱'}
            </h2>
            <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700">
              共 {total} 条
            </span>
            <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-medium text-blue-700">
              未读 {unreadCount}
            </span>
            <span className="rounded-full bg-amber-50 px-2.5 py-0.5 text-xs font-medium text-amber-800">
              ★ {starredCount}
            </span>
          </div>

          <div className="flex items-center gap-2">
            <button
              type="button"
              disabled={exporting}
              onClick={() => void handleExportExcel()}
              className="rounded-md border border-emerald-300 bg-emerald-50 px-3 py-1.5 text-xs font-medium text-emerald-800 hover:bg-emerald-100 disabled:opacity-50 cursor-pointer"
            >
              {exporting ? '导出中...' : '导出 Excel'}
            </button>
            <button
              type="button"
              onClick={() => void loadInquiries()}
              disabled={loading}
              className="rounded-md border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 cursor-pointer"
            >
              刷新
            </button>
          </div>
        </div>

        <form onSubmit={handleSearchSubmit} className="flex flex-wrap items-center gap-2">
          {!fixedSiteId && (
            <select
              aria-label="按站点筛选询盘"
              value={filterSiteId}
              onChange={(e) => {
                setFilterSiteId(e.target.value);
                setPage(1);
              }}
              className="rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs text-slate-800"
            >
              <option value="">全部站点</option>
              {sites.map((site) => (
                <option key={site.id} value={site.id}>
                  {site.name}
                </option>
              ))}
            </select>
          )}

          <select
            aria-label="按表单筛选询盘"
            value={filterFormKey}
            onChange={(e) => {
              setFilterFormKey(e.target.value);
              setPage(1);
            }}
            className="rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs text-slate-800"
          >
            <option value="">全部表单</option>
            {availableForms.map((f) => (
              <option key={f.formKey} value={f.formKey}>
                {f.formName}
              </option>
            ))}
          </select>

          <select
            aria-label="按已读状态筛选"
            value={filterStatus}
            onChange={(e) => {
              setFilterStatus(e.target.value);
              setPage(1);
            }}
            className="rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs text-slate-800"
          >
            <option value="">全部状态</option>
            <option value="NEW">仅看未读</option>
            <option value="READ">仅看已读</option>
          </select>

          <label className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs text-slate-700 cursor-pointer">
            <input
              type="checkbox"
              checked={onlyStarred}
              onChange={(e) => {
                setOnlyStarred(e.target.checked);
                setPage(1);
              }}
            />
            <span>仅看星标</span>
          </label>

          <input
            type="text"
            value={keywordInput}
            onChange={(e) => setKeywordInput(e.target.value)}
            placeholder="搜买家、产品或留言"
            className="w-44 rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs focus:border-blue-500 focus:outline-none"
          />
          <button
            type="submit"
            className="rounded-md bg-slate-900 px-3 py-1.5 text-xs font-medium text-white hover:bg-slate-800 cursor-pointer"
          >
            筛选
          </button>
        </form>
      </div>

      {loadError && (
        <div className="rounded-lg bg-red-50 border border-red-200 px-4 py-3 text-sm text-red-700">
          {loadError}
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
        {/* 左侧询盘列表 */}
        <div className="lg:col-span-5 rounded-xl bg-white border border-slate-200 overflow-hidden">
          {loading && !data ? (
            <div className="py-14 text-center text-sm text-slate-500">加载询盘收件箱...</div>
          ) : !data || data.items.length === 0 ? (
            <div className="py-14 px-4 text-center text-sm text-slate-500">暂无匹配询盘</div>
          ) : (
            <>
              <ul className="divide-y divide-slate-100">
                {data.items.map((item) => {
                  const isSelected = selectedInquiry?.id === item.id;
                  const statusMeta = STATUS_LABELS[item.status] || {
                    text: item.status,
                    className: 'bg-slate-100 text-slate-600',
                  };
                  return (
                    <li key={item.id} className={isSelected ? 'bg-blue-50/80' : 'hover:bg-slate-50'}>
                      <div className="flex items-start">
                        <button
                          type="button"
                          onClick={() => void handleSelectInquiry(item)}
                          className="flex-1 min-w-0 text-left px-4 py-3.5 cursor-pointer"
                        >
                          <div className="flex items-center justify-between gap-2">
                            <span className="text-sm font-semibold text-slate-900 truncate">
                              {item.buyerName}
                            </span>
                            <span className={`shrink-0 rounded-full px-2 py-0.5 text-[11px] font-medium ${statusMeta.className}`}>
                              {statusMeta.text}
                            </span>
                          </div>
                          <div className="mt-1 text-xs text-slate-500 truncate">{item.buyerEmail}</div>
                          <div className="mt-1.5 flex flex-wrap items-center gap-1.5 text-xs">
                            {item.formName && (
                              <span className="rounded bg-indigo-50 px-1.5 py-0.5 text-indigo-700">
                                {item.formName}
                              </span>
                            )}
                            {item.productName && (
                              <span className="rounded bg-slate-100 px-1.5 py-0.5 text-slate-700 truncate max-w-full">
                                {item.productName}
                                {item.productModelNo ? ` · ${item.productModelNo}` : ''}
                              </span>
                            )}
                            {!fixedSiteId && (
                              <span className="text-slate-400 truncate">{item.siteName}</span>
                            )}
                          </div>
                          <div className="mt-1.5 text-xs text-slate-600 line-clamp-2">{item.message}</div>
                          <div className="mt-1.5 text-[11px] text-slate-400">{formatUtcTime(item.createTime)}</div>
                        </button>
                        <button
                          type="button"
                          title={item.starred ? '取消星标' : '加星标'}
                          onClick={() => void handleToggleStar(item)}
                          className={`p-3 text-base cursor-pointer ${
                            item.starred ? 'text-amber-500' : 'text-slate-300 hover:text-amber-400'
                          }`}
                        >
                          {item.starred ? '★' : '☆'}
                        </button>
                      </div>
                    </li>
                  );
                })}
              </ul>

              {totalPages > 1 && (
                <div className="px-4 py-3 border-t border-slate-200 flex items-center justify-between text-xs text-slate-600">
                  <span>
                    第 {page} / {totalPages} 页
                  </span>
                  <div className="flex items-center gap-2">
                    <button
                      type="button"
                      disabled={page <= 1}
                      onClick={() => setPage((p) => Math.max(1, p - 1))}
                      className="rounded border border-slate-300 px-2.5 py-1 disabled:opacity-40 hover:bg-slate-50 cursor-pointer"
                    >
                      上一页
                    </button>
                    <button
                      type="button"
                      disabled={page >= totalPages}
                      onClick={() => setPage((p) => Math.min(totalPages, p + 1))}
                      className="rounded border border-slate-300 px-2.5 py-1 disabled:opacity-40 hover:bg-slate-50 cursor-pointer"
                    >
                      下一页
                    </button>
                  </div>
                </div>
              )}
            </>
          )}
        </div>

        {/* 右侧询盘详情核对面板 */}
        <div className="lg:col-span-7 rounded-xl bg-white border border-slate-200 p-6">
          {!selectedInquiry ? (
            <div className="py-16 text-center text-sm text-slate-400">选择一条询盘查看详情</div>
          ) : (
            <div className="space-y-5">
              <div className="flex flex-wrap items-start justify-between gap-3 border-b border-slate-200 pb-4">
                <div>
                  <div className="flex items-center gap-2">
                    <h3 className="text-lg font-semibold text-slate-900">{selectedInquiry.buyerName}</h3>
                    <button
                      type="button"
                      onClick={() => void handleToggleStar(selectedInquiry)}
                      className={`text-lg cursor-pointer ${
                        selectedInquiry.starred ? 'text-amber-500' : 'text-slate-300 hover:text-amber-400'
                      }`}
                    >
                      {selectedInquiry.starred ? '★' : '☆'}
                    </button>
                    <span className="text-xs text-slate-400 font-mono">#{selectedInquiry.id}</span>
                  </div>
                  <div className="mt-1 text-sm text-blue-600">{selectedInquiry.buyerEmail}</div>
                </div>
                <div className="text-xs text-slate-500 text-right">
                  <div>
                    {selectedInquiry.siteName} · {selectedInquiry.formName || selectedInquiry.formKey}
                  </div>
                  <div className="mt-0.5">{formatUtcTime(selectedInquiry.createTime)}</div>
                </div>
              </div>

              {/* 原产品快照 */}
              <div className="rounded-lg bg-slate-50 border border-slate-200 p-4 space-y-1.5">
                <div className="text-xs font-semibold text-slate-500">咨询产品（提交时快照）</div>
                {selectedInquiry.productName ? (
                  <div className="text-sm text-slate-900 font-medium flex flex-wrap items-center gap-2">
                    <span>{selectedInquiry.productName}</span>
                    {selectedInquiry.productModelNo && (
                      <code className="rounded bg-white border border-slate-200 px-1.5 py-0.5 text-xs text-slate-700">
                        {selectedInquiry.productModelNo}
                      </code>
                    )}
                    {selectedInquiry.productVersionNo > 0 && (
                      <span className="rounded-full bg-blue-50 px-2 py-0.5 text-xs text-blue-700">
                        v{selectedInquiry.productVersionNo}
                      </span>
                    )}
                  </div>
                ) : (
                  <div className="text-sm text-slate-500">无关联产品（联系表单直接提交）</div>
                )}
              </div>

              {/* 自定义表单字段快照（Issue #16：更改表单后仍按提交时原字段展示） */}
              {selectedInquiry.customFields && selectedInquiry.customFields.length > 0 && (
                <div className="rounded-lg border border-indigo-200 bg-indigo-50/40 p-4 space-y-2">
                  <div className="text-xs font-semibold text-indigo-800">
                    表单自定义字段（提交时快照{selectedInquiry.formVersionNo ? ` · v${selectedInquiry.formVersionNo}` : ''}）
                  </div>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-2 text-xs">
                    {selectedInquiry.customFields.map((cf, idx) => (
                      <div key={`${cf.key}-${idx}`} className="rounded bg-white border border-indigo-100 px-3 py-2">
                        <div className="text-slate-500">{cf.label}</div>
                        <div className="mt-0.5 font-medium text-slate-900 break-words">{cf.value || '-'}</div>
                      </div>
                    ))}
                  </div>
                </div>
              )}

              {/* 买家补充信息与留言 */}
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 text-xs">
                <div className="rounded-lg border border-slate-200 p-3">
                  <div className="text-slate-400">公司</div>
                  <div className="mt-1 text-slate-800 font-medium">{selectedInquiry.buyerCompany || '-'}</div>
                </div>
                <div className="rounded-lg border border-slate-200 p-3">
                  <div className="text-slate-400">电话 / WhatsApp</div>
                  <div className="mt-1 text-slate-800 font-medium">{selectedInquiry.buyerPhone || '-'}</div>
                </div>
                <div className="rounded-lg border border-slate-200 p-3">
                  <div className="text-slate-400">采购数量</div>
                  <div className="mt-1 text-slate-800 font-medium">{selectedInquiry.quantity || '-'}</div>
                </div>
              </div>

              <div>
                <div className="text-xs font-semibold text-slate-500 mb-2">买家留言</div>
                <div className="rounded-lg border border-slate-200 bg-white p-4 text-sm text-slate-800 leading-relaxed whitespace-pre-wrap break-words">
                  {selectedInquiry.message}
                </div>
              </div>

              {/* 来源信息核对 */}
              <div className="rounded-lg border border-slate-200 p-4 space-y-2 text-xs">
                <div className="font-semibold text-slate-500">来源核对</div>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2 text-slate-700">
                  <div>
                    <span className="text-slate-400">访问域名：</span>
                    <code className="text-slate-800">{selectedInquiry.siteHost}</code>
                  </div>
                  <div>
                    <span className="text-slate-400">站内路径：</span>
                    <code className="text-slate-800">{selectedInquiry.sourcePath || '-'}</code>
                  </div>
                  <div className="sm:col-span-2 break-all">
                    <span className="text-slate-400">来源页面：</span>
                    <span>{selectedInquiry.sourcePageUrl || '-'}</span>
                  </div>
                  <div>
                    <span className="text-slate-400">UTM 标记：</span>
                    <span>
                      {[selectedInquiry.utmSource, selectedInquiry.utmMedium, selectedInquiry.utmCampaign]
                        .filter(Boolean)
                        .join(' / ') || '-'}
                    </span>
                  </div>
                  <div className="break-all">
                    <span className="text-slate-400">Referrer：</span>
                    <span>{selectedInquiry.referrerUrl || '-'}</span>
                  </div>
                </div>
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
