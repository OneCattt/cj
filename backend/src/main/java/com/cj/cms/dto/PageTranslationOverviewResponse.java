package com.cj.cms.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 页面多语言翻译预估、发布与任务明细响应（Issues #61–#62）。
 */
public class PageTranslationOverviewResponse {

    /** 页面 ID */
    private String pageId;
    /** 源语言当前已发布版本号 */
    private int publishedVersionNo;
    /** 源文估算字词数 */
    private int estimatedWordCount;
    /** 每种目标语言所需积分 */
    private long creditsPerLanguage;
    /** 全量目标语言预估总积分 */
    private long totalEstimatedCredits;
    /** 当前工作空间可用积分 */
    private long availableCredits;
    /** 目标语言编码列表（不含默认语言） */
    private List<String> targetLanguages;
    /** 各语言当前译文与人工复核状态 */
    private List<TranslationItem> translations;
    /** 最近翻译与重试任务列表 */
    private List<TaskItem> recentTasks;

    public String getPageId() { return pageId; }
    public void setPageId(String pageId) { this.pageId = pageId; }
    public int getPublishedVersionNo() { return publishedVersionNo; }
    public void setPublishedVersionNo(int publishedVersionNo) { this.publishedVersionNo = publishedVersionNo; }
    public int getEstimatedWordCount() { return estimatedWordCount; }
    public void setEstimatedWordCount(int estimatedWordCount) { this.estimatedWordCount = estimatedWordCount; }
    public long getCreditsPerLanguage() { return creditsPerLanguage; }
    public void setCreditsPerLanguage(long creditsPerLanguage) { this.creditsPerLanguage = creditsPerLanguage; }
    public long getTotalEstimatedCredits() { return totalEstimatedCredits; }
    public void setTotalEstimatedCredits(long totalEstimatedCredits) { this.totalEstimatedCredits = totalEstimatedCredits; }
    public long getAvailableCredits() { return availableCredits; }
    public void setAvailableCredits(long availableCredits) { this.availableCredits = availableCredits; }
    public List<String> getTargetLanguages() { return targetLanguages; }
    public void setTargetLanguages(List<String> targetLanguages) { this.targetLanguages = targetLanguages; }
    public List<TranslationItem> getTranslations() { return translations; }
    public void setTranslations(List<TranslationItem> translations) { this.translations = translations; }
    public List<TaskItem> getRecentTasks() { return recentTasks; }
    public void setRecentTasks(List<TaskItem> recentTasks) { this.recentTasks = recentTasks; }

    /** 单语种译文状态 */
    public static class TranslationItem {
        private String id;
        private String langCode;
        private int sourceVersionNo;
        private Integer pendingSourceVersionNo;
        private String translatedTitle;
        private String translatedBlocksJson;
        private String status;
        private boolean manuallyEdited;
        private boolean needsManualReview;
        private String lastErrorMessage;
        private LocalDateTime updateTime;

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
        public String getLangCode() { return langCode; }
        public void setLangCode(String langCode) { this.langCode = langCode; }
        public int getSourceVersionNo() { return sourceVersionNo; }
        public void setSourceVersionNo(int sourceVersionNo) { this.sourceVersionNo = sourceVersionNo; }
        public Integer getPendingSourceVersionNo() { return pendingSourceVersionNo; }
        public void setPendingSourceVersionNo(Integer pendingSourceVersionNo) { this.pendingSourceVersionNo = pendingSourceVersionNo; }
        public String getTranslatedTitle() { return translatedTitle; }
        public void setTranslatedTitle(String translatedTitle) { this.translatedTitle = translatedTitle; }
        public String getTranslatedBlocksJson() { return translatedBlocksJson; }
        public void setTranslatedBlocksJson(String translatedBlocksJson) { this.translatedBlocksJson = translatedBlocksJson; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public boolean isManuallyEdited() { return manuallyEdited; }
        public void setManuallyEdited(boolean manuallyEdited) { this.manuallyEdited = manuallyEdited; }
        public boolean isNeedsManualReview() { return needsManualReview; }
        public void setNeedsManualReview(boolean needsManualReview) { this.needsManualReview = needsManualReview; }
        public String getLastErrorMessage() { return lastErrorMessage; }
        public void setLastErrorMessage(String lastErrorMessage) { this.lastErrorMessage = lastErrorMessage; }
        public LocalDateTime getUpdateTime() { return updateTime; }
        public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }
    }

    /** 翻译批次任务摘要 */
    public static class TaskItem {
        private String id;
        private int sourceVersionNo;
        private String requestKey;
        private String taskMode;
        private String status;
        private int wordCount;
        private int targetLangCount;
        private List<String> succeededLanguages;
        private List<String> failedLanguages;
        private long reservedCredits;
        private long settledCredits;
        private long releasedCredits;
        private String errorMessage;
        private boolean newlyCreated;
        private boolean sourcePublished;
        private LocalDateTime createTime;

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
        public int getSourceVersionNo() { return sourceVersionNo; }
        public void setSourceVersionNo(int sourceVersionNo) { this.sourceVersionNo = sourceVersionNo; }
        public String getRequestKey() { return requestKey; }
        public void setRequestKey(String requestKey) { this.requestKey = requestKey; }
        public String getTaskMode() { return taskMode; }
        public void setTaskMode(String taskMode) { this.taskMode = taskMode; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public int getWordCount() { return wordCount; }
        public void setWordCount(int wordCount) { this.wordCount = wordCount; }
        public int getTargetLangCount() { return targetLangCount; }
        public void setTargetLangCount(int targetLangCount) { this.targetLangCount = targetLangCount; }
        public List<String> getSucceededLanguages() { return succeededLanguages; }
        public void setSucceededLanguages(List<String> succeededLanguages) { this.succeededLanguages = succeededLanguages; }
        public List<String> getFailedLanguages() { return failedLanguages; }
        public void setFailedLanguages(List<String> failedLanguages) { this.failedLanguages = failedLanguages; }
        public long getReservedCredits() { return reservedCredits; }
        public void setReservedCredits(long reservedCredits) { this.reservedCredits = reservedCredits; }
        public long getSettledCredits() { return settledCredits; }
        public void setSettledCredits(long settledCredits) { this.settledCredits = settledCredits; }
        public long getReleasedCredits() { return releasedCredits; }
        public void setReleasedCredits(long releasedCredits) { this.releasedCredits = releasedCredits; }
        public String getErrorMessage() { return errorMessage; }
        public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
        public boolean isNewlyCreated() { return newlyCreated; }
        public void setNewlyCreated(boolean newlyCreated) { this.newlyCreated = newlyCreated; }
        public boolean isSourcePublished() { return sourcePublished; }
        public void setSourcePublished(boolean sourcePublished) { this.sourcePublished = sourcePublished; }
        public LocalDateTime getCreateTime() { return createTime; }
        public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
    }
}
