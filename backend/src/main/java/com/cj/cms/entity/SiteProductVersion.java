package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 站点产品发布版本快照实体，对应表 {@code site_product_version}。
 * 每次单独发布产品生成不可变快照，用于线上列表/详情一致性展示与后续版本回退（Q6、Q11、Q17）。
 */
@TableName("site_product_version")
public class SiteProductVersion {

    /** 主键 ID（雪花算法生成），非空 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属工作空间 ID，非空 */
    private Long workspaceId;

    /** 所属站点 ID，非空 */
    private Long siteId;

    /** 所属产品 ID，非空 */
    private Long productId;

    /** 递增发布版本号，从 1 开始，同产品未删除唯一 */
    private Integer versionNo;

    /** 发布时的产品路径标识快照，非空 */
    private String slugSnapshot;

    /** 发布时的产品名称快照，非空 */
    private String nameSnapshot;

    /** 发布时的产品型号快照，非空（可为空串） */
    private String modelNoSnapshot;

    /** 发布时的产品描述快照，非空（可为空串） */
    private String descriptionSnapshot;

    /** 发布时的产品分类名称快照，可为空串 */
    private String categoryNameSnapshot;

    /** 发布时的产品标签 JSON 快照 */
    private String tagsSnapshotJson;

    /** 发布时的产品规格 JSON 快照 */
    private String specsSnapshotJson;

    /** 发布时的产品图片列表快照 JSON，非空 */
    private String imagesSnapshotJson;

    /** 发布操作人 ID，默认 0 */
    private Long publisherId;

    /** 修改用户 ID，默认 0 */
    private Long updateUserId;

    /** 新增用户 ID，默认 0 */
    private Long createUserId;

    /** 创建时间（UTC），毫秒精度 */
    private LocalDateTime createTime;

    /** 修改时间（UTC），毫秒精度 */
    private LocalDateTime updateTime;

    /** 逻辑删除标记，0：未删除，1：已删除 */
    @TableLogic
    private Integer isDeleted;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(Long workspaceId) {
        this.workspaceId = workspaceId;
    }

    public Long getSiteId() {
        return siteId;
    }

    public void setSiteId(Long siteId) {
        this.siteId = siteId;
    }

    public Long getProductId() {
        return productId;
    }

    public void setProductId(Long productId) {
        this.productId = productId;
    }

    public Integer getVersionNo() {
        return versionNo;
    }

    public void setVersionNo(Integer versionNo) {
        this.versionNo = versionNo;
    }

    public String getSlugSnapshot() {
        return slugSnapshot;
    }

    public void setSlugSnapshot(String slugSnapshot) {
        this.slugSnapshot = slugSnapshot;
    }

    public String getNameSnapshot() {
        return nameSnapshot;
    }

    public void setNameSnapshot(String nameSnapshot) {
        this.nameSnapshot = nameSnapshot;
    }

    public String getModelNoSnapshot() {
        return modelNoSnapshot;
    }

    public void setModelNoSnapshot(String modelNoSnapshot) {
        this.modelNoSnapshot = modelNoSnapshot;
    }

    public String getDescriptionSnapshot() {
        return descriptionSnapshot;
    }

    public void setDescriptionSnapshot(String descriptionSnapshot) {
        this.descriptionSnapshot = descriptionSnapshot;
    }

    public String getCategoryNameSnapshot() {
        return categoryNameSnapshot;
    }

    public void setCategoryNameSnapshot(String categoryNameSnapshot) {
        this.categoryNameSnapshot = categoryNameSnapshot;
    }

    public String getTagsSnapshotJson() {
        return tagsSnapshotJson;
    }

    public void setTagsSnapshotJson(String tagsSnapshotJson) {
        this.tagsSnapshotJson = tagsSnapshotJson;
    }

    public String getSpecsSnapshotJson() {
        return specsSnapshotJson;
    }

    public void setSpecsSnapshotJson(String specsSnapshotJson) {
        this.specsSnapshotJson = specsSnapshotJson;
    }

    public String getImagesSnapshotJson() {
        return imagesSnapshotJson;
    }

    public void setImagesSnapshotJson(String imagesSnapshotJson) {
        this.imagesSnapshotJson = imagesSnapshotJson;
    }

    public Long getPublisherId() {
        return publisherId;
    }

    public void setPublisherId(Long publisherId) {
        this.publisherId = publisherId;
    }

    public Long getUpdateUserId() {
        return updateUserId;
    }

    public void setUpdateUserId(Long updateUserId) {
        this.updateUserId = updateUserId;
    }

    public Long getCreateUserId() {
        return createUserId;
    }

    public void setCreateUserId(Long createUserId) {
        this.createUserId = createUserId;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }

    public Integer getIsDeleted() {
        return isDeleted;
    }

    public void setIsDeleted(Integer isDeleted) {
        this.isDeleted = isDeleted;
    }
}
