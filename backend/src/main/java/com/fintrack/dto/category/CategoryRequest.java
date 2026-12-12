package com.fintrack.dto.category;

import com.fintrack.domain.enums.CategoryType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CategoryRequest(
    @NotBlank(message = "Category name is required")
    @Size(min = 1, max = 80, message = "Category name must be 1 to 80 characters")
    String name,

    @NotNull(message = "Category type is required")
    CategoryType type,

    @NotBlank(message = "Icon is required")
    @Size(max = 40)
    String icon,

    @NotBlank(message = "Color is required")
    @Size(max = 20)
    String color
) {}
