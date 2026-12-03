package com.boutique.manager.controller;

import com.boutique.manager.dto.BoutiqueSettingsDto;
import com.boutique.manager.service.BoutiqueSettingsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Small unauthenticated branding endpoint so the login screen can show the
 * shop's real name before anyone signs in. It exposes no sensitive data.
 */
@RestController
@RequestMapping("/api/public")
public class PublicController {

    private final BoutiqueSettingsService settingsService;

    public PublicController(BoutiqueSettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping("/branding")
    public Map<String, Object> getBranding() {
        BoutiqueSettingsDto settings = settingsService.getSettings();
        return Map.of(
                "shopName", settings.shopName(),
                "shopTagline", settings.shopTagline() == null ? "" : settings.shopTagline()
        );
    }
}
