package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 发布并执行增量翻译（#61）与失败语言重试（#62）请求参数。
 */
public class PublishOrRetryTranslationRequest {

    /** 工作空间内幂等键（重复触发绝不重复扣费） */
    @NotBlank(message = "请求幂等键不能为空")
    @Size(max = 128, message = "幂等键不能超过 128 个字符")
    private String requestKey;

    /** 可选：指定目标语言列表（为空时自动取站点全部已启用的非默认语言） */
    private List<String> targetLanguages;

    /** 仅重试时必填：发起重试时对应的源文发布版本号（若源文已变更则 409 拒绝覆盖或重扣） */
    private Integer expectedSourceVersionNo;

    /** 可选：模拟指定语言翻译失败（用于验收部分成功结算、部分失败释放与失败单独重试） */
    private List<String> simulateFailedLanguages;

    public String getRequestKey() { return requestKey; }
    public void setRequestKey(String requestKey) { this.requestKey = requestKey; }
    public List<String> getTargetLanguages() { return targetLanguages; }
    public void setTargetLanguages(List<String> targetLanguages) { this.targetLanguages = targetLanguages; }
    public Integer getExpectedSourceVersionNo() { return expectedSourceVersionNo; }
    public void setExpectedSourceVersionNo(Integer expectedSourceVersionNo) { this.expectedSourceVersionNo = expectedSourceVersionNo; }
    public List<String> getSimulateFailedLanguages() { return simulateFailedLanguages; }
    public void setSimulateFailedLanguages(List<String> simulateFailedLanguages) { this.simulateFailedLanguages = simulateFailedLanguages; }
}
