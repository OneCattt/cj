package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * AI 只修改选中区块的请求参数（Issue #53 · Q7、Q14、Q19、Q34、Q37）。
 */
public class CreateAiBlockEditRequest {

    /** 当前在 Puck 中选中的区块 ID */
    @NotBlank(message = "选中区块 ID 不能为空")
    @Size(max = 128, message = "区块 ID 不能超过 128 个字符")
    private String blockId;

    /** 发起 AI 修改时的页面草稿版本号（用于防旧结果覆盖新稿） */
    @NotNull(message = "页面草稿版本号不能为空")
    private Integer baseDraftVersion;

    /** 用户的自然语言修改要求 */
    @NotBlank(message = "修改指令不能为空")
    @Size(max = 800, message = "修改指令不能超过 800 个字符")
    private String instruction;

    /** 工作空间内幂等键（重试时不重复扣费） */
    @NotBlank(message = "请求幂等键不能为空")
    @Size(max = 128, message = "幂等键不能超过 128 个字符")
    private String requestKey;

    /** 可选：模拟模型调用失败（用于测试失败自动释放预占积分） */
    private Boolean simulateFailure = Boolean.FALSE;

    /** 可选：模拟模型调用超时（用于测试超时自动释放预占积分） */
    private Boolean simulateTimeout = Boolean.FALSE;

    /** 可选：模拟挂起中的超时任务（创建 RUNNING 且 timeoutAt 已过期的任务，用于验收 #59 超时恢复） */
    private Boolean simulateStuckRunning = Boolean.FALSE;

    public String getBlockId() { return blockId; }
    public void setBlockId(String blockId) { this.blockId = blockId; }
    public Integer getBaseDraftVersion() { return baseDraftVersion; }
    public void setBaseDraftVersion(Integer baseDraftVersion) { this.baseDraftVersion = baseDraftVersion; }
    public String getInstruction() { return instruction; }
    public void setInstruction(String instruction) { this.instruction = instruction; }
    public String getRequestKey() { return requestKey; }
    public void setRequestKey(String requestKey) { this.requestKey = requestKey; }
    public Boolean getSimulateFailure() { return simulateFailure; }
    public void setSimulateFailure(Boolean simulateFailure) { this.simulateFailure = simulateFailure; }
    public Boolean getSimulateTimeout() { return simulateTimeout; }
    public void setSimulateTimeout(Boolean simulateTimeout) { this.simulateTimeout = simulateTimeout; }
    public Boolean getSimulateStuckRunning() { return simulateStuckRunning; }
    public void setSimulateStuckRunning(Boolean simulateStuckRunning) { this.simulateStuckRunning = simulateStuckRunning; }
}
