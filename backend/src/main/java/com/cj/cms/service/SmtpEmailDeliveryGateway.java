package com.cj.cms.service;

import com.cj.cms.config.CjProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * 基于 Spring Mail 的真实 SMTP 邮件发送实现（Q57）。
 * 未启用或未配置 SMTP 主机时明确抛出异常，绝不伪造发送成功。
 */
@Component
public class SmtpEmailDeliveryGateway implements EmailDeliveryGateway {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final CjProperties cjProperties;

    public SmtpEmailDeliveryGateway(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            CjProperties cjProperties
    ) {
        this.mailSenderProvider = mailSenderProvider;
        this.cjProperties = cjProperties;
    }

    @Override
    public void sendPlainText(String recipientEmail, String subject, String bodyText) {
        if (!cjProperties.getMail().isEnabled()) {
            throw new IllegalStateException("SMTP 邮件通道未启用（CJ_MAIL_ENABLED=false）");
        }
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            throw new IllegalStateException("未配置 SMTP 邮件服务器参数（spring.mail.host）");
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(cjProperties.getMail().getFrom());
        message.setTo(recipientEmail);
        message.setSubject(subject);
        message.setText(bodyText);
        sender.send(message);
    }
}
