'use client';

import { FormEvent, useState } from 'react';
import type { ApiResponse, SubmitInquiryRequest, SubmitInquiryResponse } from '@cj/shared';

interface ProductInquiryFormProps {
  productSlug: string;
  productName: string;
  productModelNo?: string;
  primaryColor: string;
}

const VISITOR_STORAGE_KEY = 'cj_storefront_visitor_key';
const REQUEST_TIMEOUT_MS = 15000;

function createSubmissionKey(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return `inq_${crypto.randomUUID()}`;
  }
  return `inq_${Date.now()}_${Math.random().toString(36).slice(2, 10)}`;
}

function getOrCreateVisitorKey(): string {
  if (typeof window === 'undefined') return '';
  try {
    const existing = window.localStorage.getItem(VISITOR_STORAGE_KEY);
    if (existing) return existing;
    const generated =
      typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
        ? `v_${crypto.randomUUID().replace(/-/g, '').slice(0, 20)}`
        : `v_${Date.now()}_${Math.random().toString(36).slice(2, 10)}`;
    window.localStorage.setItem(VISITOR_STORAGE_KEY, generated);
    return generated;
  } catch {
    return '';
  }
}

export function ProductInquiryForm({
  productSlug,
  productName,
  productModelNo,
  primaryColor,
}: ProductInquiryFormProps) {
  const [buyerName, setBuyerName] = useState('');
  const [buyerEmail, setBuyerEmail] = useState('');
  const [buyerCompany, setBuyerCompany] = useState('');
  const [buyerPhone, setBuyerPhone] = useState('');
  const [quantity, setQuantity] = useState('');
  const [message, setMessage] = useState('');

  // 同一笔提交在失败/超时重试期间复用相同幂等键；提交成功后轮换新键使下一次主动提交成为独立询盘
  const [submissionKey, setSubmissionKey] = useState<string>(() => createSubmissionKey());
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [submittedResult, setSubmittedResult] = useState<SubmitInquiryResponse | null>(null);

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    if (submitting) return;

    setSubmitting(true);
    setErrorMessage(null);

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);

    try {
      const currentUrl = typeof window !== 'undefined' ? window.location.href : '';
      const currentPath =
        typeof window !== 'undefined'
          ? `${window.location.pathname}${window.location.search}`
          : `/products/${productSlug}`;
      const params =
        typeof window !== 'undefined'
          ? new URLSearchParams(window.location.search)
          : new URLSearchParams();

      const payload: SubmitInquiryRequest = {
        submissionKey,
        productSlug,
        buyerName: buyerName.trim(),
        buyerEmail: buyerEmail.trim(),
        buyerCompany: buyerCompany.trim() || undefined,
        buyerPhone: buyerPhone.trim() || undefined,
        quantity: quantity.trim() || undefined,
        message: message.trim(),
        sourcePageUrl: currentUrl.slice(0, 512),
        sourcePath: currentPath.slice(0, 255),
        utmSource: params.get('utm_source') || undefined,
        utmMedium: params.get('utm_medium') || undefined,
        utmCampaign: params.get('utm_campaign') || undefined,
        referrerUrl:
          typeof document !== 'undefined' && document.referrer
            ? document.referrer.slice(0, 512)
            : undefined,
        visitorKey: getOrCreateVisitorKey() || undefined,
      };

      const res = await fetch('/api/public/inquiries', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
        signal: controller.signal,
      });

      const body = (await res.json().catch(() => null)) as ApiResponse<SubmitInquiryResponse> | null;
      if (!res.ok || !body || body.code !== 0 || !body.data) {
        // 写入失败：保留输入内容与当前 submissionKey，不显示任何成功提示
        setSubmittedResult(null);
        setErrorMessage(body?.message || `Unable to submit inquiry (${res.status}). Please retry.`);
        return;
      }

      // 提交成功：展示确认信息，清空表单并轮换新幂等键，以便买家下次主动提交生成独立询盘
      setSubmittedResult(body.data);
      setBuyerName('');
      setBuyerEmail('');
      setBuyerCompany('');
      setBuyerPhone('');
      setQuantity('');
      setMessage('');
      setSubmissionKey(createSubmissionKey());
    } catch (err) {
      setSubmittedResult(null);
      if (err instanceof Error && err.name === 'AbortError') {
        setErrorMessage('Request timed out. Your message is preserved—please tap Submit again to retry.');
      } else {
        setErrorMessage('Network error. Your message is preserved—please try again.');
      }
    } finally {
      clearTimeout(timer);
      setSubmitting(false);
    }
  }

  const inputStyle: React.CSSProperties = {
    width: '100%',
    minHeight: '42px',
    borderRadius: '8px',
    border: '1px solid #cbd5e1',
    padding: '10px 12px',
    fontSize: '0.95rem',
    backgroundColor: '#ffffff',
    color: '#0f172a',
    outline: 'none',
  };

  return (
    <section
      id="inquiry-form"
      style={{
        marginTop: '32px',
        border: '1px solid #e2e8f0',
        borderRadius: '14px',
        backgroundColor: '#f8fafc',
        padding: '20px',
      }}
    >
      <div style={{ marginBottom: '16px' }}>
        <h2 style={{ margin: 0, fontSize: '1.2rem', fontWeight: 700, color: '#0f172a' }}>
          Request a Quote
        </h2>
        <div style={{ marginTop: '4px', fontSize: '0.85rem', color: '#475569' }}>
          {productName}
          {productModelNo ? ` (${productModelNo})` : ''}
        </div>
      </div>

      {submittedResult && (
        <div
          role="status"
          data-inquiry-id={submittedResult.inquiryId}
          style={{
            marginBottom: '16px',
            borderRadius: '10px',
            border: '1px solid #a7f3d0',
            backgroundColor: '#ecfdf5',
            padding: '14px 16px',
            color: '#065f46',
            fontSize: '0.9rem',
          }}
        >
          <div style={{ fontWeight: 600 }}>Inquiry submitted successfully</div>
          <div style={{ marginTop: '4px', fontSize: '0.82rem' }}>
            Reference ID: <code>{submittedResult.inquiryId}</code>
          </div>
        </div>
      )}

      {errorMessage && (
        <div
          role="alert"
          style={{
            marginBottom: '16px',
            borderRadius: '10px',
            border: '1px solid #fecaca',
            backgroundColor: '#fef2f2',
            padding: '12px 14px',
            color: '#b91c1c',
            fontSize: '0.88rem',
          }}
        >
          {errorMessage}
        </div>
      )}

      <form onSubmit={handleSubmit} style={{ display: 'grid', gap: '12px' }}>
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '12px' }}>
          <div>
            <label htmlFor="inq-name" style={{ display: 'block', fontSize: '0.82rem', fontWeight: 600, color: '#334155', marginBottom: '4px' }}>
              Name *
            </label>
            <input
              id="inq-name"
              name="buyerName"
              type="text"
              required
              maxLength={120}
              autoComplete="name"
              value={buyerName}
              onChange={(e) => setBuyerName(e.target.value)}
              placeholder="Your name"
              style={inputStyle}
            />
          </div>

          <div>
            <label htmlFor="inq-email" style={{ display: 'block', fontSize: '0.82rem', fontWeight: 600, color: '#334155', marginBottom: '4px' }}>
              Email *
            </label>
            <input
              id="inq-email"
              name="buyerEmail"
              type="email"
              inputMode="email"
              required
              maxLength={160}
              autoComplete="email"
              value={buyerEmail}
              onChange={(e) => setBuyerEmail(e.target.value)}
              placeholder="buyer@company.com"
              style={inputStyle}
            />
          </div>
        </div>

        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(160px, 1fr))', gap: '12px' }}>
          <div>
            <label htmlFor="inq-company" style={{ display: 'block', fontSize: '0.82rem', fontWeight: 600, color: '#334155', marginBottom: '4px' }}>
              Company
            </label>
            <input
              id="inq-company"
              name="buyerCompany"
              type="text"
              maxLength={160}
              autoComplete="organization"
              value={buyerCompany}
              onChange={(e) => setBuyerCompany(e.target.value)}
              placeholder="Company name"
              style={inputStyle}
            />
          </div>

          <div>
            <label htmlFor="inq-phone" style={{ display: 'block', fontSize: '0.82rem', fontWeight: 600, color: '#334155', marginBottom: '4px' }}>
              Phone / WhatsApp
            </label>
            <input
              id="inq-phone"
              name="buyerPhone"
              type="tel"
              inputMode="tel"
              maxLength={64}
              autoComplete="tel"
              value={buyerPhone}
              onChange={(e) => setBuyerPhone(e.target.value)}
              placeholder="+1 555-0100"
              style={inputStyle}
            />
          </div>

          <div>
            <label htmlFor="inq-qty" style={{ display: 'block', fontSize: '0.82rem', fontWeight: 600, color: '#334155', marginBottom: '4px' }}>
              Quantity
            </label>
            <input
              id="inq-qty"
              name="quantity"
              type="text"
              maxLength={64}
              value={quantity}
              onChange={(e) => setQuantity(e.target.value)}
              placeholder="e.g. 50 sets"
              style={inputStyle}
            />
          </div>
        </div>

        <div>
          <label htmlFor="inq-message" style={{ display: 'block', fontSize: '0.82rem', fontWeight: 600, color: '#334155', marginBottom: '4px' }}>
            Message *
          </label>
          <textarea
            id="inq-message"
            name="message"
            rows={4}
            required
            maxLength={5000}
            value={message}
            onChange={(e) => setMessage(e.target.value)}
            placeholder="Share your target specifications, quantity, or destination port..."
            style={{ ...inputStyle, minHeight: '104px', resize: 'vertical' }}
          />
        </div>

        <div>
          <button
            type="submit"
            disabled={submitting}
            style={{
              width: '100%',
              minHeight: '44px',
              borderRadius: '8px',
              border: 'none',
              backgroundColor: primaryColor,
              color: '#ffffff',
              fontSize: '0.96rem',
              fontWeight: 600,
              cursor: submitting ? 'not-allowed' : 'pointer',
              opacity: submitting ? 0.65 : 1,
            }}
          >
            {submitting ? 'Submitting...' : errorMessage ? 'Retry Submit' : 'Submit Inquiry'}
          </button>
        </div>
      </form>
    </section>
  );
}
