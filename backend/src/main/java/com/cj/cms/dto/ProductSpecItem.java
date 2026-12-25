package com.cj.cms.dto;

import jakarta.validation.constraints.Size;

/**
 * 产品规格参数键值对条目（Issue #14）。
 */
public class ProductSpecItem {

    /** 规格名称（如 Material、Pressure），非空，长度不超过 120 */
    @Size(max = 120, message = "规格名称长度不能超过 120 个字符")
    private String name;

    /** 规格值（如 316L Stainless Steel、PN40），长度不超过 500 */
    @Size(max = 500, message = "规格值长度不能超过 500 个字符")
    private String value;

    public ProductSpecItem() {
    }

    public ProductSpecItem(String name, String value) {
        this.name = name;
        this.value = value;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }
}
