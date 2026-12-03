package com.boutique.manager.repository;

import com.boutique.manager.model.OtpChallenge;
import com.boutique.manager.model.OtpPurpose;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.time.LocalDateTime;
import java.util.Optional;

public interface OtpChallengeRepository extends JpaRepository<OtpChallenge, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<OtpChallenge> findFirstByPhoneAndPurposeAndConsumedFalseOrderByCreatedAtDesc(
            String phone, OtpPurpose purpose);

    Optional<OtpChallenge> findFirstByPhoneAndPurposeOrderByCreatedAtDesc(String phone, OtpPurpose purpose);

    long countByPhoneAndPurposeAndCreatedAtAfter(String phone, OtpPurpose purpose, LocalDateTime after);

    long deleteByCreatedAtBefore(LocalDateTime before);
}
