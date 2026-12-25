'use client';

import { FormEvent, useState } from 'react';
import type { PublicContactFormResponse, SubmitInquiryRequest, SubmitInquiryResponse } from '@cj/shared';

interface ContactFormClientProps {
  title: string;
  submitText: string;
  primaryColor: string;
  contactForm?: PublicContactFormResponse | null;
}

function createSubmissionKey(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return `contact_${crypto.randomUUID().replace(/-/g, '').slice(0, 16)}`;
  }
  return `contact_${Date.now()}_${Math.random().toString(36).slice(2, 10)}`;
}

export function ContactFormClient({
  title,
  submitText,
  primaryColor,
  contactForm,
}: ContactFormClientProps) {
  const [buyerName, setBuyerName] = useState('');
  const [buyerEmail, setBuyerEmail] = useState('');
  const [buyerPhone, setBuyerPhone] = useState('');
  const [buyerCompany, setBuyerCompany] = useState('');
  const [message, setMessage] = useState('');
  const [customValues, setCustomValues] = useState<Record<string, string>>({});
  const [submissionKey, setSubmissionKey] = useState<string>(() => createSubmissionKey());

  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [successId, setSuccessId] = useState<string | null>(null);

  const fields = contactForm?.fields || [];

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setSubmitting(true);
    setErrorMsg(null);
    setSuccessId(null);

    try {
      const url = typeof window !== 'undefined' ? new URL(window.location.href) : null;
      const payload: SubmitInquiryRequest = {
        submissionKey,
        ...(contactForm ? { formKey: contactForm.formKey, customFields: customValues } : {}),
        buyerName: buyerName.trim(),
        buyerEmail: buyerEmail.trim(),
        buyerPhone: buyerPhone.trim() || undefined,
        buyerCompany: buyerCompany.trim() || undefined,
        message: message.trim(),
        sourcePageUrl: url?.href,
        sourcePath: url?.pathname || '/contact',
        utmSource: url?.searchParams.get('utm_source') || undefined,
        utmMedium: url?.searchParams.get('utm_medium') || undefined,
        utmCampaign: url?.searchParams.get('utm_campaign') || undefined,
        referrerUrl: typeof document !== 'undefined' ? document.referrer || undefined : undefined,
      };

      const resp = await fetch('/api/public/inquiries', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      });
      const json = (await resp.json().catch(() => null)) as {
        code?: number;
        message?: string;
        data?: SubmitInquiryResponse;
      } | null;

      if (!resp.ok || !json || json.code !== 0 || !json.data) {
        setErrorMsg(json?.message || 'Submission failed. Please check your input.');
        return;
      }

      setSuccessId(json.data.inquiryId);
      setBuyerName('');
      setBuyerEmail('');
      setBuyerPhone('');
      setBuyerCompany('');
      setMessage('');
      setCustomValues({});
      setSubmissionKey(createSubmissionKey());
    } catch {
      setErrorMsg('Network error. Please retry.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div style={{ maxWidth: '640px', margin: '0 auto' }}>
      <h2 style={{ margin: 0, fontSize: '1.75rem', fontWeight: 700, color: '#0f172a' }}>
        {contactForm?.name || title}
      </h2>

      <form
        onSubmit={handleSubmit}
        data-contact-form={contactForm?.formKey || 'default'}
        style={{
          marginTop: '20px',
          border: '1px solid #e2e8f0',
          borderRadius: '12px',
          padding: '20px',
          backgroundColor: '#f8fafc',
          display: 'grid',
          gap: '12px',
        }}
      >
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '12px' }}>
          <div>
            <label style={{ display: 'block', fontSize: '0.82rem', fontWeight: 600, color: '#334155', marginBottom: '4px' }}>
              Name *
            </label>
            <input
              type="text"
              required
              maxLength={120}
              value={buyerName}
              onChange={(e) => setBuyerName(e.target.value)}
              placeholder="Your name"
              style={{ width: '100%', padding: '10px 12px', borderRadius: '8px', border: '1px solid #cbd5e1', background: '#ffffff', fontSize: '0.92rem' }}
            />
          </div>
          <div>
            <label style={{ display: 'block', fontSize: '0.82rem', fontWeight: 600, color: '#334155', marginBottom: '4px' }}>
              Email *
            </label>
            <input
              type="email"
              required
              maxLength={160}
              value={buyerEmail}
              onChange={(e) => setBuyerEmail(e.target.value)}
              placeholder="you@company.com"
              style={{ width: '100%', padding: '10px 12px', borderRadius: '8px', border: '1px solid #cbd5e1', background: '#ffffff', fontSize: '0.92rem' }}
            />
          </div>
        </div>

        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '12px' }}>
          <div>
            <label style={{ display: 'block', fontSize: '0.82rem', fontWeight: 600, color: '#334155', marginBottom: '4px' }}>
              Company
            </label>
            <input
              type="text"
              maxLength={160}
              value={buyerCompany}
              onChange={(e) => setBuyerCompany(e.target.value)}
              placeholder="Company name"
              style={{ width: '100%', padding: '10px 12px', borderRadius: '8px', border: '1px solid #cbd5e1', background: '#ffffff', fontSize: '0.92rem' }}
            />
          </div>
          <div>
            <label style={{ display: 'block', fontSize: '0.82rem', fontWeight: 600, color: '#334155', marginBottom: '4px' }}>
              Phone / WhatsApp
            </label>
            <input
              type="text"
              maxLength={64}
              value={buyerPhone}
              onChange={(e) => setBuyerPhone(e.target.value)}
              placeholder="+1 ..."
              style={{ width: '100%', padding: '10px 12px', borderRadius: '8px', border: '1px solid #cbd5e1', background: '#ffffff', fontSize: '0.92rem' }}
            />
          </div>
        </div>

        {fields.map((field) => {
          const val = customValues[field.key] || '';
          const setVal = (next: string) => setCustomValues((prev) => ({ ...prev, [field.key]: next }));
          return (
            <div key={field.key}>
              <label style={{ display: 'block', fontSize: '0.82rem', fontWeight: 600, color: '#334155', marginBottom: '4px' }}>
                {field.label}
                {field.required ? ' *' : ''}
              </label>
              {field.type === 'SELECT' ? (
                <select
                  required={field.required}
                  value={val}
                  onChange={(e) => setVal(e.target.value)}
                  style={{ width: '100%', padding: '10px 12px', borderRadius: '8px', border: '1px solid #cbd5e1', background: '#ffffff', fontSize: '0.92rem' }}
                >
                  <option value="">Select...</option>
                  {(field.options || []).map((opt) => (
                    <option key={opt} value={opt}>
                      {opt}
                    </option>
                  ))}
                </select>
              ) : field.type === 'TEXTAREA' ? (
                <textarea
                  required={field.required}
                  rows={3}
                  value={val}
                  onChange={(e) => setVal(e.target.value)}
                  placeholder={field.placeholder || ''}
                  style={{ width: '100%', padding: '10px 12px', borderRadius: '8px', border: '1px solid #cbd5e1', background: '#ffffff', fontSize: '0.92rem' }}
                />
              ) : (
                <input
                  type={field.type === 'EMAIL' ? 'email' : field.type === 'NUMBER' ? 'number' : 'text'}
                  required={field.required}
                  value={val}
                  onChange={(e) => setVal(e.target.value)}
                  placeholder={field.placeholder || ''}
                  style={{ width: '100%', padding: '10px 12px', borderRadius: '8px', border: '1px solid #cbd5e1', background: '#ffffff', fontSize: '0.92rem' }}
                />
              )}
            </div>
          );
        })}

        <div>
          <label style={{ display: 'block', fontSize: '0.82rem', fontWeight: 600, color: '#334155', marginBottom: '4px' }}>
            Message *
          </label>
          <textarea
            required
            rows={4}
            maxLength={5000}
            value={message}
            onChange={(e) => setMessage(e.target.value)}
            placeholder="Tell us about your requirements..."
            style={{ width: '100%', padding: '10px 12px', borderRadius: '8px', border: '1px solid #cbd5e1', background: '#ffffff', fontSize: '0.92rem' }}
          />
        </div>

        {errorMsg && (
          <div style={{ padding: '10px 12px', borderRadius: '8px', background: '#fef2f2', border: '1px solid #fecaca', color: '#b91c1c', fontSize: '0.86rem' }}>
            {errorMsg}
          </div>
        )}

        {successId && (
          <div style={{ padding: '10px 12px', borderRadius: '8px', background: '#ecfdf5', border: '1px solid #a7f3d0', color: '#065f46', fontSize: '0.86rem' }}>
            Inquiry sent (Ref #{successId}). We will contact you shortly.
          </div>
        )}

        <div>
          <button
            type="submit"
            disabled={submitting}
            style={{
              backgroundColor: primaryColor,
              color: '#ffffff',
              border: 'none',
              padding: '11px 22px',
              borderRadius: '8px',
              fontSize: '0.92rem',
              fontWeight: 600,
              cursor: submitting ? 'not-allowed' : 'pointer',
              opacity: submitting ? 0.6 : 1,
            }}
          >
            {submitting ? 'Sending...' : submitText}
          </button>
        </div>
      </form>
    </div>
  );
}
