package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 新增页面路径重定向规则请求参数（Issue #27）。
 */
public class CreateSiteRedirectRequest {

    /** 源路径（如 /old-products），非空 */
    @NotBlank(message = "请输入源路径")
    @Size(max = 255, message = "源路径长度不能超过 255 个字符")
    private String sourcePath;

    /** 目标路径（如 /products 或安全外部 URL），非空 */
    @NotBlank(message = "请输入目标路径")
    @Size(max = 255, message = "目标路径长度不能超过 255 个字符")
    private String targetPath;

    /** HTTP 状态码：仅支持 301（永久）或 302（临时），默认 301 */
    private int statusCode = 301;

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
