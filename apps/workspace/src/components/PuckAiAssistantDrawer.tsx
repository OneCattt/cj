import { useState } from 'react';
import type { Data } from '@puckeditor/core';
import {
  AiTaskResponse,
  apiRequest,
  cjBlockToPuckItem,
  PageBlock,
} from '@cj/shared';
import { CJ_REGISTERED_BLOCK_TYPES, useCjPuck } from '../puck/cjPuckConfig';

interface PuckAiAssistantDrawerProps {
  token: string;
  siteId: string;
  pageId: string;
  siteName: string;
  draftVersion: number;
  isHome: boolean;
  onDraftVersionSynced: () => Promise<void>;
  onFeedback: (fb: { type: 'success' | 'error'; text: string }) => void;
}

type AiMode = 'block' | 'page' | 'visual' | 'home' | 'tasks';

/**
 * 嵌入 Puck 顶栏的 AI 助手抽屉（Issues #53–#56、#59）：
 * - #53 AI 只修改选中区块：自动映射 Puck selectedItem -> (siteId, pageId, blockId, baseDraftVersion)，
 *   确认应用时同时调用服务端落盘结算并通过 Puck 单步 setData(recordHistory: true) 应用，支持原生单步撤销（不退已结算积分）。
 * - #54 AI 优化当前页面：仅改目标页草稿，不动其他页与公共头尾。
 * - #55 AI 刷新整站视觉：生成配色与字体差异预览，保存为草稿主题预设不直接改线上。
 * - #56 AI 生成完整首页：基于企业真实资料生成，不编造资质参数，失败不覆写原首页。
 * - #59 AI 任务恢复：查看历史任务并可一键扫描释放超时预占积分。
 */
export function PuckAiAssistantDrawer({
  token,
  siteId,
  pageId,
  siteName,
  draftVersion,
  isHome,
  onDraftVersionSynced,
  onFeedback,
}: PuckAiAssistantDrawerProps) {
  const selectedItem = useCjPuck((s) => s.selectedItem);
  const dispatch = useCjPuck((s) => s.dispatch);

  const [open, setOpen] = useState(false);
  const [mode, setMode] = useState<AiMode>('block');
  const [instruction, setInstruction] = useState('');
  const [stylePref, setStylePref] = useState('industrial-blue');
  const [companyName, setCompanyName] = useState(siteName);
  const [industry, setIndustry] = useState('外贸制造');
  const [mainProducts, setMainProducts] = useState('');
  const [certifications, setCertifications] = useState('');
  const [busy, setBusy] = useState(false);
  const [activeTask, setActiveTask] = useState<AiTaskResponse | null>(null);
  const [recentTasks, setRecentTasks] = useState<AiTaskResponse[]>([]);

  const selectedBlockId = selectedItem ? String((selectedItem.props as Record<string, unknown>)?.id || '') : '';

  async function loadTasks() {
    try {
      const res = await apiRequest<AiTaskResponse[]>(`/api/workspace/ai/tasks?siteId=${siteId}`, { token });
      setRecentTasks(res.data);
    } catch {
      // ignore
    }
  }

  async function handleGenerateProposal() {
    setBusy(true);
    try {
      let res: { data: AiTaskResponse };
      const reqKey = `puck_${mode}_${siteId}_${pageId}_${Date.now()}`;

      if (mode === 'block') {
        if (!selectedBlockId) {
          onFeedback({ type: 'error', text: '请先在画布或图层中选中一个区块' });
          return;
        }
        if (!instruction.trim()) {
          onFeedback({ type: 'error', text: '请输入区块修改要求' });
          return;
        }
        res = await apiRequest<AiTaskResponse>(`/api/workspace/sites/${siteId}/pages/${pageId}/ai/block-edit`, {
          method: 'POST',
          token,
          body: {
            blockId: selectedBlockId,
            baseDraftVersion: draftVersion,
            instruction: instruction.trim(),
            requestKey: reqKey,
          },
        });
      } else if (mode === 'page') {
        if (!instruction.trim()) {
          onFeedback({ type: 'error', text: '请输入当前页面优化目标' });
          return;
        }
        res = await apiRequest<AiTaskResponse>(`/api/workspace/sites/${siteId}/pages/${pageId}/ai/page-optimize`, {
          method: 'POST',
          token,
          body: {
            baseDraftVersion: draftVersion,
            instruction: instruction.trim(),
            requestKey: reqKey,
          },
        });
      } else if (mode === 'visual') {
        res = await apiRequest<AiTaskResponse>(`/api/workspace/sites/${siteId}/ai/site-visual`, {
          method: 'POST',
          token,
          body: {
            instruction: instruction.trim() || '刷新整站视觉风格与配色',
            stylePreference: stylePref,
            requestKey: reqKey,
          },
        });
      } else {
        if (!mainProducts.trim()) {
          onFeedback({ type: 'error', text: '请填写主营产品概述' });
          return;
        }
        res = await apiRequest<AiTaskResponse>(`/api/workspace/sites/${siteId}/ai/home-generate`, {
          method: 'POST',
          token,
          body: {
            companyName: companyName.trim() || siteName,
            industry: industry.trim() || '外贸制造',
            mainProducts: mainProducts.trim(),
            certifications: certifications.trim(),
            baseDraftVersion: draftVersion,
            requestKey: reqKey,
          },
        });
      }

      setActiveTask(res.data);
      if (res.data.status === 'FAILED' || res.data.status === 'TIMED_OUT') {
        onFeedback({ type: 'error', text: `AI 生成失败（已自动释放 ${res.data.releasedCredits} 积分）：${res.data.errorMessage}` });
      } else {
        onFeedback({ type: 'success', text: `已生成结构化 AI 方案（预占 ${res.data.reservedCredits} 积分），请预览后确认应用或放弃` });
      }
      await loadTasks();
    } catch (err) {
      onFeedback({ type: 'error', text: err instanceof Error ? err.message : '发起 AI 请求失败' });
    } finally {
      setBusy(false);
    }
  }

  async function handleApplyTask() {
    if (!activeTask) return;
    setBusy(true);
    try {
      const res = await apiRequest<AiTaskResponse>(`/api/workspace/ai/tasks/${activeTask.id}/apply`, {
        method: 'POST',
        token,
        body: {
          currentSelectedBlockId: activeTask.taskType === 'BLOCK_EDIT' ? selectedBlockId : undefined,
          expectedDraftVersion:
            activeTask.taskType === 'SITE_VISUAL' ? undefined : draftVersion,
          activateThemePreset: false,
        },
      });
      setActiveTask(res.data);

      // 同步更新 Puck 画布为单步可撤销记录（撤销仅恢复画布，绝不退还已结算积分，#53、#54）
      const proposal = res.data.proposalJson ? JSON.parse(res.data.proposalJson) : {};
      if (res.data.taskType === 'BLOCK_EDIT' && proposal.updatedBlock) {
        const nextItem = cjBlockToPuckItem(proposal.updatedBlock as PageBlock, CJ_REGISTERED_BLOCK_TYPES);
        dispatch({
          type: 'setData',
          recordHistory: true,
          data: (prev: Data) => ({
            ...prev,
            content: (prev.content || []).map((c: any) =>
              String(c?.props?.id || '') === activeTask.blockId ? (nextItem as any) : c
            ),
          }),
        });
      } else if ((res.data.taskType === 'PAGE_OPTIMIZE' || res.data.taskType === 'HOME_GENERATE') && Array.isArray(proposal.afterBlocks)) {
        const nextItems = (proposal.afterBlocks as PageBlock[]).map((b) =>
          cjBlockToPuckItem(b, CJ_REGISTERED_BLOCK_TYPES)
        );
        dispatch({
          type: 'setData',
          recordHistory: true,
          data: (prev: Data) => ({
            ...prev,
            content: nextItems as any,
          }),
        });
      }

      await onDraftVersionSynced();
      onFeedback({
        type: 'success',
        text: `已应用 AI 方案并结算 ${res.data.settledCredits} 积分（可在 Puck 中单步撤销，撤销不退积分）`,
      });
    } catch (err) {
      onFeedback({ type: 'error', text: err instanceof Error ? err.message : '应用方案失败' });
    } finally {
      setBusy(false);
    }
  }

  async function handleDiscardTask() {
    if (!activeTask) return;
    setBusy(true);
    try {
      const res = await apiRequest<AiTaskResponse>(`/api/workspace/ai/tasks/${activeTask.id}/discard`, {
        method: 'POST',
        token,
      });
      setActiveTask(res.data);
      onFeedback({
        type: 'success',
        text:
          res.data.settledCredits > 0
            ? `已放弃有效 AI 方案（按规则结算 ${res.data.settledCredits} 积分，画布未改动）`
            : `已取消任务并释放 ${res.data.releasedCredits} 积分`,
      });
    } catch (err) {
      onFeedback({ type: 'error', text: err instanceof Error ? err.message : '放弃方案失败' });
    } finally {
      setBusy(false);
    }
  }

  const parsedProposal = (() => {
    if (!activeTask?.proposalJson) return null;
    try {
      return JSON.parse(activeTask.proposalJson);
    } catch {
      return null;
    }
  })();

  return (
    <div className="relative">
      <button
        type="button"
        onClick={() => {
          const next = !open;
          setOpen(next);
          if (next) void loadTasks();
        }}
        className="rounded-md border border-indigo-300 bg-indigo-50 px-2.5 py-1.5 text-xs font-medium text-indigo-700 hover:bg-indigo-100 cursor-pointer"
      >
        AI 助手
      </button>

      {open && (
        <div className="absolute right-0 top-10 z-50 w-96 rounded-xl bg-white border border-slate-200 shadow-xl p-4 space-y-3 text-xs">
          <div className="flex items-center justify-between">
            <span className="font-semibold text-slate-900">AI 编辑器助手</span>
            <button type="button" onClick={() => setOpen(false)} className="text-slate-400 hover:text-slate-700 cursor-pointer">
              关闭
            </button>
          </div>

          <div className="flex flex-wrap gap-1 border-b border-slate-200 pb-2">
            {(
              [
                ['block', '改选中区块'],
                ['page', '优化本页'],
                ['visual', '刷新视觉'],
                ...(isHome ? ([['home', '生成首页']] as const) : []),
                ['tasks', '任务恢复'],
              ] as Array<[AiMode, string]>
            ).map(([k, label]) => (
              <button
                key={k}
                type="button"
                onClick={() => {
                  setMode(k);
                  setActiveTask(null);
                  if (k === 'tasks') void loadTasks();
                }}
                className={`rounded px-2 py-1 font-medium cursor-pointer ${
                  mode === k ? 'bg-indigo-600 text-white' : 'bg-slate-100 text-slate-700 hover:bg-slate-200'
                }`}
              >
                {label}
              </button>
            ))}
          </div>

          {mode === 'tasks' ? (
            <div className="space-y-2 max-h-64 overflow-y-auto">
              {recentTasks.map((t) => (
                <div key={t.id} className="rounded border border-slate-200 p-2 space-y-1">
                  <div className="flex justify-between font-medium">
                    <span>#{t.id} · {t.taskType}</span>
                    <span className="text-indigo-700">{t.status}</span>
                  </div>
                  <div className="text-[11px] text-slate-500">
                    预占 {t.reservedCredits} / 结算 {t.settledCredits} / 释放 {t.releasedCredits}
                  </div>
                  {t.status === 'WAITING_REVIEW' && (
                    <button
                      type="button"
                      onClick={() => setActiveTask(t)}
                      className="text-indigo-600 underline cursor-pointer"
                    >
                      恢复该待确认方案
                    </button>
                  )}
                </div>
              ))}
              {recentTasks.length === 0 && <div className="text-slate-400 text-center py-4">暂无记录</div>}
            </div>
          ) : (
            <div className="space-y-2.5">
              {mode === 'block' && (
                <div className="rounded bg-slate-50 border border-slate-200 px-2.5 py-1.5 text-[11px] text-slate-700">
                  当前选中区块：<b>{selectedBlockId || '未选中（请在左侧或画布点击区块）'}</b>
                </div>
              )}

              {mode === 'visual' && (
                <select
                  value={stylePref}
                  onChange={(e) => setStylePref(e.target.value)}
                  className="w-full rounded border border-slate-300 px-2.5 py-1.5"
                >
                  <option value="industrial-blue">工业科技蓝</option>
                  <option value="minimal-slate">极简商务灰</option>
                  <option value="warm-craft">暖金匠心棕</option>
                  <option value="emerald-tech">绿色智造青</option>
                </select>
              )}

              {mode === 'home' ? (
                <div className="space-y-2">
                  <input
                    type="text"
                    value={companyName}
                    onChange={(e) => setCompanyName(e.target.value)}
                    placeholder="企业名称"
                    className="w-full rounded border border-slate-300 px-2.5 py-1.5"
                  />
                  <input
                    type="text"
                    value={industry}
                    onChange={(e) => setIndustry(e.target.value)}
                    placeholder="所属行业"
                    className="w-full rounded border border-slate-300 px-2.5 py-1.5"
                  />
                  <input
                    type="text"
                    value={mainProducts}
                    onChange={(e) => setMainProducts(e.target.value)}
                    placeholder="主营产品 *"
                    className="w-full rounded border border-slate-300 px-2.5 py-1.5"
                  />
                  <input
                    type="text"
                    value={certifications}
                    onChange={(e) => setCertifications(e.target.value)}
                    placeholder="真实资质认证（留空不编造）"
                    className="w-full rounded border border-slate-300 px-2.5 py-1.5"
                  />
                </div>
              ) : (
                <textarea
                  rows={2}
                  value={instruction}
                  onChange={(e) => setInstruction(e.target.value)}
                  placeholder={
                    mode === 'block'
                      ? '输入仅针对当前选中区块的修改要求...'
                      : mode === 'page'
                      ? '输入当前页面文案与结构优化要求...'
                      : '输入整站视觉风格偏好...'
                  }
                  className="w-full rounded border border-slate-300 px-2.5 py-1.5"
                />
              )}

              <button
                type="button"
                disabled={busy}
                onClick={() => void handleGenerateProposal()}
                className="w-full rounded bg-indigo-600 py-1.5 font-medium text-white hover:bg-indigo-700 disabled:opacity-50 cursor-pointer"
              >
                {busy ? '生成方案中...' : '生成结构化 AI 方案'}
              </button>
            </div>
          )}

          {/* 差异方案确认区 */}
          {activeTask && activeTask.status === 'WAITING_REVIEW' && parsedProposal && (
            <div className="rounded-lg border border-indigo-200 bg-indigo-50/50 p-3 space-y-2">
              <div className="font-semibold text-indigo-950">方案预览（任务 #{activeTask.id}）</div>
              <div className="text-[11px] text-slate-700">{parsedProposal.summary}</div>
              {parsedProposal.afterProps && (
                <pre className="max-h-28 overflow-auto rounded bg-white p-2 text-[10px] border border-slate-200">
                  {JSON.stringify(parsedProposal.afterProps, null, 2)}
                </pre>
              )}
              {parsedProposal.afterTheme && (
                <div className="flex items-center gap-2 text-[11px]">
                  <span className="h-4 w-4 rounded-full" style={{ background: parsedProposal.afterTheme.primaryColor }} />
                  <span className="h-4 w-4 rounded-full" style={{ background: parsedProposal.afterTheme.accentColor }} />
                  <span>{parsedProposal.afterTheme.fontFamily}</span>
                </div>
              )}
              <div className="flex gap-2 pt-1">
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => void handleApplyTask()}
                  className="flex-1 rounded bg-emerald-600 py-1.5 font-medium text-white hover:bg-emerald-700 cursor-pointer"
                >
                  确认应用（结算 {activeTask.reservedCredits} 分）
                </button>
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => void handleDiscardTask()}
                  className="rounded border border-slate-300 bg-white px-3 py-1.5 text-slate-700 hover:bg-slate-50 cursor-pointer"
                >
                  放弃
                </button>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
