package com.boutique.manager.dto;

/**
 * Assigns (or clears, by passing a null tailorId) a karigar for one garment
 * line item. When no explicit wage is supplied the tailor's default piece
 * rate is applied.
 */
public record AssignTailorRequest(
        Long tailorId,
        Double tailorWage
) {}
