package com.fintrack.dto.user;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record UserPreferencesDto(
    @NotNull Boolean liquidGlassEnabled,
    @NotBlank String preset,
    @NotNull @Min(0) @Max(60) Integer blurIntensity,
    @NotNull @DecimalMin("0.10") @DecimalMax("0.98") BigDecimal opacity,
    @NotNull @Min(0) @Max(45) Integer refractionStrength,
    @NotNull @Min(100) @Max(240) Integer saturation,
    @NotNull @DecimalMin("0.80") @DecimalMax("1.30") BigDecimal brightness,
    @NotNull @DecimalMin("0.00") @DecimalMax("1.00") BigDecimal specularIntensity,
    @NotBlank String lightSourceMode,
    @NotNull @Min(0) @Max(360) Integer fixedLightAngle,
    @NotNull Boolean noiseEnabled,
    @NotBlank String dynamicBgMode,
    @NotBlank String wallpaper,
    @NotBlank String accentColor,
    @NotBlank String cornerRadius,
    @NotBlank String theme,
    @NotBlank String motionMode,
    @NotNull Boolean hapticsEnabled,
    @NotBlank String performanceMode,
    @NotNull Boolean reduceTransparency,
    @NotNull Boolean highContrast,
    @NotNull Boolean largerText,
    @NotNull Boolean applyToReports
) {}
