package com.boutique.manager.controller;

import com.boutique.manager.dto.BoutiqueSettingsDto;
import com.boutique.manager.service.BoutiqueSettingsService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    private final BoutiqueSettingsService settingsService;

    public SettingsController(BoutiqueSettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping
    public BoutiqueSettingsDto getSettings() {
        return settingsService.getSettings();
    }

    @PutMapping
    public BoutiqueSettingsDto updateSettings(@Valid @RequestBody BoutiqueSettingsDto request) {
        return settingsService.updateSettings(request);
    }
}
