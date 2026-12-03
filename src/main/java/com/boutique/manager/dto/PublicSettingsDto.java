package com.boutique.manager.dto;

/**
 * Public storefront settings. Deliberately excludes SMTP, SMS, Razorpay
 * secrets and the studio alert inbox.
 */
public record PublicSettingsDto(
        String shopName,
        String shopTagline,
        String shopPhone,
        String shopAddress,
        String whatsappCountryCode,
        Double gstPercent,
        String gstin,
        String upiId,
        String upiPayeeName,
        boolean emailConfigured,
        boolean otpRequired
) {}
