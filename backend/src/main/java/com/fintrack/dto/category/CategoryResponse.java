package com.fintrack.dto.category;

import com.fintrack.domain.enums.CategoryType;

import java.time.Instant;
import java.util.UUID;

public record CategoryResponse(
    UUID id,
    String name,
    CategoryType type,
    String icon,
    String color,
    boolean isDefault,
    Instant createdAt
) {}
