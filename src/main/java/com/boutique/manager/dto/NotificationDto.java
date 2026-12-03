package com.boutique.manager.dto;

import java.time.LocalDateTime;

public record NotificationDto(
        Long id,
        String channel,
        String recipient,
        String subject,
        String status,
        int attempts,
        String lastError,
        String relatedOrder,
        LocalDateTime createdAt,
        LocalDateTime sentAt
) {}
