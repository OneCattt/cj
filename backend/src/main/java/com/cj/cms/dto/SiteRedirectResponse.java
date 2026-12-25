package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 站点路径重定向规则视图对象（Issue #27）。
 */
public class SiteRedirectResponse {

    /** 重定向主键 ID */
    private String id;

    /** 所属站点 ID */
    private String siteId;

    /** 源路径 */
    private String sourcePath;

    /** 目标路径 */
    private String targetPath;

    /** HTTP 状态码：301 或 302 */
    private int statusCode;

    /** 创建时间（UTC） */
    private LocalDateTime createTime;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getSiteId() {
        return siteId;
    }

    public void setSiteId(String siteId) {
        this.siteId = siteId;
    }

    public String getSourcePath() {
        return sourcePath;
    }

    public void setSourcePath(String sourcePath) {
        this.sourcePath = sourcePath;
    }

    public String getTargetPath() {
        return targetPath;
    }

    public void setTargetPath(String targetPath) {
        this.targetPath = targetPath;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public void setStatusCode(int statusCode) {
        this.statusCode = statusCode;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }
}
