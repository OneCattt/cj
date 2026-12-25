package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 创建站点产品分类请求参数（Issue #14）。
 */
public class CreateProductCategoryRequest {

    /** 分类名称，非空，长度 1~128 */
    @NotBlank(message = "请输入分类名称")
    @Size(max = 128, message = "分类名称长度不能超过 128 个字符")
    private String name;

    /** 排序号（越小越靠前），默认 0 */
    private Integer sortOrder = 0;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }
}
