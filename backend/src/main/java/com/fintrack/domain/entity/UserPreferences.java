package com.fintrack.domain.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "user_preferences")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserPreferences extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "liquid_glass_enabled", nullable = false)
    @Builder.Default
    private boolean liquidGlassEnabled = true;

    @Column(nullable = false, length = 30)
    @Builder.Default
    private String preset = "balanced";

    @Column(name = "blur_intensity", nullable = false)
    @Builder.Default
    private Integer blurIntensity = 24;

    @Column(nullable = false, precision = 4, scale = 2)
    @Builder.Default
    private BigDecimal opacity = new BigDecimal("0.56");

    @Column(name = "refraction_strength", nullable = false)
    @Builder.Default
    private Integer refractionStrength = 18;

    @Column(nullable = false)
    @Builder.Default
    private Integer saturation = 175;

    @Column(nullable = false, precision = 4, scale = 2)
    @Builder.Default
    private BigDecimal brightness = new BigDecimal("1.04");

    @Column(name = "specular_intensity", nullable = false, precision = 4, scale = 2)
    @Builder.Default
    private BigDecimal specularIntensity = new BigDecimal("0.65");

    @Column(name = "light_source_mode", nullable = false, length = 20)
    @Builder.Default
    private String lightSourceMode = "pointer";

    @Column(name = "fixed_light_angle", nullable = false)
    @Builder.Default
    private Integer fixedLightAngle = 135;

    @Column(name = "noise_enabled", nullable = false)
    @Builder.Default
    private boolean noiseEnabled = true;

    @Column(name = "dynamic_bg_mode", nullable = false, length = 30)
    @Builder.Default
    private String dynamicBgMode = "budget_reactive";

    @Column(nullable = false, length = 30)
    @Builder.Default
    private String wallpaper = "aurora";

    @Column(name = "accent_color", nullable = false, length = 20)
    @Builder.Default
    private String accentColor = "indigo";

    @Column(name = "corner_radius", nullable = false, length = 20)
    @Builder.Default
    private String cornerRadius = "rounded";

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String theme = "system";

    @Column(name = "motion_mode", nullable = false, length = 20)
    @Builder.Default
    private String motionMode = "full";

    @Column(name = "haptics_enabled", nullable = false)
    @Builder.Default
    private boolean hapticsEnabled = true;

    @Column(name = "performance_mode", nullable = false, length = 20)
    @Builder.Default
    private String performanceMode = "auto";

    @Column(name = "reduce_transparency", nullable = false)
    @Builder.Default
    private boolean reduceTransparency = false;

    @Column(name = "high_contrast", nullable = false)
    @Builder.Default
    private boolean highContrast = false;

    @Column(name = "larger_text", nullable = false)
    @Builder.Default
    private boolean largerText = false;

    @Column(name = "apply_to_reports", nullable = false)
    @Builder.Default
    private boolean applyToReports = false;
}
