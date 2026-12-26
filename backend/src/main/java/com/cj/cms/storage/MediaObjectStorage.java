package com.cj.cms.storage;

import java.util.Optional;

/**
 * 媒体对象存储统一接口（Issue #78）：
 * 严格隔离私有桶（原图与草稿派生图，永不公开）与已发布展示图桶（按站点与不可变版本受控分发）。
 */
public interface MediaObjectStorage {

    /** 写入私有对象（原图或未发布派生图） */
    void putPrivateObject(String key, byte[] bytes, String contentType, StorageCallContext ctx);

    /** 读取私有对象 */
    Optional<byte[]> getPrivateObject(String key, StorageCallContext ctx);

    /** 判断私有对象是否存在 */
    boolean existsPrivateObject(String key, StorageCallContext ctx);

    /** 删除私有对象（失败回滚或清理） */
    void deletePrivateObject(String key, StorageCallContext ctx);

    /** 写入已发布展示图对象（独立公开展示桶，仅存放按站点与版本生成的派生展示图） */
    void putPublicDisplayObject(String key, byte[] bytes, String contentType, StorageCallContext ctx);

    /** 读取已发布展示图对象 */
    Optional<byte[]> getPublicDisplayObject(String key, StorageCallContext ctx);

    /** 判断已发布展示图对象是否存在 */
    boolean existsPublicDisplayObject(String key, StorageCallContext ctx);

    /** 删除已发布展示图对象（撤图、下架、换绑或版本替换时立即撤销） */
    void deletePublicDisplayObject(String key, StorageCallContext ctx);
}
