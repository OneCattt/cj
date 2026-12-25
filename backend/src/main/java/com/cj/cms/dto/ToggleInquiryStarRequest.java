package com.cj.cms.dto;

/**
 * 询盘星标状态切换请求参数（Issue #17）。
 */
public class ToggleInquiryStarRequest {

    /** 是否星标：true 星标，false 取消星标 */
    private boolean starred;

    public boolean isStarred() {
        return starred;
    }

    public void setStarred(boolean starred) {
        this.starred = starred;
    }
}
