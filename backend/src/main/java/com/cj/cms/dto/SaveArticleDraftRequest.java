package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 新建或更新站点文章草稿请求参数（Issue #22 · Q11、Q42）。
 * 保存仅更新文章草稿，不影响线上已发布文章或页面。
 */
public class SaveArticleDraftRequest {

    /** 文章标题，非空，长度 1~200 */
    @NotBlank(message = "请输入文章标题")
    @Size(max = 200, message = "文章标题长度不能超过 200 个字符")
    private String title;

    /** 文章摘要，可选，长度不超过 500 */
    @Size(max = 500, message = "文章摘要长度不能超过 500 个字符")
    private String summary;

    /** 文章分类名称，可选，长度不超过 128 */
    @Size(max = 128, message = "文章分类长度不能超过 128 个字符")
    private String categoryName;

    /** 文章标签列表，最多 20 个 */
    @Size(max = 20, message = "单篇文章最多配置 20 个标签")
    private List<String> tags;

    /** 封面图片素材 ID（来自工作空间共享素材库），可空 */
    private Long coverImageAssetId;

    /** 文章正文内容（纯文本/段落文本，服务端过滤危险脚本标签），长度不超过 50000 */
    @Size(max = 50000, message = "文章正文长度不能超过 50000 个字符")
    private String bodyContent;

    /** 正文中引用的工作空间图片素材 ID 列表（最多 30 张），可空 */
    @Size(max = 30, message = "单篇文章最多关联 30 张正文配图")
    private List<Long> bodyMediaAssetIds;

    /** 创建幂等请求键（仅新建生效），可空 */
    @Size(max = 128, message = "幂等请求键长度不能超过 128 个字符")
    private String requestKey;

    /** 期望草稿乐观锁版本号，可空 */
    private Integer expectedVersion;

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
    }

    public List<String> getTags() {
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = tags;
    }

    public Long getCoverImageAssetId() {
        return coverImageAssetId;
    }

    public void setCoverImageAssetId(Long coverImageAssetId) {
        this.coverImageAssetId = coverImageAssetId;
    }

    public String getBodyContent() {
        return bodyContent;
    }

    public void setBodyContent(String bodyContent) {
        this.bodyContent = bodyContent;
    }

    public List<Long> getBodyMediaAssetIds() {
        return bodyMediaAssetIds;
    }

    public void setBodyMediaAssetIds(List<Long> bodyMediaAssetIds) {
        this.bodyMediaAssetIds = bodyMediaAssetIds;
    }

    public String getRequestKey() {
        return requestKey;
    }

    public void setRequestKey(String requestKey) {
        this.requestKey = requestKey;
    }

    public Integer getExpectedVersion() {
        return expectedVersion;
    }

    public void setExpectedVersion(Integer expectedVersion) {
        this.expectedVersion = expectedVersion;
    }
}
