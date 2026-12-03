package com.boutique.manager.repository;

import com.boutique.manager.model.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByUsernameIgnoreCase(String username);
    boolean existsByUsernameIgnoreCase(String username);
    Optional<AppUser> findByCustomerId(Long customerId);
    Optional<AppUser> findByTailorId(Long tailorId);
    List<AppUser> findAllByOrderByCreatedAtAsc();
}
