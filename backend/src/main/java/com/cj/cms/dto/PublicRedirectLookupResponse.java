package com.cj.cms.dto;

/**
 * 公开访问路径重定向解析视图对象（Issue #27）。
 */
public class PublicRedirectLookupResponse {

    /** 匹配的源路径 */
    private String sourcePath;

    /** 跳转目标路径或外部 URL */
    private String targetPath;

    /** HTTP 状态码：301 或 302 */
    private int statusCode;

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
}
