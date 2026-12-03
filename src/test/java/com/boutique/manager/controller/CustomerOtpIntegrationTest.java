package com.boutique.manager.controller;

import com.boutique.manager.model.AppUser;
import com.boutique.manager.model.BoutiqueSettings;
import com.boutique.manager.model.Customer;
import com.boutique.manager.model.SmsProvider;
import com.boutique.manager.model.UserRole;
import com.boutique.manager.repository.AppUserRepository;
import com.boutique.manager.repository.BoutiqueSettingsRepository;
import com.boutique.manager.repository.CustomerRepository;
import com.boutique.manager.service.BoutiqueSettingsService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CustomerOtpIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private BoutiqueSettingsService settingsService;
    @Autowired private BoutiqueSettingsRepository settingsRepository;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @AfterEach
    void restoreSettings() {
        BoutiqueSettings settings = settingsRepository.findById(1L).orElseThrow();
        settings.setOtpEnabled(false);
        settings.setSmsProvider(SmsProvider.NONE);
        settings.setSmsApiKey("");
        settings.setSmsApiSecret("");
        settingsRepository.save(settings);
    }

    @Test
    void registrationRequiresAndConsumesOtp() throws Exception {
        enableConsoleOtp();
        String phone = uniquePhone();

        String otpJson = mockMvc.perform(post("/api/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\",\"purpose\":\"REGISTER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sent").value(true))
                .andExpect(jsonPath("$.devCode").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String code = JsonPath.read(otpJson, "$.devCode");

        mockMvc.perform(post("/api/auth/register-customer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"OTP Buyer","phone":"%s","password":"secret123","otp":"000000"}
                                """.formatted(phone)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/register-customer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"OTP Buyer","phone":"%s","password":"secret123","otp":"%s"}
                                """.formatted(phone, code)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.role").value("CUSTOMER"));

        assertThat(appUserRepository.findByUsernameIgnoreCase(phone)).isPresent();

        // A consumed code cannot be replayed.
        mockMvc.perform(post("/api/auth/register-customer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"OTP Buyer","phone":"%s","password":"another123","otp":"%s"}
                                """.formatted(phone, code)))
                .andExpect(status().isConflict());
    }

    @Test
    void repeatedWrongCodesExhaustTheChallenge() throws Exception {
        enableConsoleOtp();
        String phone = uniquePhone();

        String otpJson = mockMvc.perform(post("/api/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\",\"purpose\":\"REGISTER\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String code = JsonPath.read(otpJson, "$.devCode");

        for (int attempt = 0; attempt < 5; attempt++) {
            mockMvc.perform(post("/api/auth/register-customer")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"name":"Brute Force","phone":"%s","password":"secret123","otp":"000000"}
                                    """.formatted(phone)))
                    .andExpect(status().isBadRequest());
        }

        // The attempt counter survives each rolled-back registration.
        mockMvc.perform(post("/api/auth/register-customer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Brute Force","phone":"%s","password":"secret123","otp":"%s"}
                                """.formatted(phone, code)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Too many")));

        assertThat(appUserRepository.findByUsernameIgnoreCase(phone)).isEmpty();
    }

    @Test
    void passwordResetVerifiesOtpAndChangesPassword() throws Exception {
        enableConsoleOtp();
        String phone = uniquePhone();
        Customer customer = new Customer();
        customer.setName("Reset Buyer");
        customer.setPhone(phone);
        customer.setAddress("");
        customer = customerRepository.save(customer);

        AppUser user = new AppUser();
        user.setUsername(phone);
        user.setFullName("Reset Buyer");
        user.setPasswordHash(passwordEncoder.encode("oldpass1"));
        user.setRole(UserRole.CUSTOMER);
        user.setActive(true);
        user.setCustomer(customer);
        user = appUserRepository.save(user);

        String otpJson = mockMvc.perform(post("/api/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\",\"purpose\":\"RESET_PASSWORD\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.devCode").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String code = JsonPath.read(otpJson, "$.devCode");

        mockMvc.perform(post("/api/auth/password-reset/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"%s","otp":"111111","newPassword":"newpass1"}
                                """.formatted(phone)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/password-reset/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"%s","otp":"%s","newPassword":"newpass1"}
                                """.formatted(phone, code)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reset").value(true));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + phone + "\",\"password\":\"oldpass1\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + phone + "\",\"password\":\"newpass1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CUSTOMER"));

        appUserRepository.deleteById(user.getId());
    }

    @Test
    void unknownPhoneResetRequestDoesNotRevealAccountExistence() throws Exception {
        enableConsoleOtp();
        mockMvc.perform(post("/api/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + uniquePhone() + "\",\"purpose\":\"RESET_PASSWORD\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sent").value(true))
                .andExpect(jsonPath("$.devCode").doesNotExist());
    }

    private void enableConsoleOtp() {
        BoutiqueSettings settings = settingsService.getOrCreateEntity();
        settings.setOtpEnabled(true);
        settings.setSmsProvider(SmsProvider.CONSOLE);
        settingsRepository.save(settings);
    }

    private String uniquePhone() {
        return "9" + String.format("%09d", ThreadLocalRandom.current().nextInt(1_000_000_000));
    }
}
