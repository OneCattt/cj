package com.cj.cms.dto;

import java.util.List;

/**
 * 客户工作台跨站询盘箱分页响应对象（Issues #6、#17）。
 * {@code total}、{@code unreadCount}、{@code starredCount} 严格覆盖当前授权与筛选范围内的全量记录（不局限于当前页）。
 */
public class WorkspaceInquiryPageResponse {

    /** 当前页码（从 1 开始） */
    private int page;

    /** 每页条数 */
    private int pageSize;

    /** 当前授权与筛选范围内的总询盘条数（跨分页完整总数） */
    private long total;

    /** 当前授权与筛选范围内的未读询盘条数（跨分页完整未读数，与单站明细一致） */
    private long unreadCount;

    /** 当前授权与筛选范围内的已星标询盘条数 */
    private long starredCount;

    /** 当前工作空间/站点可用于筛选的表单下拉选项 */
    private List<FormFilterOption> availableForms;

    /** 当前页询盘列表 */
    private List<WorkspaceInquiryItemResponse> items;

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = page;
    }

    public int getPageSize() {
        return pageSize;
    }

    public void setPageSize(int pageSize) {
        this.pageSize = pageSize;
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public long getUnreadCount() {
        return unreadCount;
    }

    public void setUnreadCount(long unreadCount) {
        this.unreadCount = unreadCount;
    }

    public long getStarredCount() {
        return starredCount;
    }

    public void setStarredCount(long starredCount) {
        this.starredCount = starredCount;
    }

    public List<FormFilterOption> getAvailableForms() {
        return availableForms;
    }

    public void setAvailableForms(List<FormFilterOption> availableForms) {
        this.availableForms = availableForms;
    }

    public List<WorkspaceInquiryItemResponse> getItems() {
        return items;
    }

    public void setItems(List<WorkspaceInquiryItemResponse> items) {
        this.items = items;
    }

    /**
     * 跨站询盘箱表单筛选项。
     */
    public static class FormFilterOption {

        /** 表单标识，如 product_inquiry、contact */
        private String formKey;

        /** 表单展示名称 */
        private String formName;

        public FormFilterOption() {
        }

        public FormFilterOption(String formKey, String formName) {
            this.formKey = formKey;
            this.formName = formName;
        }

        public String getFormKey() {
            return formKey;
        }

        public void setFormKey(String formKey) {
            this.formKey = formKey;
        }

        public String getFormName() {
            return formName;
        }

        public void setFormName(String formName) {
            this.formName = formName;
        }
    }
}
