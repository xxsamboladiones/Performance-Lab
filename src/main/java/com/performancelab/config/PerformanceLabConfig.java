package com.performancelab.config;

import com.performancelab.PerformanceLab;
import com.performancelab.module.ModuleRegistry;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Typed holder for PerformanceLab tuning parameters, persisted in
 * config/performancelab.properties. On/off state of each optimization lives
 * in {@link ModuleRegistry} as {@code module.<id>} keys; this class only
 * stores numeric/behavioral parameters. The {@code enabled} field is the
 * master switch gating every module.
 */
public final class PerformanceLabConfig {
    // Default values (also the fallback for missing/invalid keys).
    public static final double DEFAULT_PARTICLE_CULL_DISTANCE = 0.0;
    public static final double DEFAULT_PARTICLE_TICK_DISTANCE = 0.0;
    public static final double DEFAULT_PARTICLE_DENSITY = 1.0;
    public static final int DEFAULT_DYNAMIC_FPS_LIMIT = 15;
    public static final int DEFAULT_ANIMATED_TEXTURE_TICK_INTERVAL = 1;
    public static final double DEFAULT_ENTITY_CULL_DISTANCE = 64.0;
    public static final double DEFAULT_BLOCK_ENTITY_CULL_DISTANCE = 64.0;
    public static final boolean DEFAULT_ENABLED = true;

    /** Master switch: false disables every optimization (vanilla behavior). */
    public static volatile boolean enabled = DEFAULT_ENABLED;

    /** Particles farther than this (blocks) are dropped at spawn and removed during tick. 0 or less disables. */
    public static volatile double particleCullDistance = DEFAULT_PARTICLE_CULL_DISTANCE;
    /** Particles farther than this (blocks) stop simulating physics and only age. 0 or less disables. */
    public static volatile double particleTickDistance = DEFAULT_PARTICLE_TICK_DISTANCE;
    /** Global particle spawn density multiplier (1.0 = vanilla). */
    public static volatile double particleDensity = DEFAULT_PARTICLE_DENSITY;
    /** FPS cap while the window is unfocused (Dynamic FPS-like). 0 or less disables. */
    public static volatile int dynamicFpsLimit = DEFAULT_DYNAMIC_FPS_LIMIT;
    /** Calls between animated-texture frame cycles (Sodium Extra-like). 1 = vanilla. */
    public static volatile int animatedTextureTickInterval = DEFAULT_ANIMATED_TEXTURE_TICK_INTERVAL;
    /** Base entity render-cull distance in blocks (Entity Culling-like). 64 = vanilla, 0 or less disables override. */
    public static volatile double entityCullDistance = DEFAULT_ENTITY_CULL_DISTANCE;
    /** Block entity render-cull distance in blocks (More Culling-like). 0 or less disables (vanilla). */
    public static volatile double blockEntityCullDistance = DEFAULT_BLOCK_ENTITY_CULL_DISTANCE;

    private PerformanceLabConfig() {
    }

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("performancelab.properties");
    }

    public static void load() {
        Path path = configPath();
        Properties props = new Properties();
        if (Files.exists(path)) {
            try (Reader r = Files.newBufferedReader(path)) {
                props.load(r);
            } catch (IOException e) {
                PerformanceLab.LOGGER.warn("Failed to read config, using defaults", e);
            }
        }
        apply(props);
        ModuleRegistry.syncFromProperties(props);
        save(path);
    }

    /** Persists the current parameter and module state. */
    public static void save() {
        save(configPath());
    }

    /** Parses and validates every known key; missing/invalid values fall back to defaults. */
    static void apply(Properties props) {
        enabled = getBoolean(props, "enabled", DEFAULT_ENABLED);
        particleCullDistance = getDouble(props, "particleCullDistance",
                DEFAULT_PARTICLE_CULL_DISTANCE, 0.0, 4096.0);
        particleTickDistance = getDouble(props, "particleTickDistance",
                DEFAULT_PARTICLE_TICK_DISTANCE, 0.0, 4096.0);
        particleDensity = getDouble(props, "particleDensity",
                DEFAULT_PARTICLE_DENSITY, 0.0, 64.0);
        dynamicFpsLimit = getInt(props, "dynamicFpsLimit",
                DEFAULT_DYNAMIC_FPS_LIMIT, 0, 1000);
        animatedTextureTickInterval = getInt(props, "animatedTextureTickInterval",
                DEFAULT_ANIMATED_TEXTURE_TICK_INTERVAL, 1, 1000);
        entityCullDistance = getDouble(props, "entityCullDistance",
                DEFAULT_ENTITY_CULL_DISTANCE, 0.0, 4096.0);
        blockEntityCullDistance = getDouble(props, "blockEntityCullDistance",
                DEFAULT_BLOCK_ENTITY_CULL_DISTANCE, 0.0, 4096.0);
    }

    private static boolean getBoolean(Properties props, String key, boolean fallback) {
        String v = props.getProperty(key);
        if (v == null) {
            return fallback;
        }
        String trimmed = v.trim();
        if (trimmed.equalsIgnoreCase("true")) {
            return true;
        }
        if (trimmed.equalsIgnoreCase("false")) {
            return false;
        }
        PerformanceLab.LOGGER.warn("Invalid boolean for {}: '{}' (expected true/false)", key, v);
        return fallback;
    }

    private static int getInt(Properties props, String key, int fallback, int min, int max) {
        String v = props.getProperty(key);
        if (v == null) {
            return fallback;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            PerformanceLab.LOGGER.warn("Invalid integer for {}: '{}'", key, v);
            return fallback;
        }
        if (parsed < min || parsed > max) {
            int clamped = Math.max(min, Math.min(max, parsed));
            PerformanceLab.LOGGER.warn("Value for {} out of range [{}, {}]: '{}' -> {}", key, min, max, v, clamped);
            return clamped;
        }
        return parsed;
    }

    private static double getDouble(Properties props, String key, double fallback, double min, double max) {
        String v = props.getProperty(key);
        if (v == null) {
            return fallback;
        }
        double parsed;
        try {
            parsed = Double.parseDouble(v.trim());
        } catch (NumberFormatException e) {
            PerformanceLab.LOGGER.warn("Invalid value for {}: '{}'", key, v);
            return fallback;
        }
        if (!Double.isFinite(parsed)) {
            PerformanceLab.LOGGER.warn("Non-finite value for {}: '{}'", key, v);
            return fallback;
        }
        if (parsed < min || parsed > max) {
            double clamped = Math.max(min, Math.min(max, parsed));
            PerformanceLab.LOGGER.warn("Value for {} out of range [{}, {}]: '{}' -> {}", key, min, max, v, clamped);
            return clamped;
        }
        return parsed;
    }

    private static void save(Path path) {
        Properties props = new Properties();
        props.setProperty("enabled", Boolean.toString(enabled));
        props.setProperty("particleCullDistance", Double.toString(particleCullDistance));
        props.setProperty("particleTickDistance", Double.toString(particleTickDistance));
        props.setProperty("particleDensity", Double.toString(particleDensity));
        props.setProperty("dynamicFpsLimit", Integer.toString(dynamicFpsLimit));
        props.setProperty("animatedTextureTickInterval", Integer.toString(animatedTextureTickInterval));
        props.setProperty("entityCullDistance", Double.toString(entityCullDistance));
        props.setProperty("blockEntityCullDistance", Double.toString(blockEntityCullDistance));
        ModuleRegistry.writeTo(props);
        try {
            Files.createDirectories(path.getParent());
            try (Writer w = Files.newBufferedWriter(path)) {
                props.store(w, "PerformanceLab configuration");
            }
        } catch (IOException e) {
            PerformanceLab.LOGGER.warn("Failed to write config", e);
        }
    }
}
