package com.boutique.manager.service;

import com.boutique.manager.dto.ChangePasswordRequest;
import com.boutique.manager.dto.CreateUserRequest;
import com.boutique.manager.dto.UserDto;
import com.boutique.manager.exception.ResourceNotFoundException;
import com.boutique.manager.model.AppUser;
import com.boutique.manager.model.UserRole;
import com.boutique.manager.repository.CustomerRepository;
import com.boutique.manager.repository.TailorRepository;
import com.boutique.manager.repository.AppUserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UserService {

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final TailorRepository tailorRepository;
    private final CustomerRepository customerRepository;

    public UserService(AppUserRepository appUserRepository, PasswordEncoder passwordEncoder,
                       TailorRepository tailorRepository, CustomerRepository customerRepository) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.tailorRepository = tailorRepository;
        this.customerRepository = customerRepository;
    }

    @Transactional(readOnly = true)
    public List<UserDto> listUsers() {
        return appUserRepository.findAllByOrderByCreatedAtAsc()
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public UserDto findByUsername(String username) {
        AppUser user = appUserRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + username));
        return toDto(user);
    }

    @Transactional
    public UserDto createUser(CreateUserRequest request) {
        String cleanUsername = request.username().trim().toLowerCase();
        if (appUserRepository.existsByUsernameIgnoreCase(cleanUsername)) {
            throw new IllegalStateException("Username '" + cleanUsername + "' is already taken.");
        }

        AppUser user = new AppUser();
        user.setUsername(cleanUsername);
        user.setFullName(request.fullName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(request.role());
        user.setActive(true);
        if (request.tailorId() != null) {
            user.setTailor(tailorRepository.findById(request.tailorId())
                    .orElseThrow(() -> new ResourceNotFoundException("Tailor not found with ID: " + request.tailorId())));
        }
        if (request.customerId() != null) {
            user.setCustomer(customerRepository.findById(request.customerId())
                    .orElseThrow(() -> new ResourceNotFoundException("Customer not found with ID: " + request.customerId())));
        }

        return toDto(appUserRepository.save(user));
    }

    @Transactional
    public UserDto updateRoleOrStatus(Long id, UserRole role, Boolean active, String actingUsername) {
        AppUser user = appUserRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));

        if (active != null) {
            if (!active && user.getUsername().equalsIgnoreCase(actingUsername)) {
                throw new IllegalStateException("You cannot deactivate your own active account.");
            }
            user.setActive(active);
        }
        if (role != null) {
            user.setRole(role);
        }
        return toDto(appUserRepository.save(user));
    }

    @Transactional
    public void changeOwnPassword(String username, ChangePasswordRequest request) {
        AppUser user = appUserRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + username));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Current password is incorrect.");
        }
        if (request.currentPassword().equals(request.newPassword())) {
            throw new IllegalArgumentException("New password must be different from current password.");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        appUserRepository.save(user);
    }

    @Transactional
    public void resetPassword(Long id, String newPassword) {
        AppUser user = appUserRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        if (newPassword == null || newPassword.length() < 6) {
            throw new IllegalArgumentException("New password must be at least 6 characters.");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        appUserRepository.save(user);
    }

    private UserDto toDto(AppUser u) {
        return new UserDto(u.getId(), u.getUsername(), u.getFullName(), u.getRole(), u.isActive(), u.getCreatedAt());
    }
}
