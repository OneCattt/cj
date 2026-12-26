import { revalidatePath, revalidateTag } from 'next/cache';
import { NextRequest, NextResponse } from 'next/server';
import { evictSiteCacheEntries, getRevalidateSecret } from '../../../lib/public-site';

export const dynamic = 'force-dynamic';

interface RevalidatePayload {
  siteId?: string;
  targetEpoch?: number;
  reason?: string;
  paths?: string[];
}

/**
 * 内部按需缓存刷新入口（Issue #79）：
 * 仅允许携带有效 X-Revalidate-Secret 的后端回调触发，
 * 按站点与受影响路径清理 Next.js Data Cache 与进程内版本缓存，绝不以旧版本覆盖新版本。
 */
export async function POST(request: NextRequest) {
  const expectedSecret = getRevalidateSecret();
  const providedSecret = request.headers.get('x-revalidate-secret') || '';
  if (!expectedSecret || providedSecret !== expectedSecret) {
    return NextResponse.json({ code: 401, message: 'Unauthorized revalidation request' }, { status: 401 });
  }

  let body: RevalidatePayload;
  try {
    body = (await request.json()) as RevalidatePayload;
  } catch {
    return NextResponse.json({ code: 400, message: 'Invalid JSON body' }, { status: 400 });
  }

  const siteId = String(body.siteId || '').trim();
  if (!siteId) {
    return NextResponse.json({ code: 400, message: 'siteId is required' }, { status: 400 });
  }
  const targetEpoch = typeof body.targetEpoch === 'number' && Number.isFinite(body.targetEpoch)
    ? body.targetEpoch
    : 0;
  const paths = Array.isArray(body.paths) ? body.paths.filter((p): p is string => typeof p === 'string' && p.startsWith('/')) : ['/'];

  // 1. 清理进程内版本缓存中低于 targetEpoch 的旧条目（保留更新 epoch，防止旧任务晚到覆盖）
  const evictedCount = evictSiteCacheEntries(siteId, targetEpoch);

  // 2. 触发 Next.js 按标签与路径刷新
  try {
    revalidateTag(`site:${siteId}`);
    for (const p of paths) {
      revalidatePath(p);
    }
  } catch {
    // 某些非路由上下文中 revalidateTag 可能不可用，cacheEpoch 隔离已保障新版本原子切换
  }

  return NextResponse.json({
    code: 0,
    message: 'ok',
    data: {
      siteId,
      targetEpoch,
      reason: body.reason || '',
      evictedCount,
      revalidatedPaths: paths,
    },
  });
}
