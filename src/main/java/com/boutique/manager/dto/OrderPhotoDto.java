package com.boutique.manager.dto;

import java.time.LocalDateTime;

public record OrderPhotoDto(
        Long id,
        String fileName,
        String contentType,
        String caption,
        String url,
        LocalDateTime uploadedAt
) {}
