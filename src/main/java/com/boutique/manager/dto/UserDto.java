package com.boutique.manager.dto;

import com.boutique.manager.model.UserRole;
import java.time.LocalDateTime;

public record UserDto(
        Long id,
        String username,
        String fullName,
        UserRole role,
        boolean active,
        LocalDateTime createdAt
) {}
