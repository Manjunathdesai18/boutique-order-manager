package com.boutique.manager.service;

import com.boutique.manager.model.NotificationMessage;
import com.boutique.manager.model.NotificationStatus;
import com.boutique.manager.repository.NotificationMessageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Delivers queued emails in small batches. Failures are retried up to five
 * times and then left visible in the admin delivery log for manual retry.
 */
@Component
@ConditionalOnProperty(name = "app.notifications.enabled", havingValue = "true", matchIfMissing = true)
public class NotificationDispatcher {

    private static final Logger log = LoggerFactory.getLogger(NotificationDispatcher.class);
    private static final int MAX_ATTEMPTS = 5;

    private final NotificationMessageRepository notificationRepository;
    private final BoutiqueSettingsService settingsService;
    private final EmailService emailService;
    private final OtpService otpService;

    public NotificationDispatcher(NotificationMessageRepository notificationRepository,
                                  BoutiqueSettingsService settingsService,
                                  EmailService emailService,
                                  OtpService otpService) {
        this.notificationRepository = notificationRepository;
        this.settingsService = settingsService;
        this.emailService = emailService;
        this.otpService = otpService;
    }

    @Scheduled(fixedDelayString = "${app.notifications.poll-ms:30000}",
            initialDelayString = "${app.notifications.initial-delay-ms:20000}")
    @Transactional
    public void dispatch() {
        List<NotificationMessage> batch = notificationRepository
                .findTop20ByStatusOrderByCreatedAtAsc(NotificationStatus.PENDING);
        if (batch.isEmpty()) {
            return;
        }

        boolean configured = settingsService.isEmailConfigured()
                && settingsService.isEmailNotificationsEnabled();
        for (NotificationMessage message : batch) {
            if (!configured) {
                message.setStatus(NotificationStatus.SKIPPED);
                message.setLastError("Email notifications are not configured.");
                notificationRepository.save(message);
                continue;
            }
            try {
                emailService.send(message.getRecipient(), message.getSubject(), message.getBody());
                message.setStatus(NotificationStatus.SENT);
                message.setSentAt(LocalDateTime.now());
                message.setLastError(null);
            } catch (RuntimeException ex) {
                message.setAttempts(message.getAttempts() + 1);
                message.setLastError(truncate(ex.getMessage(), 500));
                message.setStatus(message.getAttempts() >= MAX_ATTEMPTS
                        ? NotificationStatus.FAILED
                        : NotificationStatus.PENDING);
                log.warn("Email delivery to {} failed (attempt {}): {}",
                        message.getRecipient(), message.getAttempts(), ex.getMessage());
            }
            notificationRepository.save(message);
        }

        // Housekeeping: old OTP challenges are useless after a day.
        try {
            otpService.deleteExpiredChallenges();
        } catch (RuntimeException ex) {
            log.debug("OTP cleanup skipped: {}", ex.getMessage());
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) return "Unknown error";
        return value.length() <= max ? value : value.substring(0, max);
    }
}
