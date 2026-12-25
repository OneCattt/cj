import { useCallback, useEffect, useState } from 'react';
import {
  ApiError,
  apiRequest,
  EmailDeliveryItem,
  formatUtcTime,
  NotificationCenterResponse,
  NotificationItem,
} from '@cj/shared';

interface NotificationCenterPanelProps {
  token: string;
  onAuthExpired: () => void;
  onOpenInquiry?: () => void;
}

const EMAIL_STATUS_META: Record<string, { text: string; className: string }> = {
  SENT: { text: '已发送', className: 'bg-emerald-50 text-emerald-700' },
  FAILED: { text: '发送失败', className: 'bg-rose-50 text-rose-700' },
  PENDING: { text: '待发送', className: 'bg-amber-50 text-amber-700' },
};

export function NotificationCenterPanel({
  token,
  onAuthExpired,
  onOpenInquiry,
}: NotificationCenterPanelProps) {
  const [data, setData] = useState<NotificationCenterResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [retryingId, setRetryingId] = useState<string | null>(null);
  const [retryingAll, setRetryingAll] = useState(false);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  const loadCenter = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await apiRequest<NotificationCenterResponse>('/api/workspace/notifications', { token });
      setData(res.data);
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setError(err instanceof Error ? err.message : '加载通知中心失败');
    } finally {
      setLoading(false);
    }
  }, [token, onAuthExpired]);

  useEffect(() => {
    void loadCenter();
  }, [loadCenter]);

  async function handleMarkRead(item: NotificationItem) {
    if (item.read) {
      if (item.sourceType === 'INQUIRY' && onOpenInquiry) onOpenInquiry();
      return;
    }
    try {
      const res = await apiRequest<NotificationItem>(`/api/workspace/notifications/${item.id}/read`, {
        method: 'PATCH',
        token,
      });
      setData((prev) =>
        prev
          ? {
              ...prev,
              unreadCount: Math.max(0, prev.unreadCount - 1),
              notifications: prev.notifications.map((n) => (n.id === res.data.id ? res.data : n)),
            }
          : prev
      );
      if (item.sourceType === 'INQUIRY' && onOpenInquiry) onOpenInquiry();
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) onAuthExpired();
    }
  }

  async function handleRetryTask(task: EmailDeliveryItem) {
    setRetryingId(task.id);
    setFeedback(null);
    try {
      const res = await apiRequest<EmailDeliveryItem>(
        `/api/workspace/notifications/email-tasks/${task.id}/retry`,
        { method: 'POST', token }
      );
      await loadCenter();
      setFeedback({
        type: res.data.status === 'SENT' ? 'success' : 'error',
        text:
          res.data.status === 'SENT'
            ? `已补发邮件至 ${res.data.recipientEmail}`
            : `补发失败：${res.data.lastErrorMessage || '请检查 SMTP 邮件配置'}`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '补发失败',
      });
    } finally {
      setRetryingId(null);
    }
  }

  async function handleRetryAllFailed() {
    setRetryingAll(true);
    setFeedback(null);
    try {
      const res = await apiRequest<EmailDeliveryItem[]>(
        '/api/workspace/notifications/email-tasks/retry-failed',
        { method: 'POST', token }
      );
      await loadCenter();
      const sentCount = res.data.filter((item) => item.status === 'SENT').length;
      const failCount = res.data.length - sentCount;
      setFeedback({
        type: failCount === 0 ? 'success' : 'error',
        text: `批量补发完成：成功 ${sentCount} 条，失败 ${failCount} 条`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '批量补发失败',
      });
    } finally {
      setRetryingAll(false);
    }
  }

  if (error) {
    return (
      <div className="rounded-xl bg-amber-50 border border-amber-200 p-6 text-sm text-amber-900">
        {error}
      </div>
    );
  }

  return (
    <div className="space-y-5">
      {feedback && (
        <div
          className={`rounded-lg px-4 py-3 text-sm border flex items-center justify-between ${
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

      {/* 站内通知 */}
      <section className="rounded-xl bg-white border border-slate-200 overflow-hidden">
        <div className="px-5 py-3.5 border-b border-slate-200 flex items-center justify-between">
          <div className="flex items-center gap-2">
            <h2 className="text-base font-semibold text-slate-900">站内通知</h2>
            {data && data.unreadCount > 0 && (
              <span className="rounded-full bg-blue-600 px-2 py-0.5 text-xs font-medium text-white">
                {data.unreadCount} 未读
              </span>
            )}
          </div>
          <button
            type="button"
            onClick={() => void loadCenter()}
            disabled={loading}
            className="rounded border border-slate-300 px-3 py-1 text-xs text-slate-700 hover:bg-slate-50 cursor-pointer"
          >
            刷新
          </button>
        </div>

        {loading && !data ? (
          <div className="py-10 text-center text-sm text-slate-500">加载通知...</div>
        ) : !data || data.notifications.length === 0 ? (
          <div className="py-10 text-center text-sm text-slate-500">暂无站内通知</div>
        ) : (
          <ul className="divide-y divide-slate-100">
            {data.notifications.map((item) => (
              <li key={item.id} className="px-5 py-3.5 flex flex-wrap items-start justify-between gap-3">
                <div className="min-w-0 flex-1">
                  <div className="flex items-center gap-2">
                    {!item.read && <span className="w-2 h-2 rounded-full bg-blue-600 shrink-0" />}
                    <span className="text-sm font-medium text-slate-900">{item.title}</span>
                    <code className="text-[11px] text-slate-400">
                      {item.sourceType}#{item.sourceId}
                    </code>
                  </div>
                  <div className="mt-1 text-xs text-slate-600">{item.content}</div>
                  <div className="mt-1 text-[11px] text-slate-400">{formatUtcTime(item.createTime)}</div>
                </div>
                <button
                  type="button"
                  onClick={() => void handleMarkRead(item)}
                  className="rounded border border-slate-300 px-2.5 py-1 text-xs text-slate-700 hover:bg-slate-50 cursor-pointer shrink-0"
                >
                  {item.sourceType === 'INQUIRY' ? '核对询盘' : item.read ? '已读' : '标为已读'}
                </button>
              </li>
            ))}
          </ul>
        )}
      </section>

      {/* 邮件提醒投递与补发 */}
      <section className="rounded-xl bg-white border border-slate-200 overflow-hidden">
        <div className="px-5 py-3.5 border-b border-slate-200 flex items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <h2 className="text-base font-semibold text-slate-900">邮件提醒投递记录</h2>
            {data && data.failedEmailCount > 0 && (
              <span className="rounded-full bg-rose-50 px-2.5 py-0.5 text-xs font-medium text-rose-700">
                {data.failedEmailCount} 条待补发
              </span>
            )}
          </div>
          {data && data.failedEmailCount > 0 && (
            <button
              type="button"
              disabled={retryingAll}
              onClick={() => void handleRetryAllFailed()}
              className="rounded-md bg-blue-600 px-3 py-1 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
            >
              {retryingAll ? '补发中...' : '全部补发'}
            </button>
          )}
        </div>

        {!data || data.emailDeliveries.length === 0 ? (
          <div className="py-10 text-center text-sm text-slate-500">暂无邮件投递记录</div>
        ) : (
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-medium text-slate-500">
                <tr>
                  <th className="px-5 py-3">关联事件</th>
                  <th className="px-5 py-3">收件邮箱</th>
                  <th className="px-5 py-3">状态</th>
                  <th className="px-5 py-3">尝试 / 失败原因</th>
                  <th className="px-5 py-3 text-right">操作</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200 bg-white">
                {data.emailDeliveries.map((task) => {
                  const meta = EMAIL_STATUS_META[task.status] || {
                    text: task.status,
                    className: 'bg-slate-100 text-slate-600',
                  };
                  return (
                    <tr key={task.id}>
                      <td className="px-5 py-3 text-xs">
                        <div className="font-medium text-slate-900">{task.subject}</div>
                        <div className="font-mono text-[11px] text-slate-400">
                          {task.sourceType}#{task.sourceId}
                        </div>
                      </td>
                      <td className="px-5 py-3 text-xs text-slate-700">{task.recipientEmail || '-'}</td>
                      <td className="px-5 py-3 text-xs">
                        <span className={`rounded-full px-2 py-0.5 font-medium ${meta.className}`}>
                          {meta.text}
                        </span>
                      </td>
                      <td className="px-5 py-3 text-xs text-slate-600 max-w-xs break-all">
                        <div>第 {task.attemptCount} 次 · {task.lastDurationMs} ms</div>
                        {task.lastErrorMessage && (
                          <div className="mt-0.5 text-rose-600">{task.lastErrorMessage}</div>
                        )}
                      </td>
                      <td className="px-5 py-3 text-right">
                        {task.status !== 'SENT' && (
                          <button
                            type="button"
                            disabled={retryingId === task.id}
                            onClick={() => void handleRetryTask(task)}
                            className="rounded border border-blue-300 px-2.5 py-1 text-xs font-medium text-blue-700 hover:bg-blue-50 disabled:opacity-50 cursor-pointer"
                          >
                            {retryingId === task.id ? '补发中...' : '补发邮件'}
                          </button>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
