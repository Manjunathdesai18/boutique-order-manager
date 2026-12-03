package com.boutique.manager.repository;

import com.boutique.manager.model.StoreCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StoreCategoryRepository extends JpaRepository<StoreCategory, Long> {
    Optional<StoreCategory> findBySlug(String slug);
    boolean existsBySlug(String slug);
    boolean existsByNameIgnoreCase(String name);
    List<StoreCategory> findAllByActiveTrueOrderByDisplayOrderAsc();
    List<StoreCategory> findAllByOrderByDisplayOrderAsc();
}
