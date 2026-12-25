package com.cj.cms.dto;

/**
 * 站点产品分类视图对象（供工作台分类维护与公开站分类筛选，Issue #14）。
 */
public class ProductCategoryResponse {

    /** 分类主键 ID（字符串格式），自动汇总分类时可为空 */
    private String id;

    /** 分类显示名称，非空 */
    private String name;

    /** 分类路径标识，非空 */
    private String slug;

    /** 展示排序号 */
    private int sortOrder;

    /** 该分类下产品数量（工作台为全部草稿+已发布数，公开端为已发布数；0 表示空分类） */
    private long productCount;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public long getProductCount() {
        return productCount;
    }

    public void setProductCount(long productCount) {
        this.productCount = productCount;
    }
}
