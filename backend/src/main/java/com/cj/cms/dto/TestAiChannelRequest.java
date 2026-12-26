package com.cj.cms.dto;

import jakarta.validation.constraints.Size;

/**
 * 平台管理员试调用模型渠道请求参数（Issue #52）。
 */
public class TestAiChannelRequest {

    /** 试调用输入文本（可选） */
    @Size(max = 500, message = "试调用提示词不能超过 500 个字符")
    private String prompt;

    /** 是否模拟上游失败（用于演练失败日志记录与密钥脱敏） */
    private Boolean simulateFailure = Boolean.FALSE;

    /** 是否模拟上游超时（用于演练超时日志记录） */
    private Boolean simulateTimeout = Boolean.FALSE;

    /** 可选模拟异常详情（落盘与返回前自动脱敏，确保不含明文密钥） */
    @Size(max = 500, message = "异常说明不能超过 500 个字符")
    private String simulatedErrorDetail;

    public String getPrompt() { return prompt; }
    public void setPrompt(String prompt) { this.prompt = prompt; }
    public Boolean getSimulateFailure() { return simulateFailure; }
    public void setSimulateFailure(Boolean simulateFailure) { this.simulateFailure = simulateFailure; }
    public Boolean getSimulateTimeout() { return simulateTimeout; }
    public void setSimulateTimeout(Boolean simulateTimeout) { this.simulateTimeout = simulateTimeout; }
    public String getSimulatedErrorDetail() { return simulatedErrorDetail; }
    public void setSimulatedErrorDetail(String simulatedErrorDetail) { this.simulatedErrorDetail = simulatedErrorDetail; }
}
