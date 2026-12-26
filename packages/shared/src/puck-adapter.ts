import { BLOCK_CATALOG_MAP } from './block-catalog.js';
import type { EditorDevice, PageBlock, ResponsiveBlockStyles } from './index.js';

/** 暂未适配或历史未知区块类型在 Puck 中的保真占位组件名（绝不静默丢弃，#23） */
export const CJ_LEGACY_BLOCK_TYPE = 'cj-legacy-block';

export interface PuckComponentItem {
  type: string;
  props: Record<string, unknown> & { id: string };
}

export interface PuckPageData {
  root: {
    props: {
      title: string;
      [key: string]: unknown;
    };
  };
  content: PuckComponentItem[];
  zones?: Record<string, PuckComponentItem[]>;
}

const INTERNAL_PROP_KEYS = new Set([
  'id',
  '__cjStyles',
  '__cjExtraProps',
  '__cjLegacyType',
  '__cjOriginalBlock',
]);

function deepClone<T>(value: T): T {
  return JSON.parse(JSON.stringify(value)) as T;
}

function cleanStyles(raw: unknown): ResponsiveBlockStyles | undefined {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return undefined;
  const obj = raw as Record<string, unknown>;
  const out: ResponsiveBlockStyles = {};
  for (const dev of ['desktop', 'tablet', 'mobile'] as const) {
    const d = obj[dev];
    if (d && typeof d === 'object' && !Array.isArray(d)) {
      const cleanedDev: Record<string, unknown> = {};
      for (const [k, v] of Object.entries(d as Record<string, unknown>)) {
        if (v !== undefined) {
          cleanedDev[k] = v;
        }
      }
      if (Object.keys(cleanedDev).length > 0) {
        out[dev] = cleanedDev;
      }
    }
  }
  return Object.keys(out).length > 0 ? out : undefined;
}

/**
 * 将 Puck 预览视口宽度映射为 CJ 三端设备标识（区分预览宽度与实际设备属性，#25）。
 */
export function viewportWidthToDevice(width: number | '100%' | undefined): EditorDevice {
  if (typeof width !== 'number' || !Number.isFinite(width)) return 'desktop';
  if (width <= 480) return 'mobile';
  if (width <= 900) return 'tablet';
  return 'desktop';
}

/**
 * 将单个 CJ PageBlock 无损转换为 Puck ComponentData。
 * - 保留区块 id、type、可编辑属性、三端样式（__cjStyles）与全部业务引用字段（__cjExtraProps，如 productIds/articleSlugs/formKey 等）；
 * - 若区块类型不在已注册集合中，转换为 cj-legacy-block 原样携带 __cjOriginalBlock，绝不静默丢弃（#23、#28、#29）。
 */
export function cjBlockToPuckItem(
  block: PageBlock,
  registeredTypes?: ReadonlySet<string>
): PuckComponentItem {
  const isRegistered = registeredTypes ? registeredTypes.has(block.type) : Boolean(BLOCK_CATALOG_MAP[block.type]);
  if (!isRegistered) {
    return {
      type: CJ_LEGACY_BLOCK_TYPE,
      props: {
        id: block.id,
        __cjLegacyType: block.type,
        __cjOriginalBlock: deepClone(block),
      },
    };
  }

  const catalog = BLOCK_CATALOG_MAP[block.type];
  const editableKeys = new Set((catalog?.fields || []).map((f) => f.key));
  const rawProps = block.props || {};
  const puckProps: Record<string, unknown> & { id: string } = {
    id: block.id,
  };
  const extraProps: Record<string, unknown> = {};

  for (const [k, v] of Object.entries(rawProps)) {
    if (INTERNAL_PROP_KEYS.has(k)) continue;
    if (editableKeys.has(k)) {
      puckProps[k] = v === undefined || v === null ? '' : v;
    } else {
      extraProps[k] = deepClone(v);
    }
  }
  // 补齐目录默认编辑字段的空串初值，便于 Puck 表单展示
  for (const key of editableKeys) {
    if (!(key in puckProps)) {
      puckProps[key] = '';
    }
  }

  if (Object.keys(extraProps).length > 0) {
    puckProps.__cjExtraProps = extraProps;
  }
  const styles = cleanStyles(block.styles);
  if (styles) {
    puckProps.__cjStyles = deepClone(styles);
  }

  return {
    type: block.type,
    props: puckProps,
  };
}

/**
 * 将 CJ 页面标题与区块数组转换为 Puck Data（保持 CJ 页面模型为唯一持久化标准，#23）。
 */
export function cjBlocksToPuckData(
  title: string,
  blocks: PageBlock[],
  registeredTypes?: ReadonlySet<string>
): PuckPageData {
  return {
    root: {
      props: {
        title: title || '',
      },
    },
    content: blocks.map((block) => cjBlockToPuckItem(block, registeredTypes)),
  };
}

/**
 * 将 Puck ComponentData 无损还原为 CJ PageBlock。
 * 保留原始 id、type、全部业务引用（__cjExtraProps）、编辑后字段与三端独立样式（__cjStyles）。
 */
export function puckItemToCjBlock(item: PuckComponentItem): PageBlock {
  if (item.type === CJ_LEGACY_BLOCK_TYPE) {
    const original = item.props?.__cjOriginalBlock as PageBlock | undefined;
    if (original && typeof original === 'object' && typeof original.type === 'string') {
      return {
        ...deepClone(original),
        id: item.props.id || original.id,
      };
    }
    return {
      id: item.props?.id || `legacy-${Math.random().toString(36).slice(2, 8)}`,
      type: String(item.props?.__cjLegacyType || 'unknown'),
      props: {},
    };
  }

  const rawProps = item.props || {};
  const extraProps =
    rawProps.__cjExtraProps && typeof rawProps.__cjExtraProps === 'object' && !Array.isArray(rawProps.__cjExtraProps)
      ? deepClone(rawProps.__cjExtraProps as Record<string, unknown>)
      : {};

  const mergedProps: Record<string, unknown> = { ...extraProps };
  for (const [k, v] of Object.entries(rawProps)) {
    if (INTERNAL_PROP_KEYS.has(k)) continue;
    mergedProps[k] = v;
  }

  const block: PageBlock = {
    id: String(rawProps.id || `${item.type}-${Math.random().toString(36).slice(2, 8)}`),
    type: item.type,
    props: mergedProps,
  };

  const styles = cleanStyles(rawProps.__cjStyles);
  if (styles) {
    block.styles = deepClone(styles);
  }
  return block;
}

/**
 * 将 Puck Data 还原为 CJ 页面标题与区块数组（保持顺序、ID、属性、三端样式和业务引用完全保真）。
 */
export function puckDataToCjBlocks(data: PuckPageData): { title: string; blocks: PageBlock[] } {
  const title = typeof data?.root?.props?.title === 'string' ? data.root.props.title : '';
  const content = Array.isArray(data?.content) ? data.content : [];
  return {
    title,
    blocks: content.map(puckItemToCjBlock),
  };
}
