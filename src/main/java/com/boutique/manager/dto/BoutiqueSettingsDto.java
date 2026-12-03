package com.boutique.manager.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;

import java.time.LocalDateTime;

public record BoutiqueSettingsDto(
        @NotBlank(message = "Shop name is required")
        String shopName,
        String shopTagline,
        String shopPhone,
        String shopAddress,
        @NotBlank(message = "WhatsApp country code is required")
        String whatsappCountryCode,
        @DecimalMin(value = "0.0", message = "GST percent cannot be negative")
        @DecimalMax(value = "50.0", message = "GST percent cannot exceed 50%")
        Double gstPercent,
        String gstin,
        String upiId,
        String upiPayeeName,
        String razorpayKeyId,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        String razorpayKeySecret,
        Boolean razorpayConfigured,

        // Customer OTP / SMS
        Boolean otpEnabled,
        String smsProvider,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        String smsApiKey,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        String smsApiSecret,
        String smsSenderId,
        String smsTemplateId,
        Boolean smsConfigured,

        // Transactional email
        Boolean emailNotificationsEnabled,
        String smtpHost,
        Integer smtpPort,
        String smtpUsername,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        String smtpPassword,
        String smtpSecurity,
        String emailFromAddress,
        String emailFromName,
        String ownerEmail,
        Boolean emailConfigured,

        LocalDateTime updatedAt
) {}
