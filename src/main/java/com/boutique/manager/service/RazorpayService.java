package com.boutique.manager.service;

import com.boutique.manager.exception.PaymentGatewayException;
import com.boutique.manager.model.ShopOrder;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Minimal Razorpay Orders API client. Card details never touch this app —
 * Razorpay Checkout collects them in its own PCI-compliant iframe. The
 * server only creates an order and verifies the payment signature.
 */
@Service
public class RazorpayService {

    private static final String BASE_URL = "https://api.razorpay.com/v1";

    private final BoutiqueSettingsService settingsService;
    private final RestClient restClient;

    public RazorpayService(BoutiqueSettingsService settingsService) {
        this.settingsService = settingsService;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(8_000);
        requestFactory.setReadTimeout(12_000);
        this.restClient = RestClient.builder()
                .baseUrl(BASE_URL)
                .requestFactory(requestFactory)
                .build();
    }

    public record RazorpayOrder(String id, long amountPaise, String currency) {}

    public RazorpayOrder createOrder(ShopOrder order, BoutiqueSettingsService.RazorpayConfig config) {
        long amountPaise = Math.round((order.getTotalAmount() == null ? 0.0 : order.getTotalAmount()) * 100.0);
        if (amountPaise <= 0) {
            throw new IllegalArgumentException("Order total must be greater than zero.");
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("amount", amountPaise);
        payload.put("currency", "INR");
        payload.put("receipt", order.getOrderNumber());
        payload.put("notes", Map.of("orderNumber", order.getOrderNumber()));

        try {
            Map<?, ?> response = restClient.post()
                    .uri("/orders")
                    .headers(headers -> headers.setBasicAuth(config.keyId(), config.keySecret()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(Map.class);

            if (response == null || response.get("id") == null) {
                throw new PaymentGatewayException("The payment gateway did not return an order. Please try again.");
            }
            long returnedAmount = response.get("amount") instanceof Number n ? n.longValue() : amountPaise;
            String currency = response.get("currency") instanceof String s ? s : "INR";
            return new RazorpayOrder(String.valueOf(response.get("id")), returnedAmount, currency);
        } catch (RestClientResponseException ex) {
            throw new PaymentGatewayException(
                    "The card gateway rejected the request (HTTP " + ex.getStatusCode().value()
                            + "). Check your Razorpay keys in Settings, or pay via UPI.", ex);
        } catch (RestClientException ex) {
            throw new PaymentGatewayException("Could not reach the card gateway. Please try again or pay via UPI.", ex);
        }
    }

    public boolean verifyPaymentSignature(String razorpayOrderId, String razorpayPaymentId, String signature) {
        BoutiqueSettingsService.RazorpayConfig config = settingsService.getRazorpayConfig()
                .orElseThrow(() -> new PaymentGatewayException("Card payments are not configured."));
        return verifySignature(config.keySecret(), razorpayOrderId, razorpayPaymentId, signature);
    }

    /** Visible for tests: HMAC-SHA256(order_id + "|" + payment_id, key_secret). */
    static boolean verifySignature(String secret, String orderId, String paymentId, String signature) {
        if (secret == null || secret.isBlank() || orderId == null || paymentId == null || signature == null) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal((orderId + "|" + paymentId).getBytes(StandardCharsets.UTF_8));
            byte[] provided = hexToBytes(signature.trim());
            return provided != null && MessageDigest.isEqual(expected, provided);
        } catch (Exception ex) {
            return false;
        }
    }

    private static byte[] hexToBytes(String hex) {
        if (hex.length() % 2 != 0) return null;
        byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            int hi = Character.digit(hex.charAt(i * 2), 16);
            int lo = Character.digit(hex.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) return null;
            bytes[i] = (byte) ((hi << 4) + lo);
        }
        return bytes;
    }
}
