package com.boutique.manager.controller;

import com.boutique.manager.dto.TailorRequest;
import com.boutique.manager.dto.TailorWorkloadDto;
import com.boutique.manager.service.TailorService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/tailors")
public class TailorController {

    private final TailorService tailorService;

    public TailorController(TailorService tailorService) {
        this.tailorService = tailorService;
    }

    @GetMapping
    public List<TailorWorkloadDto> getAllTailors() {
        return tailorService.getAllTailorsWithWorkload();
    }

    @PostMapping
    public ResponseEntity<TailorWorkloadDto> createTailor(@Valid @RequestBody TailorRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tailorService.createTailor(request));
    }

    @PutMapping("/{id}")
    public TailorWorkloadDto updateTailor(@PathVariable Long id, @Valid @RequestBody TailorRequest request) {
        return tailorService.updateTailor(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTailor(@PathVariable Long id) {
        tailorService.deleteTailor(id);
        return ResponseEntity.noContent().build();
    }
}
