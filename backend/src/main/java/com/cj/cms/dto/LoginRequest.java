package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 登录请求参数，用于平台管理员和外贸企业账号登录。
 */
public class LoginRequest {

    /** 登录账号（平台管理员用户名或外贸企业账号），非空，长度 1~100 */
    @NotBlank(message = "请输入登录账号")
    @Size(max = 100, message = "登录账号长度不能超过 100 个字符")
    private String username;

    /** 登录密码，非空，长度 1~128 */
    @NotBlank(message = "请输入登录密码")
    @Size(max = 128, message = "密码长度不能超过 128 个字符")
    private String password;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}
