package com.boutique.manager.repository;

import com.boutique.manager.model.BoutiqueSettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BoutiqueSettingsRepository extends JpaRepository<BoutiqueSettings, Long> {
}
