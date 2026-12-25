package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 平台管理员创建外贸企业账号与独立工作空间的请求参数。
 */
public class CreateEnterpriseRequest {

    /** 外贸企业名称，非空，长度 1~128 */
    @NotBlank(message = "请输入外贸企业名称")
    @Size(max = 128, message = "外贸企业名称长度不能超过 128 个字符")
    private String enterpriseName;

    /** 外贸企业登录账号（邮箱或用户名），非空，长度 3~100 */
    @NotBlank(message = "请输入登录账号")
    @Size(min = 3, max = 100, message = "登录账号长度须为 3~100 个字符")
    private String username;

    /** 账号显示名称，可为空；为空时默认使用外贸企业名称，最大 100 字符 */
    @Size(max = 100, message = "账号显示名称长度不能超过 100 个字符")
    private String displayName;

    /** 初始登录密码，非空，长度 8~64 */
    @NotBlank(message = "请输入初始密码")
    @Size(min = 8, max = 64, message = "初始密码长度须为 8~64 个字符")
    private String password;

    /** 开户幂等请求键，可为空；重复提交相同请求键时返回已开户结果且不重复赠分，最大 128 字符 */
    @Size(max = 128, message = "幂等请求键长度不能超过 128 个字符")
    private String requestKey;

    public String getEnterpriseName() {
        return enterpriseName;
    }

    public void setEnterpriseName(String enterpriseName) {
        this.enterpriseName = enterpriseName;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getRequestKey() {
        return requestKey;
    }

    public void setRequestKey(String requestKey) {
        this.requestKey = requestKey;
    }
}
