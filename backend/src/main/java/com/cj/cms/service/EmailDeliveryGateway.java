package com.cj.cms.service;

/**
 * 邮件发送网关抽象（Q57）。
 * 生产环境走真实 SMTP，测试环境可注入替身以覆盖成功、故障与恢复补发分支。
 */
public interface EmailDeliveryGateway {

    /**
     * 发送纯文本提醒邮件；发送失败时必须抛出异常，由上层记录失败原因与耗时以支持后续补发。
     *
     * @param recipientEmail 收件人邮箱，非空
     * @param subject        邮件主题，非空
     * @param bodyText       邮件纯文本正文，非空
     */
    void sendPlainText(String recipientEmail, String subject, String bodyText);
}
