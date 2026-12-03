package com.boutique.manager.dto;

/**
 * Result of requesting an OTP. {@code devCode} is only populated when the
 * server explicitly runs with {@code app.otp.expose-code=true} (local dev).
 */
public record OtpRequestResponse(
        boolean sent,
        String message,
        String devCode,
        int expiresInSeconds
) {}
