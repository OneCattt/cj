package com.cj.cms.dto;

import java.util.List;

/**
 * 客户工作台询盘分页响应对象，总数严格覆盖当前筛选与授权范围内的全部记录。
 */
public class WorkspaceInquiryPageResponse {

    /** 当前页码（从 1 开始） */
    private int page;

    /** 每页条数 */
    private int pageSize;

    /** 当前授权与筛选范围内的总询盘条数（跨分页完整总数） */
    private long total;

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

    public List<WorkspaceInquiryItemResponse> getItems() {
        return items;
    }

    public void setItems(List<WorkspaceInquiryItemResponse> items) {
        this.items = items;
    }
}
