import { FormEvent, useCallback, useEffect, useState } from 'react';
import {
  ApiError,
  apiRequest,
  formatUtcTime,
  parseSiteBrandConfig,
  SiteBrandSettingsResponse,
  UpdateSiteBrandRequest,
} from '@cj/shared';

interface SiteBrandPanelProps {
  token: string;
  siteId: string;
  onAuthExpired: () => void;
  onChanged?: () => Promise<boolean>;
}

export function SiteBrandPanel({ token, siteId, onAuthExpired, onChanged }: SiteBrandPanelProps) {
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [publishing, setPublishing] = useState(false);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  const [brandName, setBrandName] = useState('');
  const [logoUrl, setLogoUrl] = useState('');
  const [copyrightText, setCopyrightText] = useState('');
  const [contactEmail, setContactEmail] = useState('');
  const [contactPhone, setContactPhone] = useState('');
  const [whatsapp, setWhatsapp] = useState('');
  const [address, setAddress] = useState('');
  const [defaultLanguage, setDefaultLanguage] = useState('en');
  const [timezone, setTimezone] = useState('Asia/Shanghai');
  const [publishedBrandJson, setPublishedBrandJson] = useState<string | null>(null);
  const [updateTime, setUpdateTime] = useState<string | null | undefined>(null);

  const applyResponse = useCallback((data: SiteBrandSettingsResponse) => {
    const parsed = parseSiteBrandConfig(data.brandDraftJson || data.brandPublishedJson);
    setBrandName(parsed.brandName || data.siteName);
    setLogoUrl(parsed.logoUrl);
    setCopyrightText(parsed.copyrightText);
    setContactEmail(parsed.contactEmail);
    setContactPhone(parsed.contactPhone);
    setWhatsapp(parsed.whatsapp);
    setAddress(parsed.address);
    setDefaultLanguage(data.defaultLanguage || 'en');
    setTimezone(data.timezone || 'Asia/Shanghai');
    setPublishedBrandJson(data.brandPublishedJson);
    setUpdateTime(data.updateTime);
  }, []);

  const loadSettings = useCallback(async () => {
    setLoading(true);
    try {
      const res = await apiRequest<SiteBrandSettingsResponse>(`/api/workspace/sites/${siteId}/brand`, {
        token,
      });
      applyResponse(res.data);
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '加载站点品牌设置失败' });
    } finally {
      setLoading(false);
    }
  }, [token, siteId, applyResponse, onAuthExpired]);

  useEffect(() => {
    void loadSettings();
  }, [loadSettings]);

  async function handleSaveDraft(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setFeedback(null);
    try {
      const payload: UpdateSiteBrandRequest = {
        brandName: brandName.trim(),
        logoUrl: logoUrl.trim(),
        copyrightText: copyrightText.trim(),
        contactEmail: contactEmail.trim(),
        contactPhone: contactPhone.trim(),
        whatsapp: whatsapp.trim(),
        address: address.trim(),
        defaultLanguage: defaultLanguage.trim(),
        timezone: timezone.trim(),
      };
      const res = await apiRequest<SiteBrandSettingsResponse>(`/api/workspace/sites/${siteId}/brand`, {
        method: 'PUT',
        token,
        body: payload,
      });
      applyResponse(res.data);
      const refreshed = onChanged ? await onChanged() : true;
      setFeedback({
        type: 'success',
        text: refreshed
          ? '独立站品牌草稿已保存（发布后对访客官网生效）'
          : '草稿已保存；站点信息刷新失败，请手动刷新',
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '保存草稿失败' });
    } finally {
      setSaving(false);
    }
  }

  async function handlePublish() {
    setPublishing(true);
    setFeedback(null);
    try {
      const res = await apiRequest<SiteBrandSettingsResponse>(
        `/api/workspace/sites/${siteId}/brand/publish`,
        { method: 'POST', token }
      );
      applyResponse(res.data);
      const refreshed = onChanged ? await onChanged() : true;
      setFeedback({
        type: 'success',
        text: refreshed
          ? '独立站品牌与联系方式已发布至线上官网'
          : '品牌已发布；站点信息刷新失败，请手动刷新',
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '发布品牌失败' });
    } finally {
      setPublishing(false);
    }
  }

  const publishedConfig = parseSiteBrandConfig(publishedBrandJson);

  return (
    <div className="rounded-xl bg-white border border-slate-200 p-6 space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2.5">
          <h2 className="text-base font-semibold text-slate-900">独立站品牌与联系方式</h2>
          <span
            className={`rounded-full px-2 py-0.5 text-xs font-medium ${
              publishedBrandJson ? 'bg-emerald-50 text-emerald-700' : 'bg-amber-50 text-amber-700'
            }`}
          >
            {publishedBrandJson ? `已发布：${publishedConfig.brandName || '默认名称'}` : '未发布'}
          </span>
        </div>
        <span className="text-xs text-slate-500">更新于 {formatUtcTime(updateTime)}</span>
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
          <button
            type="button"
            onClick={() => setFeedback(null)}
            className="text-xs opacity-70 hover:opacity-100 cursor-pointer"
          >
            关闭
          </button>
        </div>
      )}

      {loading ? (
        <div className="py-10 text-center text-sm text-slate-500">加载中...</div>
      ) : (
        <form onSubmit={handleSaveDraft} className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">独立站品牌名称</label>
            <input
              type="text"
              maxLength={128}
              value={brandName}
              onChange={(e) => setBrandName(e.target.value)}
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">站点 Logo 地址</label>
            <input
              type="text"
              maxLength={512}
              value={logoUrl}
              onChange={(e) => setLogoUrl(e.target.value)}
              placeholder="https://... 或 /media/..."
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none"
            />
          </div>
          <div className="md:col-span-2">
            <label className="block text-xs font-medium text-slate-700 mb-1">页脚版权文案</label>
            <input
              type="text"
              maxLength={255}
              value={copyrightText}
              onChange={(e) => setCopyrightText(e.target.value)}
              placeholder="© 2026 Your Brand Co., Ltd."
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">联系邮箱</label>
            <input
              type="email"
              maxLength={160}
              value={contactEmail}
              onChange={(e) => setContactEmail(e.target.value)}
              placeholder="sales@example.com"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">联系电话</label>
            <input
              type="text"
              maxLength={64}
              value={contactPhone}
              onChange={(e) => setContactPhone(e.target.value)}
              placeholder="+86-571-88888888"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">WhatsApp</label>
            <input
              type="text"
              maxLength={64}
              value={whatsapp}
              onChange={(e) => setWhatsapp(e.target.value)}
              placeholder="+86 13800000000"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">公司地址</label>
            <input
              type="text"
              maxLength={255}
              value={address}
              onChange={(e) => setAddress(e.target.value)}
              placeholder="Ningbo, Zhejiang, China"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">访客站默认语言</label>
            <input
              type="text"
              maxLength={16}
              value={defaultLanguage}
              onChange={(e) => setDefaultLanguage(e.target.value)}
              placeholder="en"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm font-mono focus:border-blue-500 focus:outline-none"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">站点时区</label>
            <input
              type="text"
              maxLength={64}
              value={timezone}
              onChange={(e) => setTimezone(e.target.value)}
              placeholder="Asia/Shanghai"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm font-mono focus:border-blue-500 focus:outline-none"
            />
          </div>
          <div className="md:col-span-2 flex flex-wrap items-center gap-3 pt-2">
            <button
              type="submit"
              disabled={saving}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-800 hover:bg-slate-50 disabled:opacity-50 cursor-pointer"
            >
              {saving ? '保存中...' : '保存草稿'}
            </button>
            <button
              type="button"
              disabled={publishing}
              onClick={() => void handlePublish()}
              className="rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
            >
              {publishing ? '发布中...' : '发布品牌到官网'}
            </button>
          </div>
        </form>
      )}
    </div>
  );
}
