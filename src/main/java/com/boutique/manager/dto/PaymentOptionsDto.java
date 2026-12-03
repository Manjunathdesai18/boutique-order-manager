package com.boutique.manager.dto;

/**
 * Payment methods the storefront can currently offer. Never includes the
 * Razorpay secret; the key id is public and is used by checkout.js.
 */
public record PaymentOptionsDto(
        UpiOption upi,
        CardOption card,
        boolean codAvailable
) {
    public record UpiOption(boolean available, String upiId, String payeeName) {}

    public record CardOption(boolean available, String provider, String keyId) {}
}
