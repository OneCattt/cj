import { useCallback, useEffect, useState } from 'react';
import {
  ApiError,
  apiRequest,
  formatUtcTime,
  SitePublishCheckResponse,
  SiteReleaseResponse,
  SiteSharedBlockResponse,
} from '@cj/shared';

interface SiteReleaseAndSharedPanelProps {
  token: string;
  siteId: string;
  onAuthExpired: () => void;
  onSiteChanged: () => Promise<boolean>;
}

export function SiteReleaseAndSharedPanel({
  token,
  siteId,
  onAuthExpired,
  onSiteChanged,
}: SiteReleaseAndSharedPanelProps) {
  const [check, setCheck] = useState<SitePublishCheckResponse | null>(null);
  const [releases, setReleases] = useState<SiteReleaseResponse[]>([]);
  const [sharedBlocks, setSharedBlocks] = useState<SiteSharedBlockResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  // 整站发布确认面板状态（#28）
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [releaseNote, setReleaseNote] = useState('');
  const [publishingAll, setPublishingAll] = useState(false);
  const [rollingBackNo, setRollingBackNo] = useState<number | null>(null);

  // 公共区块编辑状态（#31）
  const [headerDraft, setHeaderDraft] = useState({ brandLabel: '', announcement: '', ctaText: '', ctaHref: '/contact' });
  const [footerDraft, setFooterDraft] = useState({ footerNote: '' });
  const [sharedBusySlot, setSharedBusySlot] = useState<string | null>(null);

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const [checkRes, relRes, sharedRes] = await Promise.all([
        apiRequest<SitePublishCheckResponse>(`/api/workspace/sites/${siteId}/publish-check`, { token }),
        apiRequest<SiteReleaseResponse[]>(`/api/workspace/sites/${siteId}/releases`, { token }),
        apiRequest<SiteSharedBlockResponse[]>(`/api/workspace/sites/${siteId}/shared-blocks`, { token }),
      ]);
      setCheck(checkRes.data);
      setReleases(relRes.data);
      setSharedBlocks(sharedRes.data);

      const headerBlock = sharedRes.data.find((b) => b.slotKey === 'header');
      if (headerBlock) {
        try {
          const parsed = JSON.parse(headerBlock.draftConfigJson) as Record<string, string>;
          setHeaderDraft({
            brandLabel: parsed.brandLabel || '',
            announcement: parsed.announcement || '',
            ctaText: parsed.ctaText || '',
            ctaHref: parsed.ctaHref || '/contact',
          });
        } catch {
          // ignore
        }
      }
      const footerBlock = sharedRes.data.find((b) => b.slotKey === 'footer');
      if (footerBlock) {
        try {
          const parsed = JSON.parse(footerBlock.draftConfigJson) as Record<string, string>;
          setFooterDraft({ footerNote: parsed.footerNote || '' });
        } catch {
          // ignore
        }
      }
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '加载发布与公共区块失败' });
    } finally {
      setLoading(false);
    }
  }, [token, siteId, onAuthExpired]);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  async function handleConfirmPublishAll() {
    setPublishingAll(true);
    setFeedback(null);
    try {
      const res = await apiRequest<SiteReleaseResponse>(`/api/workspace/sites/${siteId}/publish-all`, {
        method: 'POST',
        token,
        body: { releaseNote: releaseNote.trim(), includeDependencies: true },
      });
      setConfirmOpen(false);
      setReleaseNote('');
      await Promise.all([loadAll(), onSiteChanged()]);
      setFeedback({
        type: 'success',
        text: `整站发布成功（版本 #${res.data.releaseNo}：${res.data.publishedPageCount} 页、${res.data.publishedProductCount} 产品、${res.data.publishedArticleCount} 文章）`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '整站发布失败，线上版本保持不变' });
    } finally {
      setPublishingAll(false);
    }
  }

  async function handleRollbackSite(releaseNo: number) {
    setRollingBackNo(releaseNo);
    setFeedback(null);
    try {
      await apiRequest<SiteReleaseResponse>(`/api/workspace/sites/${siteId}/releases/${releaseNo}/rollback`, {
        method: 'POST',
        token,
      });
      await Promise.all([loadAll(), onSiteChanged()]);
      setFeedback({
        type: 'success',
        text: `整站已回退至版本 #${releaseNo}（询盘、积分与账号未受影响）`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '整站回退失败' });
    } finally {
      setRollingBackNo(null);
    }
  }

  async function handleSaveAndPublishShared(slotKey: 'header' | 'footer', publishNow: boolean) {
    setSharedBusySlot(slotKey);
    setFeedback(null);
    try {
      const name = slotKey === 'header' ? '全站页眉' : '全站页脚';
      const draftConfigJson = JSON.stringify(slotKey === 'header' ? headerDraft : footerDraft);
      await apiRequest(`/api/workspace/sites/${siteId}/shared-blocks/${slotKey}`, {
        method: 'PUT',
        token,
        body: { name, draftConfigJson },
      });
      if (publishNow) {
        await apiRequest(`/api/workspace/sites/${siteId}/shared-blocks/${slotKey}/publish`, {
          method: 'POST',
          token,
        });
      }
      await loadAll();
      setFeedback({
        type: 'success',
        text: publishNow ? `${name}已发布并同步到所有跟随页面` : `${name}草稿已保存`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '保存公共区块失败' });
    } finally {
      setSharedBusySlot(null);
    }
  }

  if (loading) {
    return (
      <div className="rounded-xl bg-white border border-slate-200 p-10 text-center text-sm text-slate-500">
        加载整站发布与公共区块...
      </div>
    );
  }

  const headerMeta = sharedBlocks.find((b) => b.slotKey === 'header');
  const footerMeta = sharedBlocks.find((b) => b.slotKey === 'footer');

  return (
    <div className="space-y-6">
      {feedback && (
        <div
          className={`rounded-lg px-4 py-3 text-sm border flex items-center justify-between ${
            feedback.type === 'success'
              ? 'bg-emerald-50 border-emerald-200 text-emerald-800'
              : 'bg-red-50 border-red-200 text-red-700'
          }`}
        >
          <span>{feedback.text}</span>
          <button type="button" onClick={() => setFeedback(null)} className="text-xs opacity-70 hover:opacity-100 cursor-pointer">
            关闭
          </button>
        </div>
      )}

      {/* 1. 整站发布前检查与联合发布（#28） */}
      <div className="rounded-xl bg-white border border-slate-200 p-5 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-base font-semibold text-slate-900">整站发布与依赖检查</h2>
            <div className="text-xs text-slate-500 mt-0.5">
              待发布变更：{check?.totalPendingCount ?? 0} 项 · 未上线依赖：{check?.unpublishedDependencies.length ?? 0} 项
            </div>
          </div>
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => void loadAll()}
              className="rounded-md border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 cursor-pointer"
            >
              重新检查
            </button>
            <button
              type="button"
              onClick={() => setConfirmOpen(true)}
              className="rounded-md bg-blue-600 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-blue-700 cursor-pointer"
            >
              整站发布
            </button>
          </div>
        </div>

        {check && check.unpublishedDependencies.length > 0 && (
          <div className="rounded-lg bg-amber-50 border border-amber-200 p-3.5 space-y-1.5">
            <div className="text-xs font-semibold text-amber-900">
              检测到 {check.unpublishedDependencies.length} 项未上线依赖（确认联合发布将一并上线）
            </div>
            {check.unpublishedDependencies.map((dep, idx) => (
              <div key={`${dep.entityType}-${dep.entityId}-${idx}`} className="text-xs text-amber-800 flex items-center justify-between gap-2">
                <span>
                  [{dep.entityType}] {dep.title}（页面 {dep.referencedByPagePath}）
                </span>
                <span className="text-amber-700">{dep.reason}</span>
              </div>
            ))}
          </div>
        )}

        {confirmOpen && (
          <div className="rounded-lg border border-blue-200 bg-blue-50/60 p-4 space-y-3">
            <div className="text-sm font-semibold text-slate-900">确认整站联合发布</div>
            <input
              type="text"
              value={releaseNote}
              onChange={(e) => setReleaseNote(e.target.value)}
              placeholder="本次发布备注（可选）"
              className="w-full rounded-md border border-slate-300 bg-white px-3 py-1.5 text-sm"
            />
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={publishingAll}
                onClick={() => void handleConfirmPublishAll()}
                className="rounded-md bg-blue-600 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
              >
                {publishingAll ? '发布中...' : '确认一起发布'}
              </button>
              <button
                type="button"
                onClick={() => setConfirmOpen(false)}
                className="rounded-md border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 cursor-pointer"
              >
                取消（无变化）
              </button>
            </div>
          </div>
        )}
      </div>

      {/* 2. 整站历史快照与回退（#29） */}
      <div className="rounded-xl bg-white border border-slate-200 overflow-hidden">
        <div className="px-5 py-3.5 border-b border-slate-200">
          <h2 className="text-base font-semibold text-slate-900">整站发布历史与回退（{releases.length}）</h2>
        </div>
        <div className="overflow-x-auto">
          <table className="min-w-full divide-y divide-slate-200 text-sm">
            <thead className="bg-slate-50 text-left text-xs font-medium text-slate-500">
              <tr>
                <th className="px-5 py-2.5">版本</th>
                <th className="px-5 py-2.5">备注</th>
                <th className="px-5 py-2.5">快照内容</th>
                <th className="px-5 py-2.5">发布时间</th>
                <th className="px-5 py-2.5 text-right">操作</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200">
              {releases.length === 0 ? (
                <tr>
                  <td colSpan={5} className="px-5 py-6 text-center text-xs text-slate-400">
                    暂无整站发布快照
                  </td>
                </tr>
              ) : (
                releases.map((rel) => (
                  <tr key={rel.id}>
                    <td className="px-5 py-3 font-mono text-xs font-semibold text-slate-900">#{rel.releaseNo}</td>
                    <td className="px-5 py-3 text-slate-700">{rel.releaseNote || '-'}</td>
                    <td className="px-5 py-3 text-xs text-slate-600">
                      {rel.publishedPageCount} 页 / {rel.publishedProductCount} 产品 / {rel.publishedArticleCount} 文章
                    </td>
                    <td className="px-5 py-3 text-xs text-slate-500">{formatUtcTime(rel.createTime)}</td>
                    <td className="px-5 py-3 text-right">
                      <button
                        type="button"
                        disabled={rollingBackNo === rel.releaseNo}
                        onClick={() => void handleRollbackSite(rel.releaseNo)}
                        className="rounded border border-amber-300 px-2.5 py-1 text-xs font-medium text-amber-800 hover:bg-amber-50 disabled:opacity-50 cursor-pointer"
                      >
                        {rollingBackNo === rel.releaseNo ? '回退中...' : '回退到此版'}
                      </button>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* 3. 全站公共区块：页眉与页脚（#31） */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
        <div className="rounded-xl bg-white border border-slate-200 p-5 space-y-3">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-900">全站公共页眉</h3>
            <span className="text-xs text-slate-500">
              {headerMeta?.publishStatus === 'PUBLISHED' ? `已发布 v${headerMeta.publishedVersionNo}` : '草稿未发布'}
            </span>
          </div>
          <div className="space-y-2.5 text-xs">
            <div>
              <label className="block text-slate-600 mb-1">品牌显示名</label>
              <input
                type="text"
                value={headerDraft.brandLabel}
                onChange={(e) => setHeaderDraft((p) => ({ ...p, brandLabel: e.target.value }))}
                className="w-full rounded-md border border-slate-300 px-2.5 py-1.5 text-sm"
              />
            </div>
            <div>
              <label className="block text-slate-600 mb-1">顶部公告条（留空隐藏）</label>
              <input
                type="text"
                value={headerDraft.announcement}
                onChange={(e) => setHeaderDraft((p) => ({ ...p, announcement: e.target.value }))}
                placeholder="例如：ISO 9001 Certified Factory · Free Sample Available"
                className="w-full rounded-md border border-slate-300 px-2.5 py-1.5 text-sm"
              />
            </div>
            <div className="grid grid-cols-2 gap-2">
              <div>
                <label className="block text-slate-600 mb-1">右侧按钮文案</label>
                <input
                  type="text"
                  value={headerDraft.ctaText}
                  onChange={(e) => setHeaderDraft((p) => ({ ...p, ctaText: e.target.value }))}
                  className="w-full rounded-md border border-slate-300 px-2.5 py-1.5 text-sm"
                />
              </div>
              <div>
                <label className="block text-slate-600 mb-1">按钮链接</label>
                <input
                  type="text"
                  value={headerDraft.ctaHref}
                  onChange={(e) => setHeaderDraft((p) => ({ ...p, ctaHref: e.target.value }))}
                  className="w-full rounded-md border border-slate-300 px-2.5 py-1.5 text-sm font-mono"
                />
              </div>
            </div>
            <div className="flex gap-2 pt-1">
              <button
                type="button"
                disabled={sharedBusySlot === 'header'}
                onClick={() => void handleSaveAndPublishShared('header', false)}
                className="rounded border border-slate-300 px-3 py-1.5 font-medium text-slate-700 hover:bg-slate-50 cursor-pointer"
              >
                保存草稿
              </button>
              <button
                type="button"
                disabled={sharedBusySlot === 'header'}
                onClick={() => void handleSaveAndPublishShared('header', true)}
                className="rounded bg-blue-600 px-3 py-1.5 font-medium text-white hover:bg-blue-700 cursor-pointer"
              >
                发布并同步全站
              </button>
            </div>
          </div>
        </div>

        <div className="rounded-xl bg-white border border-slate-200 p-5 space-y-3">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-900">全站公共页脚</h3>
            <span className="text-xs text-slate-500">
              {footerMeta?.publishStatus === 'PUBLISHED' ? `已发布 v${footerMeta.publishedVersionNo}` : '草稿未发布'}
            </span>
          </div>
          <div className="space-y-2.5 text-xs">
            <div>
              <label className="block text-slate-600 mb-1">页脚版权与说明</label>
              <input
                type="text"
                value={footerDraft.footerNote}
                onChange={(e) => setFooterDraft({ footerNote: e.target.value })}
                className="w-full rounded-md border border-slate-300 px-2.5 py-1.5 text-sm"
              />
            </div>
            <div className="flex gap-2 pt-1">
              <button
                type="button"
                disabled={sharedBusySlot === 'footer'}
                onClick={() => void handleSaveAndPublishShared('footer', false)}
                className="rounded border border-slate-300 px-3 py-1.5 font-medium text-slate-700 hover:bg-slate-50 cursor-pointer"
              >
                保存草稿
              </button>
              <button
                type="button"
                disabled={sharedBusySlot === 'footer'}
                onClick={() => void handleSaveAndPublishShared('footer', true)}
                className="rounded bg-blue-600 px-3 py-1.5 font-medium text-white hover:bg-blue-700 cursor-pointer"
              >
                发布并同步全站
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
