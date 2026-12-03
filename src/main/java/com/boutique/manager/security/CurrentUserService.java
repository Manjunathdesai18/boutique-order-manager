package com.boutique.manager.security;

import com.boutique.manager.exception.ResourceNotFoundException;
import com.boutique.manager.model.AppUser;
import com.boutique.manager.repository.AppUserRepository;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resolves the currently authenticated {@link AppUser} (and its linked
 * customer / tailor ids) for role-scoped portal endpoints.
 */
@Service
public class CurrentUserService {

    private final AppUserRepository appUserRepository;

    public CurrentUserService(AppUserRepository appUserRepository) {
        this.appUserRepository = appUserRepository;
    }

    public boolean isAuthenticated(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }

    @Transactional(readOnly = true)
    public AppUser currentUser(Authentication authentication) {
        if (!isAuthenticated(authentication)) {
            throw new ResourceNotFoundException("Not authenticated.");
        }
        return appUserRepository.findByUsernameIgnoreCase(authentication.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + authentication.getName()));
    }

    @Transactional(readOnly = true)
    public AppUser findOrNull(Authentication authentication) {
        if (!isAuthenticated(authentication)) return null;
        return appUserRepository.findByUsernameIgnoreCase(authentication.getName()).orElse(null);
    }

    /** Linked customer id for ROLE_CUSTOMER, else null. */
    @Transactional(readOnly = true)
    public Long currentCustomerIdOrNull(Authentication authentication) {
        AppUser user = findOrNull(authentication);
        if (user == null || user.getCustomer() == null) return null;
        return user.getCustomer().getId();
    }

    /** Linked customer id for ROLE_CUSTOMER. */
    @Transactional(readOnly = true)
    public Long requireCustomerId(Authentication authentication) {
        AppUser user = currentUser(authentication);
        if (user.getCustomer() == null) {
            throw new ResourceNotFoundException("This account is not linked to a customer profile.");
        }
        return user.getCustomer().getId();
    }

    /** Linked tailor id for ROLE_TAILOR. */
    @Transactional(readOnly = true)
    public Long requireTailorId(Authentication authentication) {
        AppUser user = currentUser(authentication);
        if (user.getTailor() == null) {
            throw new ResourceNotFoundException("This account is not linked to a tailor profile.");
        }
        return user.getTailor().getId();
    }

    /** AppUser id of the current user. */
    @Transactional(readOnly = true)
    public Long requireUserId(Authentication authentication) {
        return currentUser(authentication).getId();
    }
}
