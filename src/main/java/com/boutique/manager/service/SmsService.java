package com.boutique.manager.service;

import com.boutique.manager.model.BoutiqueSettings;
import com.boutique.manager.model.SmsProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Sends OTP messages through the SMS provider selected by the owner.
 * CONSOLE is for local development only; MSG91 and Twilio are production
 * providers. Credentials are read from the settings row, never returned by
 * the API.
 */
@Service
public class SmsService {

    private static final Logger log = LoggerFactory.getLogger(SmsService.class);
    private static final String MSG91_URL = "https://api.msg91.com/api/sendhttp.php";
    private static final String TWILIO_URL = "https://api.twilio.com/2010-04-01/Accounts/{sid}/Messages.json";

    private final RestClient restClient;

    public SmsService() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(8_000);
        requestFactory.setReadTimeout(12_000);
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    public void sendOtp(BoutiqueSettings settings, String phone, String code) {
        SmsProvider provider = settings.getSmsProvider() == null ? SmsProvider.NONE : settings.getSmsProvider();
        if (provider == SmsProvider.NONE) {
            throw new IllegalStateException("SMS is not configured. Add an SMS provider in Settings.");
        }
        String message = "Your " + safeShopName(settings) + " verification code is " + code
                + ". It expires in 10 minutes. Do not share it with anyone.";
        String countryCode = digitsOr(settings.getWhatsappCountryCode(), "91");

        try {
            switch (provider) {
                case CONSOLE -> log.warn("DEV OTP for {} is {} (CONSOLE provider — do not use in production)", phone, code);
                case MSG91 -> sendMsg91(settings, phone, countryCode, message);
                case TWILIO -> sendTwilio(settings, phone, countryCode, message);
                default -> throw new IllegalStateException("Unsupported SMS provider.");
            }
        } catch (RestClientException ex) {
            log.warn("OTP SMS delivery failed via {}: {}", provider, ex.getMessage());
            throw new IllegalStateException("Could not send the OTP right now. Please try again or contact the studio.");
        }
    }

    private void sendMsg91(BoutiqueSettings settings, String phone, String countryCode, String message) {
        String authKey = trim(settings.getSmsApiKey());
        String sender = trim(settings.getSmsSenderId());
        if (authKey.isBlank() || sender.isBlank()) {
            throw new IllegalStateException("MSG91 needs an auth key and sender ID in Settings.");
        }
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(MSG91_URL)
                .queryParam("authkey", authKey)
                .queryParam("mobiles", countryCode + phone)
                .queryParam("message", message)
                .queryParam("sender", sender)
                .queryParam("route", "4")
                .queryParam("country", countryCode);
        String templateId = trim(settings.getSmsTemplateId());
        if (!templateId.isBlank()) {
            builder.queryParam("DLT_TE_ID", templateId);
        }
        restClient.get()
                .uri(builder.build().encode().toUri())
                .retrieve()
                .toBodilessEntity();
    }

    private void sendTwilio(BoutiqueSettings settings, String phone, String countryCode, String message) {
        String accountSid = trim(settings.getSmsApiKey());
        String authToken = trim(settings.getSmsApiSecret());
        String from = trim(settings.getSmsSenderId());
        if (accountSid.isBlank() || authToken.isBlank() || from.isBlank()) {
            throw new IllegalStateException("Twilio needs an Account SID, Auth Token and From number in Settings.");
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("To", "+" + countryCode + phone);
        form.add("From", from);
        form.add("Body", message);
        restClient.post()
                .uri(TWILIO_URL, accountSid)
                .headers(headers -> headers.setBasicAuth(accountSid, authToken))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .toBodilessEntity();
    }

    private static String safeShopName(BoutiqueSettings settings) {
        String name = trim(settings.getShopName());
        return name.isBlank() ? "Airaa" : name;
    }

    private static String digitsOr(String value, String fallback) {
        String digits = value == null ? "" : value.replaceAll("\\D", "");
        return digits.isBlank() ? fallback : digits;
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
