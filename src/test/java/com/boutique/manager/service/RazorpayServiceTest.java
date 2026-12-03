package com.boutique.manager.service;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class RazorpayServiceTest {

    private static String sign(String secret, String orderId, String paymentId) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal((orderId + "|" + paymentId).getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    @Test
    void acceptsValidSignature_andRejectsTampering() throws Exception {
        String secret = "rzp_test_secret";
        String orderId = "order_ABC123";
        String paymentId = "pay_XYZ789";
        String signature = sign(secret, orderId, paymentId);

        assertThat(RazorpayService.verifySignature(secret, orderId, paymentId, signature)).isTrue();
        assertThat(RazorpayService.verifySignature(secret, orderId, paymentId, signature.toUpperCase())).isTrue();
        assertThat(RazorpayService.verifySignature(secret, orderId, paymentId, signature.substring(2) + "00")).isFalse();
        assertThat(RazorpayService.verifySignature(secret, "order_OTHER", paymentId, signature)).isFalse();
        assertThat(RazorpayService.verifySignature(secret, orderId, "pay_OTHER", signature)).isFalse();
        assertThat(RazorpayService.verifySignature(secret, orderId, paymentId, "not-a-hex-signature")).isFalse();
    }
}
