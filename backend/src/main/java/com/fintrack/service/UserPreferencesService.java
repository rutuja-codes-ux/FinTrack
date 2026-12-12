package com.fintrack.service;

import com.fintrack.domain.entity.User;
import com.fintrack.domain.entity.UserPreferences;
import com.fintrack.dto.user.UserPreferencesDto;
import com.fintrack.repository.UserPreferencesRepository;
import com.fintrack.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Manages persisted LiquidGlass appearance, motion, accessibility, and report rendering preferences per user.
 */
@Service
@RequiredArgsConstructor
public class UserPreferencesService {

    private final UserPreferencesRepository preferencesRepository;
    private final UserRepository userRepository;
    private final UserService userService;

    @Transactional
    public UserPreferencesDto getPreferences(UUID userId) {
        UserPreferences entity = preferencesRepository.findByUserId(userId)
            .orElseGet(() -> createDefaultPreferences(userId));
        return toDto(entity);
    }

    @Transactional
    public UserPreferencesDto updatePreferences(UUID userId, UserPreferencesDto dto) {
        UserPreferences entity = preferencesRepository.findByUserId(userId)
            .orElseGet(() -> createDefaultPreferences(userId));

        entity.setLiquidGlassEnabled(dto.liquidGlassEnabled());
        entity.setPreset(dto.preset().trim().toLowerCase());
        entity.setBlurIntensity(dto.blurIntensity());
        entity.setOpacity(dto.opacity());
        entity.setRefractionStrength(dto.refractionStrength());
        entity.setSaturation(dto.saturation());
        entity.setBrightness(dto.brightness());
        entity.setSpecularIntensity(dto.specularIntensity());
        entity.setLightSourceMode(dto.lightSourceMode().trim().toLowerCase());
        entity.setFixedLightAngle(dto.fixedLightAngle());
        entity.setNoiseEnabled(dto.noiseEnabled());
        entity.setDynamicBgMode(dto.dynamicBgMode().trim().toLowerCase());
        entity.setWallpaper(dto.wallpaper().trim().toLowerCase());
        entity.setAccentColor(dto.accentColor().trim().toLowerCase());
        entity.setCornerRadius(dto.cornerRadius().trim().toLowerCase());
        entity.setTheme(dto.theme().trim().toLowerCase());
        entity.setMotionMode(dto.motionMode().trim().toLowerCase());
        entity.setHapticsEnabled(dto.hapticsEnabled());
        entity.setPerformanceMode(dto.performanceMode().trim().toLowerCase());
        entity.setReduceTransparency(dto.reduceTransparency());
        entity.setHighContrast(dto.highContrast());
        entity.setLargerText(dto.largerText());
        entity.setApplyToReports(dto.applyToReports());

        // Keep top-level user theme and accent fields synchronized
        User user = entity.getUser();
        user.setThemePreference(entity.getTheme());
        user.setAccentColor(entity.getAccentColor());
        userRepository.save(user);

        return toDto(preferencesRepository.save(entity));
    }

    private UserPreferences createDefaultPreferences(UUID userId) {
        User user = userService.getUserOrThrow(userId);
        return preferencesRepository.save(UserPreferences.builder()
            .user(user)
            .theme(user.getThemePreference() != null ? user.getThemePreference() : "system")
            .accentColor(user.getAccentColor() != null ? user.getAccentColor() : "indigo")
            .build());
    }

    private UserPreferencesDto toDto(UserPreferences p) {
        return new UserPreferencesDto(
            p.isLiquidGlassEnabled(),
            p.getPreset(),
            p.getBlurIntensity(),
            p.getOpacity(),
            p.getRefractionStrength(),
            p.getSaturation(),
            p.getBrightness(),
            p.getSpecularIntensity(),
            p.getLightSourceMode(),
            p.getFixedLightAngle(),
            p.isNoiseEnabled(),
            p.getDynamicBgMode(),
            p.getWallpaper(),
            p.getAccentColor(),
            p.getCornerRadius(),
            p.getTheme(),
            p.getMotionMode(),
            p.isHapticsEnabled(),
            p.getPerformanceMode(),
            p.isReduceTransparency(),
            p.isHighContrast(),
            p.isLargerText(),
            p.isApplyToReports()
        );
    }
}
