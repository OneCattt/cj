import { FormEvent, useCallback, useEffect, useState } from 'react';
import {
  ApiError,
  apiRequest,
  FormFieldDefinition,
  formatUtcTime,
  SaveSiteFormRequest,
  SiteContactFormResponse,
} from '@cj/shared';

interface SiteFormsPanelProps {
  token: string;
  siteId: string;
  onAuthExpired: () => void;
}

const FIELD_TYPES: Array<{ value: FormFieldDefinition['type']; label: string }> = [
  { value: 'TEXT', label: '单行文本' },
  { value: 'TEXTAREA', label: '多行文本' },
  { value: 'EMAIL', label: '邮箱' },
  { value: 'PHONE', label: '电话' },
  { value: 'NUMBER', label: '数字' },
  { value: 'SELECT', label: '下拉选择' },
];

export function SiteFormsPanel({ token, siteId, onAuthExpired }: SiteFormsPanelProps) {
  const [forms, setForms] = useState<SiteContactFormResponse[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [publishing, setPublishing] = useState(false);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  const [formName, setFormName] = useState('');
  const [fields, setFields] = useState<FormFieldDefinition[]>([]);

  // 新建额外表单弹窗状态
  const [showNewForm, setShowNewForm] = useState(false);
  const [newFormKey, setNewFormKey] = useState('');
  const [newFormName, setNewFormName] = useState('');

  const applyForm = useCallback((form: SiteContactFormResponse) => {
    setSelectedId(form.id);
    setFormName(form.name);
    setFields(form.draftFields.map((f) => ({ ...f, options: f.options ? [...f.options] : [] })));
  }, []);

  const loadForms = useCallback(async () => {
    setLoading(true);
    try {
      const res = await apiRequest<SiteContactFormResponse[]>(
        `/api/workspace/sites/${siteId}/forms`,
        { token }
      );
      setForms(res.data);
      if (res.data.length > 0) {
        setSelectedId((prev) => {
          const target = res.data.find((f) => f.id === prev) || res.data[0];
          setFormName(target.name);
          setFields(target.draftFields.map((f) => ({ ...f, options: f.options ? [...f.options] : [] })));
          return target.id;
        });
      }
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '加载联系表单失败' });
    } finally {
      setLoading(false);
    }
  }, [siteId, token, onAuthExpired]);

  useEffect(() => {
    void loadForms();
  }, [loadForms]);

  const activeForm = forms.find((f) => f.id === selectedId) || null;

  function addField() {
    const idx = fields.length + 1;
    setFields((prev) => [
      ...prev,
      {
        key: `field_${idx}`,
        label: `Custom Field ${idx}`,
        type: 'TEXT',
        required: false,
        placeholder: '',
        options: [],
      },
    ]);
  }

  function updateField(index: number, patch: Partial<FormFieldDefinition>) {
    setFields((prev) => prev.map((f, i) => (i === index ? { ...f, ...patch } : f)));
  }

  function removeField(index: number) {
    setFields((prev) => prev.filter((_, i) => i !== index));
  }

  async function handleSaveDraft(e: FormEvent) {
    e.preventDefault();
    if (!activeForm) return;
    setSaving(true);
    setFeedback(null);
    try {
      const payload: SaveSiteFormRequest = {
        name: formName.trim(),
        fields,
      };
      const res = await apiRequest<SiteContactFormResponse>(
        `/api/workspace/sites/${siteId}/forms/${activeForm.id}`,
        { method: 'PUT', token, body: payload }
      );
      setForms((prev) => prev.map((f) => (f.id === res.data.id ? res.data : f)));
      applyForm(res.data);
      setFeedback({ type: 'success', text: '表单草稿已保存（发布后对访客生效）' });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '保存表单草稿失败' });
    } finally {
      setSaving(false);
    }
  }

  async function handlePublish() {
    if (!activeForm) return;
    setPublishing(true);
    setFeedback(null);
    try {
      // 先保存草稿再发布，避免未保存的字段变更遗漏
      await apiRequest<SiteContactFormResponse>(
        `/api/workspace/sites/${siteId}/forms/${activeForm.id}`,
        { method: 'PUT', token, body: { name: formName.trim(), fields } }
      );
      const res = await apiRequest<SiteContactFormResponse>(
        `/api/workspace/sites/${siteId}/forms/${activeForm.id}/publish`,
        { method: 'POST', token }
      );
      setForms((prev) => prev.map((f) => (f.id === res.data.id ? res.data : f)));
      applyForm(res.data);
      setFeedback({
        type: 'success',
        text: `表单「${res.data.name}」已发布 v${res.data.publishedVersionNo}（旧询盘仍按提交时字段展示）`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '发布表单失败' });
    } finally {
      setPublishing(false);
    }
  }

  async function handleCreateExtraForm(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setFeedback(null);
    try {
      const res = await apiRequest<SiteContactFormResponse>(
        `/api/workspace/sites/${siteId}/forms`,
        {
          method: 'POST',
          token,
          body: {
            formKey: newFormKey.trim() || undefined,
            name: newFormName.trim(),
            fields: [
              { key: 'company_country', label: 'Country', type: 'TEXT', required: true, placeholder: '', options: [] },
            ],
          },
        }
      );
      setForms((prev) => [...prev, res.data]);
      applyForm(res.data);
      setShowNewForm(false);
      setNewFormKey('');
      setNewFormName('');
      setFeedback({ type: 'success', text: `已新建表单「${res.data.name}」（${res.data.formKey}）` });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '新建表单失败' });
    } finally {
      setSaving(false);
    }
  }

  if (loading && forms.length === 0) {
    return <div className="rounded-xl bg-white border border-slate-200 py-12 text-center text-sm text-slate-500">加载联系表单...</div>;
  }

  return (
    <div className="space-y-4">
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

      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap items-center gap-2">
          {forms.map((f) => (
            <button
              key={f.id}
              type="button"
              onClick={() => applyForm(f)}
              className={`rounded-lg border px-3 py-1.5 text-xs font-medium cursor-pointer ${
                selectedId === f.id
                  ? 'border-blue-600 bg-blue-50 text-blue-700'
                  : 'border-slate-300 bg-white text-slate-700 hover:bg-slate-50'
              }`}
            >
              {f.name} ({f.formKey}) · {f.publishStatus === 'PUBLISHED' ? `v${f.publishedVersionNo}` : '草稿'}
            </button>
          ))}
        </div>
        <button
          type="button"
          onClick={() => setShowNewForm((v) => !v)}
          className="rounded-md border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 cursor-pointer"
        >
          {showNewForm ? '取消新建' : '+ 新建表单'}
        </button>
      </div>

      {showNewForm && (
        <form
          onSubmit={handleCreateExtraForm}
          className="rounded-xl bg-slate-50 border border-slate-200 p-4 grid grid-cols-1 md:grid-cols-3 gap-3 items-end"
        >
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">表单名称 *</label>
            <input
              type="text"
              required
              value={newFormName}
              onChange={(e) => setNewFormName(e.target.value)}
              placeholder="例如：Distributor Application"
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">表单标识（英文）</label>
            <input
              type="text"
              value={newFormKey}
              onChange={(e) => setNewFormKey(e.target.value)}
              placeholder="例如：distributor"
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm font-mono"
            />
          </div>
          <button
            type="submit"
            disabled={saving}
            className="rounded-lg bg-blue-600 px-4 py-2 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
          >
            确认新建
          </button>
        </form>
      )}

      {activeForm && (
        <form onSubmit={handleSaveDraft} className="rounded-xl bg-white border border-slate-200 p-6 space-y-5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <span className="font-mono text-xs text-slate-500">formKey: {activeForm.formKey}</span>
              <span className="ml-3 text-xs text-slate-500">
                状态：{activeForm.publishStatus === 'PUBLISHED' ? `已发布 v${activeForm.publishedVersionNo}` : '未发布'}
                {activeForm.lastPublishedTime ? ` · ${formatUtcTime(activeForm.lastPublishedTime)}` : ''}
              </span>
            </div>
            <div className="flex items-center gap-2">
              <button
                type="submit"
                disabled={saving}
                className="rounded-md border border-slate-300 px-3.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50 cursor-pointer"
              >
                {saving ? '保存中...' : '保存草稿'}
              </button>
              <button
                type="button"
                disabled={publishing}
                onClick={() => void handlePublish()}
                className="rounded-md bg-blue-600 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
              >
                {publishing ? '发布中...' : '发布表单'}
              </button>
            </div>
          </div>

          <div className="max-w-md">
            <label className="block text-xs font-medium text-slate-700 mb-1">表单标题 *</label>
            <input
              type="text"
              required
              maxLength={128}
              value={formName}
              onChange={(e) => setFormName(e.target.value)}
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
          </div>

          <div className="space-y-3">
            <div className="flex items-center justify-between">
              <div className="text-sm font-medium text-slate-800">自定义字段（基础字段含姓名/邮箱/留言）</div>
              <button
                type="button"
                onClick={addField}
                className="rounded-md border border-blue-300 px-2.5 py-1 text-xs font-medium text-blue-700 hover:bg-blue-50 cursor-pointer"
              >
                + 添加字段
              </button>
            </div>

            {fields.length === 0 ? (
              <div className="rounded-lg border border-dashed border-slate-300 py-8 text-center text-xs text-slate-500">
                暂无额外自定义字段
              </div>
            ) : (
              <div className="space-y-3">
                {fields.map((field, idx) => (
                  <div
                    key={idx}
                    className="rounded-lg border border-slate-200 bg-slate-50 p-3 grid grid-cols-1 md:grid-cols-12 gap-2.5 items-end"
                  >
                    <div className="md:col-span-2">
                      <label className="block text-[11px] text-slate-600 mb-1">字段键 *</label>
                      <input
                        type="text"
                        required
                        value={field.key}
                        onChange={(e) => updateField(idx, { key: e.target.value })}
                        className="w-full rounded border border-slate-300 bg-white px-2 py-1.5 text-xs font-mono"
                      />
                    </div>
                    <div className="md:col-span-3">
                      <label className="block text-[11px] text-slate-600 mb-1">显示标签 *</label>
                      <input
                        type="text"
                        required
                        value={field.label}
                        onChange={(e) => updateField(idx, { label: e.target.value })}
                        className="w-full rounded border border-slate-300 bg-white px-2 py-1.5 text-xs"
                      />
                    </div>
                    <div className="md:col-span-2">
                      <label className="block text-[11px] text-slate-600 mb-1">类型</label>
                      <select
                        value={field.type}
                        onChange={(e) =>
                          updateField(idx, { type: e.target.value as FormFieldDefinition['type'] })
                        }
                        className="w-full rounded border border-slate-300 bg-white px-2 py-1.5 text-xs"
                      >
                        {FIELD_TYPES.map((t) => (
                          <option key={t.value} value={t.value}>
                            {t.label}
                          </option>
                        ))}
                      </select>
                    </div>
                    <div className="md:col-span-3">
                      <label className="block text-[11px] text-slate-600 mb-1">
                        {field.type === 'SELECT' ? '选项（逗号分隔）*' : '占位文案'}
                      </label>
                      {field.type === 'SELECT' ? (
                        <input
                          type="text"
                          required
                          value={(field.options || []).join(', ')}
                          onChange={(e) =>
                            updateField(idx, {
                              options: e.target.value
                                .split(/[,，]/)
                                .map((s) => s.trim())
                                .filter(Boolean),
                            })
                          }
                          placeholder="Option A, Option B"
                          className="w-full rounded border border-slate-300 bg-white px-2 py-1.5 text-xs"
                        />
                      ) : (
                        <input
                          type="text"
                          value={field.placeholder || ''}
                          onChange={(e) => updateField(idx, { placeholder: e.target.value })}
                          className="w-full rounded border border-slate-300 bg-white px-2 py-1.5 text-xs"
                        />
                      )}
                    </div>
                    <div className="md:col-span-2 flex items-center justify-between gap-2 pb-1">
                      <label className="inline-flex items-center gap-1 text-xs text-slate-700 cursor-pointer">
                        <input
                          type="checkbox"
                          checked={field.required}
                          onChange={(e) => updateField(idx, { required: e.target.checked })}
                        />
                        <span>必填</span>
                      </label>
                      <button
                        type="button"
                        onClick={() => removeField(idx)}
                        className="text-xs text-rose-600 hover:text-rose-800 cursor-pointer"
                      >
                        删除
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </form>
      )}
    </div>
  );
}
