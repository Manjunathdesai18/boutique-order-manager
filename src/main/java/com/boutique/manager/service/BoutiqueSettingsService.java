package com.boutique.manager.service;

import com.boutique.manager.dto.BoutiqueSettingsDto;
import com.boutique.manager.model.BoutiqueSettings;
import com.boutique.manager.model.SmsProvider;
import com.boutique.manager.model.SmtpSecurity;
import com.boutique.manager.repository.BoutiqueSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

@Service
public class BoutiqueSettingsService {

    private static final Long SINGLETON_ID = 1L;

    private final BoutiqueSettingsRepository settingsRepository;

    public BoutiqueSettingsService(BoutiqueSettingsRepository settingsRepository) {
        this.settingsRepository = settingsRepository;
    }

    /** Internal-only gateway credentials. Never serialise this record. */
    public record RazorpayConfig(String keyId, String keySecret) {}

    /** Internal-only SMS gateway configuration. */
    public record SmsConfig(SmsProvider provider, String apiKey, String apiSecret,
                            String senderId, String templateId,
                            String countryCode, String shopName) {}

    /** Internal-only SMTP configuration. */
    public record EmailConfig(String host, int port, String username, String password,
                              SmtpSecurity security, String fromAddress, String fromName,
                              String ownerEmail) {}

    @Transactional
    public BoutiqueSettings getOrCreateEntity() {
        return settingsRepository.findById(SINGLETON_ID)
                .orElseGet(() -> {
                    BoutiqueSettings defaults = new BoutiqueSettings();
                    defaults.setId(SINGLETON_ID);
                    return settingsRepository.save(defaults);
                });
    }

    @Transactional
    public BoutiqueSettingsDto getSettings() {
        return toDto(getOrCreateEntity());
    }

    @Transactional(readOnly = true)
    public Optional<RazorpayConfig> getRazorpayConfig() {
        return settingsRepository.findById(SINGLETON_ID)
                .filter(BoutiqueSettingsService::hasGatewayCredentials)
                .map(s -> new RazorpayConfig(s.getRazorpayKeyId().trim(), s.getRazorpayKeySecret().trim()));
    }

    @Transactional(readOnly = true)
    public boolean isRazorpayConfigured() {
        return settingsRepository.findById(SINGLETON_ID)
                .map(BoutiqueSettingsService::hasGatewayCredentials)
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public boolean isOtpEnabled() {
        return settingsRepository.findById(SINGLETON_ID)
                .map(BoutiqueSettings::isOtpEnabled)
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public boolean isSmsConfigured() {
        return settingsRepository.findById(SINGLETON_ID)
                .map(BoutiqueSettingsService::hasSmsCredentials)
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public Optional<SmsConfig> getSmsConfig() {
        return settingsRepository.findById(SINGLETON_ID)
                .filter(BoutiqueSettingsService::hasSmsCredentials)
                .map(s -> new SmsConfig(
                        s.getSmsProvider(),
                        trim(s.getSmsApiKey()),
                        trim(s.getSmsApiSecret()),
                        trim(s.getSmsSenderId()),
                        trim(s.getSmsTemplateId()),
                        trim(s.getWhatsappCountryCode()),
                        trim(s.getShopName())));
    }

    @Transactional(readOnly = true)
    public boolean isEmailNotificationsEnabled() {
        return settingsRepository.findById(SINGLETON_ID)
                .map(BoutiqueSettings::isEmailNotificationsEnabled)
                .orElse(false);
    }

    /** Studio alert inbox; independent of full SMTP configuration. */
    @Transactional(readOnly = true)
    public String getOwnerEmail() {
        return settingsRepository.findById(SINGLETON_ID)
                .map(s -> trim(s.getOwnerEmail()))
                .orElse("");
    }

    @Transactional(readOnly = true)
    public boolean isEmailConfigured() {
        return settingsRepository.findById(SINGLETON_ID)
                .map(BoutiqueSettingsService::hasEmailConfig)
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public Optional<EmailConfig> getEmailConfig() {
        return settingsRepository.findById(SINGLETON_ID)
                .filter(BoutiqueSettingsService::hasEmailConfig)
                .map(s -> new EmailConfig(
                        trim(s.getSmtpHost()),
                        s.getSmtpPort() == null ? 587 : s.getSmtpPort(),
                        trim(s.getSmtpUsername()),
                        trim(s.getSmtpPassword()),
                        s.getSmtpSecurity() == null ? SmtpSecurity.STARTTLS : s.getSmtpSecurity(),
                        trim(s.getEmailFromAddress()),
                        trim(s.getEmailFromName()),
                        trim(s.getOwnerEmail())));
    }

    @Transactional
    public BoutiqueSettingsDto updateSettings(BoutiqueSettingsDto dto) {
        BoutiqueSettings settings = getOrCreateEntity();
        settings.setShopName(dto.shopName().trim());
        settings.setShopTagline(dto.shopTagline() != null ? dto.shopTagline().trim() : "");
        settings.setShopPhone(dto.shopPhone() != null ? dto.shopPhone().trim() : "");
        settings.setShopAddress(dto.shopAddress() != null ? dto.shopAddress().trim() : "");
        settings.setWhatsappCountryCode(dto.whatsappCountryCode().replaceAll("\\D", ""));
        settings.setGstPercent(dto.gstPercent() != null ? dto.gstPercent() : 0.0);
        settings.setGstin(dto.gstin() != null ? dto.gstin().trim().toUpperCase(Locale.ROOT) : "");
        settings.setUpiId(dto.upiId() != null ? dto.upiId().trim() : "");
        settings.setUpiPayeeName(dto.upiPayeeName() != null ? dto.upiPayeeName().trim() : dto.shopName().trim());

        // The secret is write-only in the API. Leave it untouched when the
        // owner saves the rest of the settings without re-typing it.
        String keyId = dto.razorpayKeyId() != null ? dto.razorpayKeyId().trim() : "";
        boolean keyChanged = !keyId.equals(settings.getRazorpayKeyId() == null ? "" : settings.getRazorpayKeyId().trim());
        settings.setRazorpayKeyId(keyId);
        if (keyId.isBlank()) {
            settings.setRazorpayKeySecret("");
        } else if (dto.razorpayKeySecret() != null && !dto.razorpayKeySecret().isBlank()) {
            settings.setRazorpayKeySecret(dto.razorpayKeySecret().trim());
        } else if (keyChanged) {
            // A new key id without its secret must not inherit the old secret.
            settings.setRazorpayKeySecret("");
        }

        updateSmsSettings(settings, dto);
        updateEmailSettings(settings, dto);

        return toDto(settingsRepository.save(settings));
    }

    private void updateSmsSettings(BoutiqueSettings settings, BoutiqueSettingsDto dto) {
        SmsProvider provider = parseSmsProvider(dto.smsProvider());
        SmsProvider previous = settings.getSmsProvider();
        boolean providerChanged = previous != provider;

        settings.setOtpEnabled(Boolean.TRUE.equals(dto.otpEnabled()));
        settings.setSmsProvider(provider);
        settings.setSmsSenderId(dto.smsSenderId() != null ? dto.smsSenderId().trim() : "");
        settings.setSmsTemplateId(dto.smsTemplateId() != null ? dto.smsTemplateId().trim() : "");

        String apiKey = dto.smsApiKey() != null ? dto.smsApiKey().trim() : "";
        String apiSecret = dto.smsApiSecret() != null ? dto.smsApiSecret().trim() : "";

        if (provider == SmsProvider.NONE || provider == SmsProvider.CONSOLE) {
            settings.setSmsApiKey("");
            settings.setSmsApiSecret("");
            return;
        }
        if (!apiKey.isBlank()) {
            settings.setSmsApiKey(apiKey);
        } else if (providerChanged) {
            settings.setSmsApiKey("");
        }
        if (!apiSecret.isBlank()) {
            settings.setSmsApiSecret(apiSecret);
        } else if (providerChanged) {
            settings.setSmsApiSecret("");
        }
    }

    private void updateEmailSettings(BoutiqueSettings settings, BoutiqueSettingsDto dto) {
        boolean enabled = Boolean.TRUE.equals(dto.emailNotificationsEnabled());
        String host = dto.smtpHost() != null ? dto.smtpHost().trim() : "";
        String previousHost = trim(settings.getSmtpHost());
        boolean hostChanged = !previousHost.equalsIgnoreCase(host);
        settings.setEmailNotificationsEnabled(enabled);
        settings.setSmtpHost(host);
        settings.setSmtpPort(dto.smtpPort() != null ? dto.smtpPort() : 587);
        settings.setSmtpUsername(dto.smtpUsername() != null ? dto.smtpUsername().trim() : "");
        settings.setSmtpSecurity(parseSmtpSecurity(dto.smtpSecurity()));
        settings.setEmailFromAddress(dto.emailFromAddress() != null ? dto.emailFromAddress().trim() : "");
        settings.setEmailFromName(dto.emailFromName() != null ? dto.emailFromName().trim() : "");
        settings.setOwnerEmail(dto.ownerEmail() != null ? dto.ownerEmail().trim() : "");

        String password = dto.smtpPassword() != null ? dto.smtpPassword().trim() : "";
        if (!password.isBlank()) {
            settings.setSmtpPassword(password);
        } else if (host.isBlank() || hostChanged) {
            // A new mail server must not receive the old server's password.
            settings.setSmtpPassword("");
        }
    }

    private static boolean hasGatewayCredentials(BoutiqueSettings settings) {
        return settings.getRazorpayKeyId() != null && !settings.getRazorpayKeyId().isBlank()
                && settings.getRazorpayKeySecret() != null && !settings.getRazorpayKeySecret().isBlank();
    }

    private static boolean hasSmsCredentials(BoutiqueSettings settings) {
        SmsProvider provider = settings.getSmsProvider();
        if (provider == null || provider == SmsProvider.NONE) return false;
        if (provider == SmsProvider.CONSOLE) return true;
        String sender = trim(settings.getSmsSenderId());
        String key = trim(settings.getSmsApiKey());
        if (sender.isBlank() || key.isBlank()) return false;
        return provider != SmsProvider.TWILIO || !trim(settings.getSmsApiSecret()).isBlank();
    }

    private static boolean hasEmailConfig(BoutiqueSettings settings) {
        return settings.isEmailNotificationsEnabled()
                && !trim(settings.getSmtpHost()).isBlank()
                && settings.getSmtpPort() != null
                && settings.getSmtpPort() > 0
                && !trim(settings.getEmailFromAddress()).isBlank();
    }

    private static SmsProvider parseSmsProvider(String value) {
        if (value == null || value.isBlank()) return SmsProvider.NONE;
        try {
            return SmsProvider.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return SmsProvider.NONE;
        }
    }

    private static SmtpSecurity parseSmtpSecurity(String value) {
        if (value == null || value.isBlank()) return SmtpSecurity.STARTTLS;
        try {
            return SmtpSecurity.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return SmtpSecurity.STARTTLS;
        }
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private BoutiqueSettingsDto toDto(BoutiqueSettings s) {
        return new BoutiqueSettingsDto(
                s.getShopName(),
                s.getShopTagline(),
                s.getShopPhone(),
                s.getShopAddress(),
                s.getWhatsappCountryCode(),
                s.getGstPercent(),
                s.getGstin(),
                s.getUpiId(),
                s.getUpiPayeeName(),
                s.getRazorpayKeyId(),
                null, // never expose the secret
                hasGatewayCredentials(s),

                s.isOtpEnabled(),
                s.getSmsProvider() != null ? s.getSmsProvider().name() : SmsProvider.NONE.name(),
                null, // never expose the SMS key
                null, // never expose the SMS secret
                s.getSmsSenderId(),
                s.getSmsTemplateId(),
                hasSmsCredentials(s),

                s.isEmailNotificationsEnabled(),
                s.getSmtpHost(),
                s.getSmtpPort() == null ? 587 : s.getSmtpPort(),
                s.getSmtpUsername(),
                null, // never expose the SMTP password
                s.getSmtpSecurity() != null ? s.getSmtpSecurity().name() : SmtpSecurity.STARTTLS.name(),
                s.getEmailFromAddress(),
                s.getEmailFromName(),
                s.getOwnerEmail(),
                hasEmailConfig(s),

                s.getUpdatedAt()
        );
    }
}
