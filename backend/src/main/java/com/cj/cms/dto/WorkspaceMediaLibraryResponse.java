package com.cj.cms.dto;

import java.util.List;

/**
 * 工作空间共享素材库查询响应（Issue #19 · Q42、Q53、Q54、Q55）。
 */
public class WorkspaceMediaLibraryResponse {

    /** 当前工作空间已用存储字节数（仅统计原图，不含派生压缩图） */
    private long usedStorageBytes;

    /** 当前工作空间共享存储上限字节数（默认 5 GB） */
    private long maxStorageBytes;

    /** 当前工作空间内已使用的文件夹名称列表 */
    private List<String> folders;

    /** 符合筛选条件的素材条目列表 */
    private List<MediaAssetResponse> items;

    public long getUsedStorageBytes() {
        return usedStorageBytes;
    }

    public void setUsedStorageBytes(long usedStorageBytes) {
        this.usedStorageBytes = usedStorageBytes;
    }

    public long getMaxStorageBytes() {
        return maxStorageBytes;
    }

    public void setMaxStorageBytes(long maxStorageBytes) {
        this.maxStorageBytes = maxStorageBytes;
    }

    public List<String> getFolders() {
        return folders;
    }

    public void setFolders(List<String> folders) {
        this.folders = folders;
    }

    public List<MediaAssetResponse> getItems() {
        return items;
    }

    public void setItems(List<MediaAssetResponse> items) {
        this.items = items;
    }
}
