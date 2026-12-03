package com.boutique.manager.service;

import com.boutique.manager.dto.OtpRequestResponse;
import com.boutique.manager.exception.DuplicatePhoneException;
import com.boutique.manager.model.BoutiqueSettings;
import com.boutique.manager.model.OtpChallenge;
import com.boutique.manager.model.OtpPurpose;
import com.boutique.manager.model.SmsProvider;
import com.boutique.manager.repository.AppUserRepository;
import com.boutique.manager.repository.OtpChallengeRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Locale;

@Service
public class OtpService {

    private static final int CODE_VALID_MINUTES = 10;
    private static final int MAX_ATTEMPTS = 5;
    private static final int MAX_PER_HOUR = 5;
    private static final int RESEND_COOLDOWN_SECONDS = 60;

    private final OtpChallengeRepository otpRepository;
    private final AppUserRepository appUserRepository;
    private final BoutiqueSettingsService settingsService;
    private final SmsService smsService;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom random = new SecureRandom();

    @Value("${app.otp.expose-code:false}")
    private boolean exposeCode;

    public OtpService(OtpChallengeRepository otpRepository,
                      AppUserRepository appUserRepository,
                      BoutiqueSettingsService settingsService,
                      SmsService smsService,
                      PasswordEncoder passwordEncoder) {
        this.otpRepository = otpRepository;
        this.appUserRepository = appUserRepository;
        this.settingsService = settingsService;
        this.smsService = smsService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public OtpRequestResponse requestOtp(String rawPhone, String purposeValue) {
        String phone = normalizePhone(rawPhone);
        OtpPurpose purpose = parsePurpose(purposeValue);
        BoutiqueSettings settings = settingsService.getOrCreateEntity();

        if (!settings.isOtpEnabled()) {
            throw new IllegalStateException("Phone verification is not enabled yet. Please contact the studio.");
        }
        if (settings.getSmsProvider() == null || settings.getSmsProvider() == SmsProvider.NONE) {
            throw new IllegalStateException("SMS is not configured. Please contact the studio.");
        }

        if (purpose == OtpPurpose.REGISTER && appUserRepository.existsByUsernameIgnoreCase(phone)) {
            throw new DuplicatePhoneException("An account for this phone number already exists. Please log in.");
        }

        // Password reset must not reveal whether a phone number is registered.
        if (purpose == OtpPurpose.RESET_PASSWORD && !appUserRepository.existsByUsernameIgnoreCase(phone)) {
            return new OtpRequestResponse(true,
                    "If an account exists for this number, an OTP has been sent.",
                    null, CODE_VALID_MINUTES * 60);
        }

        LocalDateTime now = LocalDateTime.now();
        OtpChallenge last = otpRepository
                .findFirstByPhoneAndPurposeOrderByCreatedAtDesc(phone, purpose)
                .orElse(null);
        if (last != null && last.getCreatedAt().isAfter(now.minusSeconds(RESEND_COOLDOWN_SECONDS))) {
            long wait = RESEND_COOLDOWN_SECONDS - java.time.Duration.between(last.getCreatedAt(), now).getSeconds();
            throw new IllegalStateException("Please wait " + Math.max(1, wait) + " seconds before requesting another OTP.");
        }
        long recent = otpRepository.countByPhoneAndPurposeAndCreatedAtAfter(
                phone, purpose, now.minusHours(1));
        if (recent >= MAX_PER_HOUR) {
            throw new IllegalStateException("Too many OTP requests. Please try again after an hour.");
        }

        // Only the newest code remains valid.
        otpRepository.findFirstByPhoneAndPurposeAndConsumedFalseOrderByCreatedAtDesc(phone, purpose)
                .ifPresent(old -> {
                    old.setConsumed(true);
                    otpRepository.save(old);
                });

        String code = String.format(Locale.ROOT, "%06d", 100000 + random.nextInt(900000));

        // Send first: if the provider rejects the message the transaction
        // rolls back and no unusable challenge is left behind.
        smsService.sendOtp(settings, phone, code);

        OtpChallenge challenge = new OtpChallenge();
        challenge.setPhone(phone);
        challenge.setPurpose(purpose);
        challenge.setCodeHash(passwordEncoder.encode(code));
        challenge.setExpiresAt(now.plusMinutes(CODE_VALID_MINUTES));
        challenge.setCreatedAt(now);
        challenge.setLastSentAt(now);
        otpRepository.save(challenge);

        return new OtpRequestResponse(true,
                "OTP sent to the registered mobile number.",
                exposeCode ? code : null,
                CODE_VALID_MINUTES * 60);
    }

    /**
     * Verifies and consumes the latest live code for this phone + purpose.
     *
     * <p>Runs in its own transaction so a wrong code still commits the
     * attempt counter (and a registration rollback cannot reset it). The
     * issuer only learns that verification failed; the challenge remains
     * usable until its attempts run out.</p>
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW,
            noRollbackFor = IllegalArgumentException.class)
    public void verify(String rawPhone, OtpPurpose purpose, String code) {
        String phone = normalizePhone(rawPhone);
        if (code == null || !code.trim().matches("^[0-9]{6}$")) {
            throw new IllegalArgumentException("Enter the 6-digit OTP sent to your phone.");
        }
        OtpChallenge challenge = otpRepository
                .findFirstByPhoneAndPurposeAndConsumedFalseOrderByCreatedAtDesc(phone, purpose)
                .orElseThrow(() -> new IllegalArgumentException("Request a new OTP and try again."));

        LocalDateTime now = LocalDateTime.now();
        if (challenge.getExpiresAt().isBefore(now)) {
            challenge.setConsumed(true);
            otpRepository.save(challenge);
            throw new IllegalArgumentException("That OTP has expired. Request a new one.");
        }
        if (challenge.getAttempts() >= MAX_ATTEMPTS) {
            challenge.setConsumed(true);
            otpRepository.save(challenge);
            throw new IllegalArgumentException("Too many incorrect attempts. Request a new OTP.");
        }
        if (!passwordEncoder.matches(code.trim(), challenge.getCodeHash())) {
            challenge.setAttempts(challenge.getAttempts() + 1);
            otpRepository.save(challenge);
            throw new IllegalArgumentException("Incorrect OTP. Please check the code and try again.");
        }

        challenge.setConsumed(true);
        otpRepository.save(challenge);
    }

    @Transactional
    public void deleteExpiredChallenges() {
        otpRepository.deleteByCreatedAtBefore(LocalDateTime.now().minusHours(24));
    }

    private static String normalizePhone(String value) {
        String digits = value == null ? "" : value.replaceAll("\\D", "");
        if (digits.length() > 10) digits = digits.substring(digits.length() - 10);
        if (digits.length() != 10) {
            throw new IllegalArgumentException("Phone number must be exactly 10 digits.");
        }
        return digits;
    }

    private static OtpPurpose parsePurpose(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("OTP purpose is required.");
        }
        try {
            return OtpPurpose.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("OTP purpose must be REGISTER or RESET_PASSWORD.");
        }
    }
}
