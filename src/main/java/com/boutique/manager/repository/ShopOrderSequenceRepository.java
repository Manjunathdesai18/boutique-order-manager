package com.boutique.manager.repository;

import com.boutique.manager.model.ShopOrderSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ShopOrderSequenceRepository extends JpaRepository<ShopOrderSequence, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM ShopOrderSequence s WHERE s.seqYear = :year")
    Optional<ShopOrderSequence> findBySeqYearForUpdate(@Param("year") Integer year);
}
