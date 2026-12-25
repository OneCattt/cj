package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 自定义联系表单字段定义（Issue #16）。
 */
public class FormFieldDefinition {

    /** 字段唯一键（字母数字下划线，如 country、target_budget），非空 */
    @NotBlank(message = "字段键不能为空")
    @Pattern(regexp = "^[a-zA-Z][a-zA-Z0-9_]{0,63}$", message = "字段键须以字母开头，仅含字母、数字或下划线")
    private String key;

    /** 字段前台显示标签，非空，长度 1~120 */
    @NotBlank(message = "字段标签不能为空")
    @Size(max = 120, message = "字段标签长度不能超过 120 个字符")
    private String label;

    /** 字段类型：TEXT、TEXTAREA、EMAIL、PHONE、NUMBER、SELECT，非空 */
    @NotBlank(message = "字段类型不能为空")
    @Pattern(regexp = "TEXT|TEXTAREA|EMAIL|PHONE|NUMBER|SELECT", message = "字段类型不支持")
    private String type;

    /** 是否必填 */
    private boolean required;

    /** 占位提示文案，可选 */
    @Size(max = 160, message = "占位文案长度不能超过 160 个字符")
    private String placeholder;

    /** 下拉选项列表（仅 type=SELECT 时生效） */
    private List<String> options;

    public FormFieldDefinition() {
    }

    public FormFieldDefinition(
            String key,
            String label,
            String type,
            boolean required,
            String placeholder,
            List<String> options
    ) {
        this.key = key;
        this.label = label;
        this.type = type;
        this.required = required;
        this.placeholder = placeholder;
        this.options = options;
    }

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public boolean isRequired() {
        return required;
    }

    public void setRequired(boolean required) {
        this.required = required;
    }

    public String getPlaceholder() {
        return placeholder;
    }

    public void setPlaceholder(String placeholder) {
        this.placeholder = placeholder;
    }

    public List<String> getOptions() {
        return options;
    }

    public void setOptions(List<String> options) {
        this.options = options;
    }
}
