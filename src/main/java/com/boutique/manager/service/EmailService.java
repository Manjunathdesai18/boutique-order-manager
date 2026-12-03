package com.boutique.manager.service;

import com.boutique.manager.model.SmtpSecurity;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.util.Properties;

/** Sends transactional email using the SMTP settings saved by the owner. */
@Service
public class EmailService {

    private final BoutiqueSettingsService settingsService;

    public EmailService(BoutiqueSettingsService settingsService) {
        this.settingsService = settingsService;
    }

    public boolean isConfigured() {
        return settingsService.isEmailConfigured();
    }

    public void send(String to, String subject, String body) {
        BoutiqueSettingsService.EmailConfig config = settingsService.getEmailConfig()
                .orElseThrow(() -> new IllegalStateException(
                        "Email is not configured. Add SMTP details in Settings."));

        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(config.host());
        sender.setPort(config.port());
        sender.setDefaultEncoding("UTF-8");
        if (!config.username().isBlank()) {
            sender.setUsername(config.username());
        }
        if (!config.password().isBlank()) {
            sender.setPassword(config.password());
        }

        Properties props = sender.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", String.valueOf(!config.username().isBlank()));
        props.put("mail.smtp.connectiontimeout", "8000");
        props.put("mail.smtp.timeout", "12000");
        props.put("mail.smtp.writetimeout", "12000");
        if (config.security() == SmtpSecurity.SSL) {
            props.put("mail.smtp.ssl.enable", "true");
        } else if (config.security() == SmtpSecurity.STARTTLS) {
            props.put("mail.smtp.starttls.enable", "true");
        }

        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            if (config.fromName().isBlank()) {
                helper.setFrom(config.fromAddress());
            } else {
                helper.setFrom(config.fromAddress(), config.fromName());
            }
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(body, false);
            sender.send(message);
        } catch (Exception ex) {
            throw new IllegalStateException("SMTP delivery failed: " + safeMessage(ex), ex);
        }
    }

    private static String safeMessage(Exception ex) {
        String message = ex.getMessage();
        if (message == null || message.isBlank()) {
            return ex.getClass().getSimpleName();
        }
        return message.length() > 300 ? message.substring(0, 300) : message;
    }
}
