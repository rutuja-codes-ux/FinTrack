package com.fintrack.dto.account;

import com.fintrack.domain.enums.AccountType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record AccountRequest(
    @NotBlank(message = "Account name is required")
    @Size(min = 1, max = 100, message = "Account name must be 1 to 100 characters")
    String name,

    @NotNull(message = "Account type is required")
    AccountType type,

    BigDecimal balance,

    @Pattern(regexp = "^[A-Z]{3}$", message = "Currency must be a 3-letter ISO code")
    String currency,

    @Size(max = 20)
    String color,

    @Size(max = 40)
    String icon,

    Boolean isDefault
) {}
