import { useCallback, useEffect, useState } from 'react';
import {
  AiMediaCatalogResponse,
  AiTaskResponse,
  ApiError,
  apiRequest,
  formatUtcTime,
  MediaAssetResponse,
} from '@cj/shared';

interface SiteAiWizardPanelProps {
  token: string;
  siteId: string;
  siteName: string;
  onAuthExpired: () => void;
  onSiteChanged: () => Promise<boolean>;
  onOpenPageEditor: (pageId: string) => void;
}

interface GeneratedBgItem {
  index: number;
  fileName: string;
  assetSource: string;
  disclaimer: string;
  dataUrl: string;
  savedMediaAssetId?: string;
  savedMediaUrl?: string;
}

const STYLE_OPTIONS = [
  { id: 'industrial-blue', label: '工业科技蓝', colors: ['#0f4c81', '#d97706'] },
  { id: 'minimal-slate', label: '极简商务灰', colors: ['#1e293b', '#2563eb'] },
  { id: 'warm-craft', label: '暖金匠心棕', colors: ['#7c2d12', '#ca8a04'] },
  { id: 'emerald-tech', label: '绿色智造青', colors: ['#065f46', '#0ea5e9'] },
];

export function SiteAiWizardPanel({
  token,
  siteId,
  siteName,
  onAuthExpired,
  onSiteChanged,
  onOpenPageEditor,
}: SiteAiWizardPanelProps) {
  const [step, setStep] = useState<1 | 2 | 3 | 4 | 5>(1);
  const [catalog, setCatalog] = useState<AiMediaCatalogResponse | null>(null);
  const [tasks, setTasks] = useState<AiTaskResponse[]>([]);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  // 第 1 步：企业真实资料
  const [companyName, setCompanyName] = useState(siteName);
  const [industry, setIndustry] = useState('工业阀门与流体控制');
  const [mainProducts, setMainProducts] = useState('不锈钢球阀、蝶阀、工业管件');
  const [companySummary, setCompanySummary] = useState('');
  const [certifications, setCertifications] = useState('');
  const [productSpecs, setProductSpecs] = useState('');
  const [contactEmail, setContactEmail] = useState('');

  // 第 2 步：素材选择（客户实拍 > 授权图库 > AI 背景图）
  const [selectedStockIds, setSelectedStockIds] = useState<string[]>([]);
  const [bgPrompt, setBgPrompt] = useState('深蓝精密工业风视觉背景');
  const [bgCount, setBgCount] = useState(1);
  const [bgConfirmed, setBgConfirmed] = useState(false);
  const [bgBusy, setBgBusy] = useState(false);
  const [bgTask, setBgTask] = useState<AiTaskResponse | null>(null);
  const [generatedBgs, setGeneratedBgs] = useState<GeneratedBgItem[]>([]);
  const [savingBgIndex, setSavingBgIndex] = useState<number | null>(null);

  // 第 3 步：行业与风格
  const [stylePreset, setStylePreset] = useState('industrial-blue');

  // 第 5 步：执行结果
  const [wizardBusy, setWizardBusy] = useState(false);
  const [wizardResult, setWizardResult] = useState<AiTaskResponse | null>(null);

  const loadData = useCallback(async () => {
    try {
      const [catRes, taskRes] = await Promise.all([
        apiRequest<AiMediaCatalogResponse>('/api/workspace/ai/media-catalog', { token }),
        apiRequest<AiTaskResponse[]>(`/api/workspace/ai/tasks?siteId=${siteId}`, { token }),
      ]);
      setCatalog(catRes.data);
      setTasks(taskRes.data);
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
      }
    }
  }, [token, siteId, onAuthExpired]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  async function handleGenerateBackground(skip: boolean) {
    setBgBusy(true);
    setFeedback(null);
    try {
      const res = await apiRequest<AiTaskResponse>(`/api/workspace/sites/${siteId}/ai/images/generate`, {
        method: 'POST',
        token,
        body: {
          prompt: bgPrompt,
          imageCount: bgCount,
          styleTone: stylePreset,
          skipGeneration: skip,
          confirmed: skip ? false : bgConfirmed,
          requestKey: `img_${siteId}_${Date.now()}`,
        },
      });
      setBgTask(res.data);
      if (skip) {
        setFeedback({ type: 'success', text: '已跳过 AI 背景图生成（0 积分消耗）' });
      } else {
        const parsed = res.data.proposalJson ? JSON.parse(res.data.proposalJson) : {};
        setGeneratedBgs(parsed.images || []);
        setFeedback({
          type: 'success',
          text: `已生成 ${(parsed.images || []).length} 张 AI 视觉背景（结算 ${res.data.settledCredits} 积分）`,
        });
        await loadData();
        await onSiteChanged();
      }
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : 'AI 配图失败' });
    } finally {
      setBgBusy(false);
    }
  }

  async function handleSaveBgToLibrary(index: number) {
    if (!bgTask) return;
    setSavingBgIndex(index);
    setFeedback(null);
    try {
      const res = await apiRequest<MediaAssetResponse>(
        `/api/workspace/ai/tasks/${bgTask.id}/save-image?imageIndex=${index}`,
        { method: 'POST', token }
      );
      setGeneratedBgs((prev) =>
        prev.map((img) =>
          img.index === index ? { ...img, savedMediaAssetId: res.data.id, savedMediaUrl: res.data.contentPath } : img
        )
      );
      setFeedback({ type: 'success', text: `已保存「${res.data.originalName}」至工作空间共享素材库` });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '入库失败' });
    } finally {
      setSavingBgIndex(null);
    }
  }

  async function handleRunWizard() {
    setWizardBusy(true);
    setFeedback(null);
    try {
      const res = await apiRequest<AiTaskResponse>(`/api/workspace/sites/${siteId}/ai/site-wizard`, {
        method: 'POST',
        token,
        body: {
          companyName: companyName.trim(),
          industry: industry.trim(),
          mainProducts: mainProducts.trim(),
          companySummary: companySummary.trim(),
          certifications: certifications.trim(),
          productSpecs: productSpecs.trim(),
          contactEmail: contactEmail.trim(),
          stockAssetIds: selectedStockIds,
          aiBackgroundUrls: generatedBgs.map((g) => g.savedMediaUrl || g.dataUrl),
          stylePreset,
          confirmed: true,
          requestKey: `wizard_${siteId}_${Date.now()}`,
        },
      });
      setWizardResult(res.data);
      setStep(5);
      await loadData();
      await onSiteChanged();
      setFeedback({ type: 'success', text: '多页建站草稿已生成（未自动发布），可直接进入页面编辑器调整' });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '整站生成失败' });
    } finally {
      setWizardBusy(false);
    }
  }

  async function handleRecoverTimeouts() {
    try {
      const res = await apiRequest<{ recoveredCount: number }>('/api/workspace/ai/tasks/recover-timeouts', {
        method: 'POST',
        token,
      });
      await loadData();
      await onSiteChanged();
      setFeedback({
        type: 'success',
        text: `超时检查完成，已恢复并释放 ${res.data.recoveredCount} 个超时任务`,
      });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '恢复检查失败' });
    }
  }

  const wizardPages: Array<{ pageId: string; path: string; title: string; publishStatus: string }> = (() => {
    if (!wizardResult?.proposalJson) return [];
    try {
      return JSON.parse(wizardResult.proposalJson).pages || [];
    } catch {
      return [];
    }
  })();

  const estBgCredits = (catalog?.creditsPerImage ?? 15) * bgCount;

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

      {/* 五步 AI 整站建站向导（#57、#58） */}
      <section className="rounded-xl bg-white border border-slate-200 p-6 space-y-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 className="text-base font-semibold text-slate-900">五步 AI 整站建站与授权配图</h2>
          <div className="flex items-center gap-1.5 text-xs">
            {[1, 2, 3, 4, 5].map((n) => (
              <button
                key={n}
                type="button"
                onClick={() => n <= 4 && setStep(n as 1 | 2 | 3 | 4)}
                className={`rounded-full px-2.5 py-0.5 font-medium cursor-pointer ${
                  step === n ? 'bg-blue-600 text-white' : 'bg-slate-100 text-slate-600'
                }`}
              >
                {n}. {['企业资料', '素材配图', '行业风格', '核对确认', '生成结果'][n - 1]}
              </button>
            ))}
          </div>
        </div>

        {step === 1 && (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4 text-xs">
            <label className="space-y-1">
              <span className="font-medium text-slate-700">企业名称 *</span>
              <input
                type="text"
                value={companyName}
                onChange={(e) => setCompanyName(e.target.value)}
                className="w-full rounded border border-slate-300 px-3 py-2"
              />
            </label>
            <label className="space-y-1">
              <span className="font-medium text-slate-700">所属行业 *</span>
              <input
                type="text"
                value={industry}
                onChange={(e) => setIndustry(e.target.value)}
                className="w-full rounded border border-slate-300 px-3 py-2"
              />
            </label>
            <label className="space-y-1 md:col-span-2">
              <span className="font-medium text-slate-700">主营产品 *</span>
              <input
                type="text"
                value={mainProducts}
                onChange={(e) => setMainProducts(e.target.value)}
                className="w-full rounded border border-slate-300 px-3 py-2"
              />
            </label>
            <label className="space-y-1 md:col-span-2">
              <span className="font-medium text-slate-700">企业简介（选填）</span>
              <textarea
                rows={2}
                value={companySummary}
                onChange={(e) => setCompanySummary(e.target.value)}
                className="w-full rounded border border-slate-300 px-3 py-2"
              />
            </label>
            <label className="space-y-1">
              <span className="font-medium text-slate-700">真实资质认证（留空绝不编造）</span>
              <input
                type="text"
                value={certifications}
                onChange={(e) => setCertifications(e.target.value)}
                placeholder="如 ISO9001（未填则不展示）"
                className="w-full rounded border border-slate-300 px-3 py-2"
              />
            </label>
            <label className="space-y-1">
              <span className="font-medium text-slate-700">联系邮箱（选填）</span>
              <input
                type="email"
                value={contactEmail}
                onChange={(e) => setContactEmail(e.target.value)}
                className="w-full rounded border border-slate-300 px-3 py-2"
              />
            </label>
            <div className="md:col-span-2 flex justify-end">
              <button
                type="button"
                onClick={() => setStep(2)}
                className="rounded bg-blue-600 px-4 py-2 text-white font-medium hover:bg-blue-700 cursor-pointer"
              >
                下一步：选择素材
              </button>
            </div>
          </div>
        )}

        {step === 2 && (
          <div className="space-y-4 text-xs">
            <div className="rounded-lg bg-slate-50 border border-slate-200 p-3 flex flex-wrap items-center justify-between gap-2">
              <span>
                素材优先级：<b>1. 客户实拍（已有 {catalog?.customerMediaCount ?? 0} 张）</b> → <b>2. 平台授权图库</b> →{' '}
                <b>3. AI 视觉背景</b>
              </span>
            </div>

            {/* 授权图库 */}
            <div>
              <div className="font-medium text-slate-800 mb-2">平台授权图库（免版税商用）</div>
              <div className="grid grid-cols-2 md:grid-cols-4 gap-3">
                {(catalog?.stockAssets || []).map((asset) => {
                  const checked = selectedStockIds.includes(asset.id);
                  return (
                    <button
                      key={asset.id}
                      type="button"
                      onClick={() =>
                        setSelectedStockIds((prev) =>
                          prev.includes(asset.id) ? prev.filter((x) => x !== asset.id) : [...prev, asset.id]
                        )
                      }
                      className={`rounded-lg border p-2 text-left cursor-pointer ${
                        checked ? 'border-blue-600 ring-2 ring-blue-100' : 'border-slate-200'
                      }`}
                    >
                      <img src={asset.previewUrl} alt={asset.title} className="w-full h-20 object-cover rounded" />
                      <div className="mt-1.5 font-medium text-slate-900 truncate">{asset.title}</div>
                      <div className="text-[11px] text-slate-500">{asset.category} · 授权图库</div>
                    </button>
                  );
                })}
              </div>
            </div>

            {/* AI 视觉背景图生成（#57） */}
            <div className="rounded-lg border border-amber-200 bg-amber-50/40 p-4 space-y-3">
              <div className="font-semibold text-slate-900">AI 视觉背景图（可选）</div>
              <div className="text-[11px] text-amber-900">{catalog?.aiUsageNotice}</div>
              <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
                <input
                  type="text"
                  value={bgPrompt}
                  onChange={(e) => setBgPrompt(e.target.value)}
                  placeholder="背景视觉氛围描述"
                  className="md:col-span-2 rounded border border-slate-300 bg-white px-2.5 py-1.5"
                />
                <select
                  value={bgCount}
                  onChange={(e) => setBgCount(Number(e.target.value))}
                  className="rounded border border-slate-300 bg-white px-2.5 py-1.5"
                >
                  {[1, 2, 3, 4].map((n) => (
                    <option key={n} value={n}>
                      生成 {n} 张（预估 {(catalog?.creditsPerImage ?? 15) * n} 积分）
                    </option>
                  ))}
                </select>
              </div>
              <label className="flex items-center gap-2 text-slate-700">
                <input
                  type="checkbox"
                  checked={bgConfirmed}
                  onChange={(e) => setBgConfirmed(e.target.checked)}
                />
                <span>
                  我确认生成 <b>{bgCount}</b> 张 AI 视觉背景并预估消耗 <b>{estBgCredits}</b> 积分
                </span>
              </label>
              <div className="flex flex-wrap gap-2">
                <button
                  type="button"
                  disabled={bgBusy || !bgConfirmed}
                  onClick={() => void handleGenerateBackground(false)}
                  className="rounded bg-blue-600 px-3 py-1.5 font-medium text-white hover:bg-blue-700 disabled:opacity-40 cursor-pointer"
                >
                  {bgBusy ? '生成中...' : `确认生成（${estBgCredits} 积分）`}
                </button>
                <button
                  type="button"
                  disabled={bgBusy}
                  onClick={() => void handleGenerateBackground(true)}
                  className="rounded border border-slate-300 bg-white px-3 py-1.5 font-medium text-slate-700 hover:bg-slate-50 cursor-pointer"
                >
                  跳过 AI 生图（0 积分）
                </button>
              </div>

              {generatedBgs.length > 0 && (
                <div className="grid grid-cols-2 md:grid-cols-4 gap-3 pt-2">
                  {generatedBgs.map((img) => (
                    <div key={img.index} className="rounded border border-slate-200 bg-white p-2 space-y-1.5">
                      <img src={img.dataUrl} alt={img.fileName} className="w-full h-20 object-cover rounded" />
                      <div className="text-[10px] font-medium text-amber-700">AI 视觉背景</div>
                      <button
                        type="button"
                        disabled={Boolean(img.savedMediaAssetId) || savingBgIndex === img.index}
                        onClick={() => void handleSaveBgToLibrary(img.index)}
                        className="w-full rounded border border-slate-300 py-1 text-[11px] hover:bg-slate-50 disabled:opacity-50 cursor-pointer"
                      >
                        {img.savedMediaAssetId ? '已入共享素材库' : savingBgIndex === img.index ? '保存中...' : '保存到素材库'}
                      </button>
                    </div>
                  ))}
                </div>
              )}
            </div>

            <div className="flex justify-between">
              <button
                type="button"
                onClick={() => setStep(1)}
                className="rounded border border-slate-300 px-4 py-2 text-slate-700 cursor-pointer"
              >
                上一步
              </button>
              <button
                type="button"
                onClick={() => setStep(3)}
                className="rounded bg-blue-600 px-4 py-2 text-white font-medium cursor-pointer"
              >
                下一步：选择风格
              </button>
            </div>
          </div>
        )}

        {step === 3 && (
          <div className="space-y-4 text-xs">
            <div className="grid grid-cols-2 md:grid-cols-4 gap-3">
              {STYLE_OPTIONS.map((opt) => (
                <button
                  key={opt.id}
                  type="button"
                  onClick={() => setStylePreset(opt.id)}
                  className={`rounded-xl border p-3 text-left cursor-pointer ${
                    stylePreset === opt.id ? 'border-blue-600 ring-2 ring-blue-100' : 'border-slate-200'
                  }`}
                >
                  <div className="flex gap-1.5 mb-2">
                    <span className="h-5 w-5 rounded-full" style={{ background: opt.colors[0] }} />
                    <span className="h-5 w-5 rounded-full" style={{ background: opt.colors[1] }} />
                  </div>
                  <div className="font-semibold text-slate-900">{opt.label}</div>
                </button>
              ))}
            </div>
            <div className="flex justify-between">
              <button type="button" onClick={() => setStep(2)} className="rounded border border-slate-300 px-4 py-2 cursor-pointer">
                上一步
              </button>
              <button type="button" onClick={() => setStep(4)} className="rounded bg-blue-600 px-4 py-2 text-white font-medium cursor-pointer">
                下一步：核对清单
              </button>
            </div>
          </div>
        )}

        {step === 4 && (
          <div className="space-y-4 text-xs">
            <div className="rounded-lg bg-slate-50 border border-slate-200 p-4 space-y-2">
              <div>企业名称：<b>{companyName}</b>（{industry}）</div>
              <div>主营产品：<b>{mainProducts}</b></div>
              <div>资质认证：{certifications || '未提供（生成时不编造）'}</div>
              <div>已选授权图库：{selectedStockIds.length} 张 · 已生成 AI 背景：{generatedBgs.length} 张</div>
              <div>视觉风格：{STYLE_OPTIONS.find((s) => s.id === stylePreset)?.label}</div>
              <div className="text-amber-800">生成结果仅写入多页草稿，绝不自动发布上线。</div>
            </div>
            <div className="flex justify-between">
              <button type="button" onClick={() => setStep(3)} className="rounded border border-slate-300 px-4 py-2 cursor-pointer">
                上一步
              </button>
              <button
                type="button"
                disabled={wizardBusy}
                onClick={() => void handleRunWizard()}
                className="rounded bg-blue-600 px-5 py-2 text-white font-medium hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
              >
                {wizardBusy ? '生成多页草稿中...' : '确认生成整站草稿'}
              </button>
            </div>
          </div>
        )}

        {step === 5 && wizardResult && (
          <div className="space-y-3 text-xs">
            <div className="rounded-lg bg-emerald-50 border border-emerald-200 p-4 space-y-2">
              <div className="font-semibold text-emerald-900">
                任务 #{wizardResult.id} 已完成（结算 {wizardResult.settledCredits} 积分，未自动发布）
              </div>
              <div className="flex flex-wrap gap-2 pt-1">
                {wizardPages.map((p) => (
                  <button
                    key={p.pageId}
                    type="button"
                    onClick={() => onOpenPageEditor(p.pageId)}
                    className="rounded border border-emerald-300 bg-white px-3 py-1.5 font-medium text-emerald-800 hover:bg-emerald-100 cursor-pointer"
                  >
                    在 Puck 中编辑：{p.title} ({p.path})
                  </button>
                ))}
              </div>
            </div>
            <button
              type="button"
              onClick={() => setStep(1)}
              className="rounded border border-slate-300 px-3 py-1.5 text-slate-700 cursor-pointer"
            >
              重新配置向导
            </button>
          </div>
        )}
      </section>

      {/* AI 任务恢复与状态追踪（#59） */}
      <section className="rounded-xl bg-white border border-slate-200 p-6 space-y-3">
        <div className="flex items-center justify-between">
          <h3 className="text-sm font-semibold text-slate-900">AI 任务记录与断连恢复</h3>
          <div className="space-x-2">
            <button
              type="button"
              onClick={() => void handleRecoverTimeouts()}
              className="rounded border border-amber-300 bg-amber-50 px-2.5 py-1 text-xs font-medium text-amber-800 hover:bg-amber-100 cursor-pointer"
            >
              检查超时并释放预占
            </button>
            <button
              type="button"
              onClick={() => void loadData()}
              className="rounded border border-slate-300 px-2.5 py-1 text-xs text-slate-700 hover:bg-slate-50 cursor-pointer"
            >
              刷新状态
            </button>
          </div>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead>
              <tr className="border-b border-slate-200 text-slate-500">
                <th className="py-2 pr-3">时间</th>
                <th className="py-2 pr-3">任务</th>
                <th className="py-2 pr-3">状态</th>
                <th className="py-2 pr-3">预占 / 结算 / 释放</th>
                <th className="py-2">说明</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {tasks.map((t) => (
                <tr key={t.id}>
                  <td className="py-2 pr-3 whitespace-nowrap text-slate-500">{formatUtcTime(t.createTime)}</td>
                  <td className="py-2 pr-3 font-medium text-slate-800">
                    #{t.id} · {t.taskType}
                  </td>
                  <td className="py-2 pr-3">
                    <span
                      className={`rounded-full px-2 py-0.5 text-[11px] font-medium ${
                        t.status === 'APPLIED'
                          ? 'bg-emerald-50 text-emerald-700'
                          : t.status === 'WAITING_REVIEW'
                          ? 'bg-blue-50 text-blue-700'
                          : t.status === 'FAILED' || t.status === 'TIMED_OUT'
                          ? 'bg-rose-50 text-rose-700'
                          : 'bg-slate-100 text-slate-700'
                      }`}
                    >
                      {t.status}
                    </span>
                  </td>
                  <td className="py-2 pr-3 font-mono text-slate-700">
                    {t.reservedCredits} / {t.settledCredits} / {t.releasedCredits}
                  </td>
                  <td className="py-2 text-slate-600 truncate max-w-xs" title={t.errorMessage || t.promptText}>
                    {t.errorMessage || t.promptText}
                  </td>
                </tr>
              ))}
              {tasks.length === 0 && (
                <tr>
                  <td colSpan={5} className="py-6 text-center text-slate-400">
                    暂无 AI 任务记录
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
