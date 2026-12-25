package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 修改站点页面访问路径的请求参数（Issue #27）。
 */
public class UpdatePagePathRequest {

    /** 新的页面访问路径（以 / 开头，同站点内唯一且不得与重定向源路径冲突），非空 */
    @NotBlank(message = "请输入页面路径")
    @Size(max = 255, message = "页面路径长度不能超过 255 个字符")
    private String path;

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }
}
