package com.cj.cms.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 新建或更新站点自定义联系表单草稿请求参数（Issue #16）。
 */
public class SaveSiteFormRequest {

    /** 表单唯一标识（仅新建时使用，字母数字下划线或中划线），可选 */
    @Pattern(regexp = "^[a-zA-Z0-9_-]{1,64}$", message = "表单标识仅支持字母、数字、下划线和中划线")
    private String formKey;

    /** 表单显示名称，非空，长度 1~128 */
    @NotBlank(message = "请输入表单名称")
    @Size(max = 128, message = "表单名称长度不能超过 128 个字符")
    private String name;

    /** 自定义字段定义列表（最多 30 个字段） */
    @Valid
    @Size(max = 30, message = "单个表单最多配置 30 个自定义字段")
    private List<FormFieldDefinition> fields;

    public String getFormKey() {
        return formKey;
    }

    public void setFormKey(String formKey) {
        this.formKey = formKey;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public List<FormFieldDefinition> getFields() {
        return fields;
    }

    public void setFields(List<FormFieldDefinition> fields) {
        this.fields = fields;
    }
}
