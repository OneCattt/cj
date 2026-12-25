package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 单项内容（页面/产品/文章）历史版本列表条目视图对象（Issue #29）。
 */
public class ContentVersionItemResponse {

    /** 版本快照 ID */
    private String id;

    /** 版本号 */
    private int versionNo;

    /** 当时标题或名称快照 */
    private String title;

    /** 当时路径或 slug 快照 */
    private String pathOrSlug;

    /** 是否为当前线上生效版本 */
    private boolean currentOnline;

    /** 发布时间（UTC） */
    private LocalDateTime createTime;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public int getVersionNo() { return versionNo; }
    public void setVersionNo(int versionNo) { this.versionNo = versionNo; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getPathOrSlug() { return pathOrSlug; }
    public void setPathOrSlug(String pathOrSlug) { this.pathOrSlug = pathOrSlug; }
    public boolean isCurrentOnline() { return currentOnline; }
    public void setCurrentOnline(boolean currentOnline) { this.currentOnline = currentOnline; }
    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
}
