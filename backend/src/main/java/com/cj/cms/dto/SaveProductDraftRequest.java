package com.cj.cms.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 新建或更新站点产品草稿请求参数（Q6、Q48）。
 * 保存仅修改草稿字段，不影响线上已发布版本。
 */
public class SaveProductDraftRequest {

    /** 产品名称，非空，长度 1~160 */
    @NotBlank(message = "请输入产品名称")
    @Size(max = 160, message = "产品名称长度不能超过 160 个字符")
    private String name;

    /** 产品型号，可选，长度不超过 100 */
    @Size(max = 100, message = "产品型号长度不能超过 100 个字符")
    private String modelNo;

    /** 产品描述（纯文本），可选，长度不超过 20000 */
    @Size(max = 20000, message = "产品描述长度不能超过 20000 个字符")
    private String description;

    /** 产品分类名称，可选，长度不超过 128 */
    @Size(max = 128, message = "产品分类长度不能超过 128 个字符")
    private String categoryName;

    /** 产品标签列表，最多 20 个 */
    @Size(max = 20, message = "单个产品最多配置 20 个标签")
    private List<String> tags;

    /** 产品规格参数列表，最多 50 项 */
    @Valid
    @Size(max = 50, message = "单个产品最多配置 50 项规格参数")
    private List<ProductSpecItem> specs;

    /** 关联的工作空间图片素材 ID 列表（按展示顺序排列，最多 20 张），可为空列表 */
    @Size(max = 20, message = "单个产品最多关联 20 张图片")
    private List<Long> imageAssetIds;

    /** 创建产品幂等请求键（仅新建时生效），长度不超过 128，可空 */
    @Size(max = 128, message = "幂等请求键长度不能超过 128 个字符")
    private String requestKey;

    /** 期望草稿版本号（更新时用于防旧表单覆盖实时数据），可空 */
    private Integer expectedVersion;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getModelNo() {
        return modelNo;
    }

    public void setModelNo(String modelNo) {
        this.modelNo = modelNo;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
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

    public List<ProductSpecItem> getSpecs() {
        return specs;
    }

    public void setSpecs(List<ProductSpecItem> specs) {
        this.specs = specs;
    }

    public List<Long> getImageAssetIds() {
        return imageAssetIds;
    }

    public void setImageAssetIds(List<Long> imageAssetIds) {
        this.imageAssetIds = imageAssetIds;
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
