package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 访客公开提交询盘的响应结果（不泄露内部工作空间或后台信息）。
 */
public class SubmitInquiryResponse {

    /** 询盘主键 ID（字符串格式），非空 */
    private String inquiryId;

    /** 本次提交是否为新入库（false 表示幂等命中已入库的同一次提交） */
    private boolean newlyCreated;

    /** 提交时间（UTC） */
    private LocalDateTime submittedTime;

    public String getInquiryId() {
        return inquiryId;
    }

    public void setInquiryId(String inquiryId) {
        this.inquiryId = inquiryId;
    }

    public boolean isNewlyCreated() {
        return newlyCreated;
    }

    public void setNewlyCreated(boolean newlyCreated) {
        this.newlyCreated = newlyCreated;
    }

    public LocalDateTime getSubmittedTime() {
        return submittedTime;
    }

    public void setSubmittedTime(LocalDateTime submittedTime) {
        this.submittedTime = submittedTime;
    }
}
