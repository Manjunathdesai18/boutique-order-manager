package com.boutique.manager.service;

import com.boutique.manager.dto.RegisterCustomerRequest;
import com.boutique.manager.exception.DuplicatePhoneException;
import com.boutique.manager.model.AppUser;
import com.boutique.manager.model.Customer;
import com.boutique.manager.model.OtpPurpose;
import com.boutique.manager.model.UserRole;
import com.boutique.manager.repository.AppUserRepository;
import com.boutique.manager.repository.CustomerRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Self-service customer registration. A phone number that already exists in
 * {@code customers} is automatically linked to that profile (and its past
 * tailoring orders) once the phone has been verified by OTP; otherwise a new
 * customer profile is created. Username for the new login is the 10-digit
 * phone number.
 */
@Service
public class CustomerRegistrationService {

    private final AppUserRepository appUserRepository;
    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;
    private final BoutiqueSettingsService settingsService;
    private final OtpService otpService;

    public CustomerRegistrationService(AppUserRepository appUserRepository,
                                       CustomerRepository customerRepository,
                                       PasswordEncoder passwordEncoder,
                                       BoutiqueSettingsService settingsService,
                                       OtpService otpService) {
        this.appUserRepository = appUserRepository;
        this.customerRepository = customerRepository;
        this.passwordEncoder = passwordEncoder;
        this.settingsService = settingsService;
        this.otpService = otpService;
    }

    @Transactional
    public AppUser registerCustomer(RegisterCustomerRequest request) {
        String name = request.name().trim();
        String phone = request.phone().trim();

        // A customer login already exists for this phone?
        Customer existingCustomer = customerRepository.findByPhone(phone).orElse(null);
        if (existingCustomer != null
                && appUserRepository.findByCustomerId(existingCustomer.getId()).isPresent()) {
            throw new DuplicatePhoneException("An account for this phone number already exists. Please log in.");
        }
        if (appUserRepository.existsByUsernameIgnoreCase(phone)) {
            throw new DuplicatePhoneException("An account for this phone number already exists. Please log in.");
        }

        // When OTP is enabled, prove ownership of the phone before linking
        // any existing tailoring history to this login.
        if (settingsService.isOtpEnabled()) {
            otpService.verify(phone, OtpPurpose.REGISTER, request.otp());
        }

        Customer customer = existingCustomer;
        if (customer == null) {
            customer = new Customer();
            customer.setName(name);
            customer.setPhone(phone);
            customer.setAddress("");
            customerRepository.save(customer);
        }

        AppUser user = new AppUser();
        user.setUsername(phone);
        user.setFullName(name);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(UserRole.CUSTOMER);
        user.setActive(true);
        user.setCustomer(customer);

        return appUserRepository.save(user);
    }

    /** Verifies an OTP and replaces a customer's password. */
    @Transactional
    public void resetPassword(String phone, String otp, String newPassword) {
        String normalized = phone == null ? "" : phone.replaceAll("\\D", "");
        if (normalized.length() > 10) normalized = normalized.substring(normalized.length() - 10);

        AppUser user = appUserRepository.findByUsernameIgnoreCase(normalized)
                .filter(u -> u.getRole() == UserRole.CUSTOMER)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Invalid or expired OTP. Request a new one and try again."));

        otpService.verify(normalized, OtpPurpose.RESET_PASSWORD, otp);
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        appUserRepository.save(user);
    }
}
