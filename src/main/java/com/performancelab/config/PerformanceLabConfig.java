package com.performancelab.config;

import com.performancelab.PerformanceLab;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class PerformanceLabConfig {
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("performancelab.properties");

    /** Particles farther than this (blocks) are dropped at spawn and removed during tick. */
    public static double particleCullDistance = 96.0;
    /** FPS cap while the window is unfocused (Dynamic FPS-like). 0 or less disables. */
    public static int dynamicFpsLimit = 15;
    /** Calls between animated-texture frame cycles (Sodium Extra-like). 1 = vanilla. */
    public static int animatedTextureTickInterval = 1;
    /** Max light-propagation entries processed per engine per tick (ScalableLux-like). 0 or less = unlimited. */
    public static int lightPropagationBudget = 0;
    /** Defer per-packet Netty flushes; Connection.tick flushes once per tick instead (Krypton-like). */
    public static boolean packetBatching = false;
    /** Drop duplicate pending redstone neighbor updates (Alternate Current-like). */
    public static boolean redstoneUpdateDedup = false;
    /** Particles farther than this (blocks) stop simulating physics and only age. */
    public static double particleTickDistance = 32.0;
    /** Global particle spawn density multiplier (1.0 = vanilla). */
    public static double particleDensity = 1.0;
    /** Cache weather column layout instead of rebuilding it every frame (Sodium-like). */
    public static boolean cacheWeatherColumns = true;
    /** Ticks between full fluid scans for stationary dry entities (Lithium-like). 1 = vanilla. */
    public static int fluidScanInterval = 1;
    /** Base entity render-cull distance in blocks (Entity Culling-like). 64 = vanilla, 0 or less disables override. */
    public static double entityCullDistance = 64.0;
    /** Block entity render-cull distance in blocks (More Culling-like). 0 or less disables (vanilla). */
    public static double blockEntityCullDistance = 64.0;
    /** Frustum-cull block entities outside the camera view (Enhanced Block Entities-like). */
    public static boolean blockEntityFrustumCulling = true;

    private PerformanceLabConfig() {
    }

    public static void load() {
        Properties props = new Properties();
        if (Files.exists(PATH)) {
            try (Reader r = Files.newBufferedReader(PATH)) {
                props.load(r);
            } catch (IOException e) {
                PerformanceLab.LOGGER.warn("Failed to read config, using defaults", e);
            }
        }
        particleCullDistance = getDouble(props, "particleCullDistance", particleCullDistance);
        particleTickDistance = getDouble(props, "particleTickDistance", particleTickDistance);
        particleDensity = getDouble(props, "particleDensity", particleDensity);
        dynamicFpsLimit = (int) getDouble(props, "dynamicFpsLimit", dynamicFpsLimit);
        animatedTextureTickInterval = (int) getDouble(props, "animatedTextureTickInterval", animatedTextureTickInterval);
        lightPropagationBudget = (int) getDouble(props, "lightPropagationBudget", lightPropagationBudget);
        packetBatching = getBoolean(props, "packetBatching", packetBatching);
        redstoneUpdateDedup = getBoolean(props, "redstoneUpdateDedup", redstoneUpdateDedup);
        cacheWeatherColumns = getBoolean(props, "cacheWeatherColumns", cacheWeatherColumns);
        fluidScanInterval = (int) getDouble(props, "fluidScanInterval", fluidScanInterval);
        entityCullDistance = getDouble(props, "entityCullDistance", entityCullDistance);
        blockEntityCullDistance = getDouble(props, "blockEntityCullDistance", blockEntityCullDistance);
        blockEntityFrustumCulling = getBoolean(props, "blockEntityFrustumCulling", blockEntityFrustumCulling);
        save();
    }

    private static boolean getBoolean(Properties props, String key, boolean fallback) {
        String v = props.getProperty(key);
        return v == null ? fallback : Boolean.parseBoolean(v.trim());
    }

    private static double getDouble(Properties props, String key, double fallback) {
        String v = props.getProperty(key);
        if (v == null) {
            return fallback;
        }
        try {
            double parsed = Double.parseDouble(v.trim());
            if (!Double.isFinite(parsed)) {
                PerformanceLab.LOGGER.warn("Non-finite config value for {}", key);
                return fallback;
            }
            return parsed;
        } catch (NumberFormatException e) {
            PerformanceLab.LOGGER.warn("Invalid value for {}: '{}'", key, v);
            return fallback;
        }
    }

    private static void save() {
        Properties props = new Properties();
        props.setProperty("particleCullDistance", Double.toString(particleCullDistance));
        props.setProperty("particleTickDistance", Double.toString(particleTickDistance));
        props.setProperty("particleDensity", Double.toString(particleDensity));
        props.setProperty("dynamicFpsLimit", Integer.toString(dynamicFpsLimit));
        props.setProperty("animatedTextureTickInterval", Integer.toString(animatedTextureTickInterval));
        props.setProperty("lightPropagationBudget", Integer.toString(lightPropagationBudget));
        props.setProperty("packetBatching", Boolean.toString(packetBatching));
        props.setProperty("redstoneUpdateDedup", Boolean.toString(redstoneUpdateDedup));
        props.setProperty("cacheWeatherColumns", Boolean.toString(cacheWeatherColumns));
        props.setProperty("fluidScanInterval", Integer.toString(fluidScanInterval));
        props.setProperty("entityCullDistance", Double.toString(entityCullDistance));
        props.setProperty("blockEntityCullDistance", Double.toString(blockEntityCullDistance));
        props.setProperty("blockEntityFrustumCulling", Boolean.toString(blockEntityFrustumCulling));
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer w = Files.newBufferedWriter(PATH)) {
                props.store(w, "PerformanceLab configuration");
            }
        } catch (IOException e) {
            PerformanceLab.LOGGER.warn("Failed to write config", e);
        }
    }
}
