package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 页面多语言译文实体，对应表 {@code site_page_translation}（Issues #60–#62）。
 * 新版翻译进行中或失败时保留既有已上线译文继续对外展示，支持人工校订标记与源文变动复核提示。
 */
@TableName("site_page_translation")
public class SitePageTranslation {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    /** 所属工作空间 ID */
    private Long workspaceId;
    /** 所属站点 ID */
    private Long siteId;
    /** 所属页面 ID */
    private Long pageId;
    /** 目标语言编码 */
    private String langCode;
    /** 当前已上线译文对应的源文发布版本号 */
    private Integer sourceVersionNo;
    /** 待更新/失败重试对应的最新源文发布版本号 */
    private Integer pendingSourceVersionNo;
    /** 已上线译文标题 */
    private String translatedTitle;
    /** 已上线译文区块 JSON */
    private String translatedBlocksJson;
    /** 翻译状态：PUBLISHED、FAILED、STALE */
    private String status;
    /** 是否人工校订过：0 否，1 是 */
    private Integer isManuallyEdited;
    /** 源文变化后是否待人工复核：0 否，1 是 */
    private Integer needsManualReview;
    /** 最近一次失败说明 */
    private String lastErrorMessage;
    private Long updateUserId;
    private Long createUserId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    @TableLogic
    private Integer isDeleted;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(Long workspaceId) { this.workspaceId = workspaceId; }
    public Long getSiteId() { return siteId; }
    public void setSiteId(Long siteId) { this.siteId = siteId; }
    public Long getPageId() { return pageId; }
    public void setPageId(Long pageId) { this.pageId = pageId; }
    public String getLangCode() { return langCode; }
    public void setLangCode(String langCode) { this.langCode = langCode; }
    public Integer getSourceVersionNo() { return sourceVersionNo; }
    public void setSourceVersionNo(Integer sourceVersionNo) { this.sourceVersionNo = sourceVersionNo; }
    public Integer getPendingSourceVersionNo() { return pendingSourceVersionNo; }
    public void setPendingSourceVersionNo(Integer pendingSourceVersionNo) { this.pendingSourceVersionNo = pendingSourceVersionNo; }
    public String getTranslatedTitle() { return translatedTitle; }
    public void setTranslatedTitle(String translatedTitle) { this.translatedTitle = translatedTitle; }
    public String getTranslatedBlocksJson() { return translatedBlocksJson; }
    public void setTranslatedBlocksJson(String translatedBlocksJson) { this.translatedBlocksJson = translatedBlocksJson; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getIsManuallyEdited() { return isManuallyEdited; }
    public void setIsManuallyEdited(Integer isManuallyEdited) { this.isManuallyEdited = isManuallyEdited; }
    public Integer getNeedsManualReview() { return needsManualReview; }
    public void setNeedsManualReview(Integer needsManualReview) { this.needsManualReview = needsManualReview; }
    public String getLastErrorMessage() { return lastErrorMessage; }
    public void setLastErrorMessage(String lastErrorMessage) { this.lastErrorMessage = lastErrorMessage; }
    public Long getUpdateUserId() { return updateUserId; }
    public void setUpdateUserId(Long updateUserId) { this.updateUserId = updateUserId; }
    public Long getCreateUserId() { return createUserId; }
    public void setCreateUserId(Long createUserId) { this.createUserId = createUserId; }
    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
    public LocalDateTime getUpdateTime() { return updateTime; }
    public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }
    public Integer getIsDeleted() { return isDeleted; }
    public void setIsDeleted(Integer isDeleted) { this.isDeleted = isDeleted; }
}
