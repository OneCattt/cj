import { useCallback, useEffect, useState } from 'react';
import {
  ApiError,
  apiRequest,
  formatUtcTime,
  PageTranslationItem,
  PageTranslationOverviewResponse,
  PageTranslationTaskItem,
  SiteLanguageConfigResponse,
  SitePageSummary,
} from '@cj/shared';

interface SiteMultilingualPanelProps {
  token: string;
  siteId: string;
  pages: SitePageSummary[];
  onAuthExpired: () => void;
  onSiteChanged: () => Promise<boolean>;
}

export function SiteMultilingualPanel({
  token,
  siteId,
  pages,
  onAuthExpired,
  onSiteChanged,
}: SiteMultilingualPanelProps) {
  const [langConfig, setLangConfig] = useState<SiteLanguageConfigResponse | null>(null);
  const [selectedLangs, setSelectedLangs] = useState<string[]>(['en']);
  const [savingLangs, setSavingLangs] = useState(false);

  const [selectedPageId, setSelectedPageId] = useState<string>(pages[0]?.id || '');
  const [overview, setOverview] = useState<PageTranslationOverviewResponse | null>(null);
  const [busy, setBusy] = useState(false);
  const [editingTrans, setEditingTrans] = useState<PageTranslationItem | null>(null);
  const [editTitle, setEditTitle] = useState('');
  const [editBlocksJson, setEditBlocksJson] = useState('');
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  const loadLangConfig = useCallback(async () => {
    try {
      const res = await apiRequest<SiteLanguageConfigResponse>(`/api/workspace/sites/${siteId}/languages`, { token });
      setLangConfig(res.data);
      setSelectedLangs(res.data.enabledLanguages.map((l) => l.langCode));
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) onAuthExpired();
    }
  }, [token, siteId, onAuthExpired]);

  const loadOverview = useCallback(
    async (pageId: string) => {
      if (!pageId) return;
      try {
        const res = await apiRequest<PageTranslationOverviewResponse>(
          `/api/workspace/sites/${siteId}/pages/${pageId}/translations`,
          { token }
        );
        setOverview(res.data);
      } catch (err) {
        if (err instanceof ApiError && err.status === 401) onAuthExpired();
      }
    },
    [token, siteId, onAuthExpired]
  );

  useEffect(() => {
    void loadLangConfig();
  }, [loadLangConfig]);

  useEffect(() => {
    if (!selectedPageId && pages[0]?.id) {
      setSelectedPageId(pages[0].id);
    }
  }, [pages, selectedPageId]);

  useEffect(() => {
    if (selectedPageId) {
      void loadOverview(selectedPageId);
    }
  }, [selectedPageId, loadOverview]);

  async function handleSaveLanguages() {
    setSavingLangs(true);
    setFeedback(null);
    try {
      const res = await apiRequest<SiteLanguageConfigResponse>(`/api/workspace/sites/${siteId}/languages`, {
        method: 'PUT',
        token,
        body: { langCodes: selectedLangs },
      });
      setLangConfig(res.data);
      setSelectedLangs(res.data.enabledLanguages.map((l) => l.langCode));
      if (selectedPageId) await loadOverview(selectedPageId);
      setFeedback({ type: 'success', text: `已保存站点语言（当前 ${res.data.enabledLanguages.length} / ${res.data.maxLanguagesPerSite} 种）` });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '保存语言配置失败' });
    } finally {
      setSavingLangs(false);
    }
  }

  async function handlePublishAndTranslate() {
    if (!selectedPageId) return;
    setBusy(true);
    setFeedback(null);
    try {
      const res = await apiRequest<PageTranslationTaskItem>(
        `/api/workspace/sites/${siteId}/pages/${selectedPageId}/publish-with-translation`,
        {
          method: 'POST',
          token,
          body: { requestKey: `pubtrans_${selectedPageId}_${Date.now()}` },
        }
      );
      await loadOverview(selectedPageId);
      await onSiteChanged();
      setFeedback({
        type: res.data.status === 'COMPLETED' ? 'success' : 'error',
        text:
          res.data.status === 'SKIPPED_INSUFFICIENT_CREDITS'
            ? res.data.errorMessage
            : `源语言已发布；翻译成功 ${res.data.succeededLanguages.length} 语（结算 ${res.data.settledCredits} 分），失败 ${res.data.failedLanguages.length} 语（释放 ${res.data.releasedCredits} 分）`,
      });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '发布并翻译失败' });
    } finally {
      setBusy(false);
    }
  }

  async function handleRetryFailed() {
    if (!selectedPageId || !overview) return;
    setBusy(true);
    setFeedback(null);
    try {
      const res = await apiRequest<PageTranslationTaskItem>(
        `/api/workspace/sites/${siteId}/pages/${selectedPageId}/translations/retry`,
        {
          method: 'POST',
          token,
          body: {
            expectedSourceVersionNo: overview.publishedVersionNo,
            requestKey: `retry_${selectedPageId}_${Date.now()}`,
          },
        }
      );
      await loadOverview(selectedPageId);
      await onSiteChanged();
      setFeedback({
        type: 'success',
        text: `失败语言重试完成：成功 ${res.data.succeededLanguages.join(', ') || '无'}，结算 ${res.data.settledCredits} 分`,
      });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '重试失败' });
    } finally {
      setBusy(false);
    }
  }

  async function handleSaveManualEdit() {
    if (!selectedPageId || !editingTrans) return;
    setBusy(true);
    setFeedback(null);
    try {
      await apiRequest(
        `/api/workspace/sites/${siteId}/pages/${selectedPageId}/translations/${editingTrans.langCode}`,
        {
          method: 'PUT',
          token,
          body: { translatedTitle: editTitle, translatedBlocksJson: editBlocksJson },
        }
      );
      setEditingTrans(null);
      await loadOverview(selectedPageId);
      setFeedback({ type: 'success', text: `已保存 ${editingTrans.langCode.toUpperCase()} 人工校订译文` });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '保存校订失败' });
    } finally {
      setBusy(false);
    }
  }

  const hasFailed = Boolean(overview?.translations.some((t) => t.status === 'FAILED'));

  return (
    <div className="space-y-6">
      {feedback && (
        <div
          className={`rounded-lg px-4 py-3 text-xs border ${
            feedback.type === 'success'
              ? 'bg-emerald-50 border-emerald-200 text-emerald-800'
              : 'bg-red-50 border-red-200 text-red-700'
          }`}
        >
          {feedback.text}
        </div>
      )}

      {/* 站点语言管理（#60） */}
      <section className="rounded-xl bg-white border border-slate-200 p-6 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h2 className="text-base font-semibold text-slate-900">站点多语言配置</h2>
            {langConfig && (
              <div className="text-xs text-slate-500 mt-0.5">
                默认语言：<b>{langConfig.defaultLanguage.toUpperCase()}</b> · 上限：含默认语言最多{' '}
                <b>{langConfig.maxLanguagesPerSite}</b> 种（已选 {selectedLangs.length} 种）
              </div>
            )}
          </div>
          <button
            type="button"
            disabled={savingLangs}
            onClick={() => void handleSaveLanguages()}
            className="rounded bg-blue-600 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
          >
            {savingLangs ? '保存中...' : '保存启用语言'}
          </button>
        </div>

        <div className="flex flex-wrap gap-2 text-xs">
          {(langConfig?.supportedCatalog || []).map((item) => {
            const isDef = item.langCode === langConfig?.defaultLanguage;
            const checked = selectedLangs.includes(item.langCode);
            return (
              <label
                key={item.langCode}
                className={`inline-flex items-center gap-1.5 rounded-lg border px-3 py-1.5 cursor-pointer ${
                  checked ? 'border-blue-600 bg-blue-50 text-blue-900' : 'border-slate-200 bg-white text-slate-700'
                }`}
              >
                <input
                  type="checkbox"
                  disabled={isDef}
                  checked={checked}
                  onChange={(e) => {
                    if (isDef) return;
                    setSelectedLangs((prev) =>
                      e.target.checked ? [...prev, item.langCode] : prev.filter((c) => c !== item.langCode)
                    );
                  }}
                />
                <span>{item.langName}</span>
                {isDef && <span className="text-[10px] text-blue-700 font-semibold">默认</span>}
              </label>
            );
          })}
        </div>
      </section>

      {/* 发布时增量翻译与人工校订（#61、#62） */}
      <section className="rounded-xl bg-white border border-slate-200 p-6 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2 text-xs">
            <span className="font-semibold text-sm text-slate-900">页面增量翻译与校订</span>
            <select
              value={selectedPageId}
              onChange={(e) => setSelectedPageId(e.target.value)}
              className="rounded border border-slate-300 bg-white px-2.5 py-1.5"
            >
              {pages.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.title} ({p.path})
                </option>
              ))}
            </select>
          </div>
          <div className="flex flex-wrap gap-2 text-xs">
            {hasFailed && (
              <button
                type="button"
                disabled={busy}
                onClick={() => void handleRetryFailed()}
                className="rounded border border-amber-300 bg-amber-50 px-3 py-1.5 font-medium text-amber-900 hover:bg-amber-100 cursor-pointer"
              >
                仅重试失败语言
              </button>
            )}
            <button
              type="button"
              disabled={busy || !selectedPageId}
              onClick={() => void handlePublishAndTranslate()}
              className="rounded bg-blue-600 px-3.5 py-1.5 font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
            >
              {busy ? '处理中...' : '发布源语言并增量翻译'}
            </button>
          </div>
        </div>

        {overview && (
          <div className="rounded-lg bg-slate-50 border border-slate-200 p-3 flex flex-wrap gap-5 text-xs text-slate-700">
            <span>源文发布版本：<b>v{overview.publishedVersionNo}</b></span>
            <span>预计字词数：<b>{overview.estimatedWordCount}</b></span>
            <span>目标语言：<b>{overview.targetLanguages.length} 种</b>（{overview.targetLanguages.join(', ') || '无'}）</span>
            <span>预估积分：<b>{overview.totalEstimatedCredits}</b>（单语 {overview.creditsPerLanguage} 分）</span>
            <span>可用积分：<b>{overview.availableCredits}</b></span>
          </div>
        )}

        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead>
              <tr className="border-b border-slate-200 text-slate-500">
                <th className="py-2 pr-3">语言</th>
                <th className="py-2 pr-3">状态</th>
                <th className="py-2 pr-3">译文标题</th>
                <th className="py-2 pr-3">对应源版本</th>
                <th className="py-2 pr-3">校订标记</th>
                <th className="py-2">操作</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {(overview?.translations || []).map((tr) => (
                <tr key={tr.id}>
                  <td className="py-2 pr-3 font-semibold uppercase">{tr.langCode}</td>
                  <td className="py-2 pr-3">
                    <span
                      className={`rounded-full px-2 py-0.5 text-[11px] font-medium ${
                        tr.status === 'PUBLISHED' ? 'bg-emerald-50 text-emerald-700' : 'bg-rose-50 text-rose-700'
                      }`}
                    >
                      {tr.status}
                    </span>
                  </td>
                  <td className="py-2 pr-3 text-slate-800">{tr.translatedTitle || '-'}</td>
                  <td className="py-2 pr-3 font-mono">v{tr.sourceVersionNo}</td>
                  <td className="py-2 pr-3">
                    {tr.needsManualReview ? (
                      <span className="rounded bg-amber-100 px-2 py-0.5 text-amber-900 font-medium">源文变更，待人工复核</span>
                    ) : tr.manuallyEdited ? (
                      <span className="text-blue-700 font-medium">已人工校订</span>
                    ) : (
                      <span className="text-slate-400">自动译文</span>
                    )}
                  </td>
                  <td className="py-2">
                    <button
                      type="button"
                      onClick={() => {
                        setEditingTrans(tr);
                        setEditTitle(tr.translatedTitle || '');
                        setEditBlocksJson(tr.translatedBlocksJson || '[]');
                      }}
                      className="rounded border border-slate-300 px-2.5 py-1 text-slate-700 hover:bg-slate-50 cursor-pointer"
                    >
                      人工校订
                    </button>
                  </td>
                </tr>
              ))}
              {(!overview || overview.translations.length === 0) && (
                <tr>
                  <td colSpan={6} className="py-6 text-center text-slate-400">
                    暂无目标语言译文（首次缺译访问将自动回退展示默认语言）
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>

        {editingTrans && (
          <div className="rounded-lg border border-blue-200 bg-blue-50/40 p-4 space-y-3 text-xs">
            <div className="font-semibold text-slate-900">人工校订：{editingTrans.langCode.toUpperCase()}</div>
            <input
              type="text"
              value={editTitle}
              onChange={(e) => setEditTitle(e.target.value)}
              className="w-full rounded border border-slate-300 bg-white px-2.5 py-1.5"
              placeholder="译文页面标题"
            />
            <textarea
              rows={5}
              value={editBlocksJson}
              onChange={(e) => setEditBlocksJson(e.target.value)}
              className="w-full rounded border border-slate-300 bg-white px-2.5 py-1.5 font-mono text-[11px]"
            />
            <div className="flex gap-2">
              <button
                type="button"
                disabled={busy}
                onClick={() => void handleSaveManualEdit()}
                className="rounded bg-blue-600 px-4 py-1.5 text-white font-medium cursor-pointer"
              >
                保存人工校订
              </button>
              <button
                type="button"
                onClick={() => setEditingTrans(null)}
                className="rounded border border-slate-300 bg-white px-3 py-1.5 text-slate-700 cursor-pointer"
              >
                取消
              </button>
            </div>
          </div>
        )}

        {overview && overview.recentTasks.length > 0 && (
          <div className="pt-2 space-y-1.5 text-xs">
            <div className="font-semibold text-slate-700">最近翻译与重试记录</div>
            {overview.recentTasks.map((t) => (
              <div key={t.id} className="flex flex-wrap justify-between gap-2 rounded border border-slate-200 px-3 py-2">
                <span>
                  #{t.id} · {t.taskMode} · <b>{t.status}</b>（成功：{t.succeededLanguages.join(',') || '-'} / 失败：
                  {t.failedLanguages.join(',') || '-'}）
                </span>
                <span className="font-mono text-slate-600">
                  结算 {t.settledCredits} / 释放 {t.releasedCredits} · {formatUtcTime(t.createTime)}
                </span>
              </div>
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
