package com.cj.cms.storage;

import java.util.UUID;

/**
 * 对象存储外部调用诊断上下文（关联请求 traceId、工作空间、站点与素材 ID，不含任何密钥或签名，Issue #78）。
 */
public record StorageCallContext(
        String traceId,
        Long workspaceId,
        Long siteId,
        Long assetId,
        String operation
) {
    /** 创建带随机 traceId 的调用上下文 */
    public static StorageCallContext of(Long workspaceId, Long siteId, Long assetId, String operation) {
        return new StorageCallContext(UUID.randomUUID().toString().replace("-", ""), workspaceId, siteId, assetId, operation);
    }
}
