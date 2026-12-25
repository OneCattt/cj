package com.cj.cms.dto;

import jakarta.validation.constraints.Min;

/**
 * 单项内容回退请求参数（Issue #29）。
 */
public class RollbackVersionRequest {

    /** 目标回退版本号，须 >= 1 */
    @Min(value = 1, message = "目标版本号必须大于等于 1")
    private int versionNo;

    /** 是否同步将草稿回退到目标版本，默认 true */
    private boolean syncDraft = true;

    public int getVersionNo() { return versionNo; }
    public void setVersionNo(int versionNo) { this.versionNo = versionNo; }
    public boolean isSyncDraft() { return syncDraft; }
    public void setSyncDraft(boolean syncDraft) { this.syncDraft = syncDraft; }
}
