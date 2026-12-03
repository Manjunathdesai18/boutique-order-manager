package com.boutique.manager.dto;

import com.boutique.manager.model.UserRole;

/**
 * Owner-only edit of an existing account. A null field means "leave unchanged".
 */
public record UpdateUserRequest(
        UserRole role,
        Boolean active
) {}
