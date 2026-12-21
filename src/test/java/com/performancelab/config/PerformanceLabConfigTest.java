package com.performancelab.config;

import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class PerformanceLabConfigTest {

    private static Properties props(String... kv) {
        Properties p = new Properties();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            p.setProperty(kv[i], kv[i + 1]);
        }
        return p;
    }

    @Test
    void emptyPropertiesYieldDefaults() {
        PerformanceLabConfig.apply(new Properties());
        assertEquals(PerformanceLabConfig.DEFAULT_ENABLED, PerformanceLabConfig.enabled);
        assertEquals(PerformanceLabConfig.DEFAULT_PARTICLE_CULL_DISTANCE, PerformanceLabConfig.particleCullDistance);
        assertEquals(PerformanceLabConfig.DEFAULT_PARTICLE_TICK_DISTANCE, PerformanceLabConfig.particleTickDistance);
        assertEquals(PerformanceLabConfig.DEFAULT_PARTICLE_DENSITY, PerformanceLabConfig.particleDensity);
        assertEquals(PerformanceLabConfig.DEFAULT_DYNAMIC_FPS_LIMIT, PerformanceLabConfig.dynamicFpsLimit);
        assertEquals(PerformanceLabConfig.DEFAULT_ANIMATED_TEXTURE_TICK_INTERVAL, PerformanceLabConfig.animatedTextureTickInterval);
        assertEquals(PerformanceLabConfig.DEFAULT_LIGHT_PROPAGATION_BUDGET, PerformanceLabConfig.lightPropagationBudget);
        assertEquals(PerformanceLabConfig.DEFAULT_PACKET_BATCHING, PerformanceLabConfig.packetBatching);
        assertEquals(PerformanceLabConfig.DEFAULT_REDSTONE_UPDATE_DEDUP, PerformanceLabConfig.redstoneUpdateDedup);
        assertEquals(PerformanceLabConfig.DEFAULT_CACHE_WEATHER_COLUMNS, PerformanceLabConfig.cacheWeatherColumns);
        assertEquals(PerformanceLabConfig.DEFAULT_ENTITY_CULL_DISTANCE, PerformanceLabConfig.entityCullDistance);
        assertEquals(PerformanceLabConfig.DEFAULT_BLOCK_ENTITY_CULL_DISTANCE, PerformanceLabConfig.blockEntityCullDistance);
        assertEquals(PerformanceLabConfig.DEFAULT_BLOCK_ENTITY_FRUSTUM_CULLING, PerformanceLabConfig.blockEntityFrustumCulling);
    }

    @Test
    void validValuesAreApplied() {
        PerformanceLabConfig.apply(props(
                "particleCullDistance", "128.5",
                "particleDensity", "0.5",
                "dynamicFpsLimit", "30",
                "packetBatching", "true",
                "blockEntityFrustumCulling", "false"));
        assertEquals(128.5, PerformanceLabConfig.particleCullDistance);
        assertEquals(0.5, PerformanceLabConfig.particleDensity);
        assertEquals(30, PerformanceLabConfig.dynamicFpsLimit);
        assertTrue(PerformanceLabConfig.packetBatching);
        assertFalse(PerformanceLabConfig.blockEntityFrustumCulling);
    }

    @Test
    void invalidNumbersFallBackToDefault() {
        PerformanceLabConfig.apply(props(
                "particleCullDistance", "not-a-number",
                "particleDensity", "NaN",
                "dynamicFpsLimit", "Infinity",
                "entityCullDistance", ""));
        assertEquals(PerformanceLabConfig.DEFAULT_PARTICLE_CULL_DISTANCE, PerformanceLabConfig.particleCullDistance);
        assertEquals(PerformanceLabConfig.DEFAULT_PARTICLE_DENSITY, PerformanceLabConfig.particleDensity);
        assertEquals(PerformanceLabConfig.DEFAULT_DYNAMIC_FPS_LIMIT, PerformanceLabConfig.dynamicFpsLimit);
        assertEquals(PerformanceLabConfig.DEFAULT_ENTITY_CULL_DISTANCE, PerformanceLabConfig.entityCullDistance);
    }

    @Test
    void fractionalIntegersAreRejected() {
        PerformanceLabConfig.apply(props(
                "dynamicFpsLimit", "30.5",
                "animatedTextureTickInterval", "2.9",
                "lightPropagationBudget", "1e3"));
        assertEquals(PerformanceLabConfig.DEFAULT_DYNAMIC_FPS_LIMIT, PerformanceLabConfig.dynamicFpsLimit);
        assertEquals(PerformanceLabConfig.DEFAULT_ANIMATED_TEXTURE_TICK_INTERVAL, PerformanceLabConfig.animatedTextureTickInterval);
        assertEquals(PerformanceLabConfig.DEFAULT_LIGHT_PROPAGATION_BUDGET, PerformanceLabConfig.lightPropagationBudget);
    }

    @Test
    void outOfRangeValuesAreClamped() {
        PerformanceLabConfig.apply(props(
                "particleCullDistance", "99999",
                "particleDensity", "-5",
                "animatedTextureTickInterval", "0",
                "lightPropagationBudget", "-1"));
        assertEquals(4096.0, PerformanceLabConfig.particleCullDistance);
        assertEquals(0.0, PerformanceLabConfig.particleDensity);
        assertEquals(1, PerformanceLabConfig.animatedTextureTickInterval);
        assertEquals(0, PerformanceLabConfig.lightPropagationBudget);
    }

    @Test
    void invalidBooleansFallBackToDefault() {
        PerformanceLabConfig.apply(props(
                "packetBatching", "yes",
                "cacheWeatherColumns", "1",
                "redstoneUpdateDedup", "maybe"));
        assertEquals(PerformanceLabConfig.DEFAULT_PACKET_BATCHING, PerformanceLabConfig.packetBatching);
        assertEquals(PerformanceLabConfig.DEFAULT_CACHE_WEATHER_COLUMNS, PerformanceLabConfig.cacheWeatherColumns);
        assertEquals(PerformanceLabConfig.DEFAULT_REDSTONE_UPDATE_DEDUP, PerformanceLabConfig.redstoneUpdateDedup);
    }

    @Test
    void masterSwitchParses() {
        PerformanceLabConfig.apply(props("enabled", "false"));
        assertFalse(PerformanceLabConfig.enabled);
        PerformanceLabConfig.apply(props("enabled", "notabool"));
        assertEquals(PerformanceLabConfig.DEFAULT_ENABLED, PerformanceLabConfig.enabled);
    }

    @Test
    void booleanParsingIsCaseInsensitive() {
        PerformanceLabConfig.apply(props(
                "packetBatching", "TRUE",
                "cacheWeatherColumns", "False"));
        assertTrue(PerformanceLabConfig.packetBatching);
        assertFalse(PerformanceLabConfig.cacheWeatherColumns);
    }
}
