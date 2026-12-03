package com.boutique.manager.repository;

import com.boutique.manager.model.Tailor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TailorRepository extends JpaRepository<Tailor, Long> {
    List<Tailor> findAllByOrderByNameAsc();
    List<Tailor> findByActiveTrueOrderByNameAsc();
}
