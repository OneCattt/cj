package com.cj.cms.dto;

/**
 * 询盘提交时固化的自定义字段快照条目（Issue #16）。
 * 后续修改或删除表单字段后，历史询盘仍严格按提交时保存的 label/type/value 展示。
 */
public class InquiryCustomFieldSnapshot {

    /** 字段键 */
    private String key;

    /** 提交时的字段显示标签快照 */
    private String label;

    /** 提交时的字段类型快照 */
    private String type;

    /** 买家填写的字段值 */
    private String value;

    public InquiryCustomFieldSnapshot() {
    }

    public InquiryCustomFieldSnapshot(String key, String label, String type, String value) {
        this.key = key;
        this.label = label;
        this.type = type;
        this.value = value;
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

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }
}
