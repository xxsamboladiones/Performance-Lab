package com.performancelab.module;

import com.performancelab.config.PerformanceLabConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class ModuleRegistryTest {

    @AfterEach
    void reset() {
        // Restore defaults so tests do not leak state into each other.
        PerformanceLabConfig.enabled = PerformanceLabConfig.DEFAULT_ENABLED;
        Properties empty = new Properties();
        ModuleRegistry.syncFromProperties(empty);
    }

    @Test
    void registryHasExpectedModulesAndUniqueIds() {
        assertTrue(ModuleRegistry.all().size() >= 15);
        for (PerformanceModule m : ModuleRegistry.all()) {
            assertNotNull(ModuleRegistry.get(m.id()));
            assertNotNull(m.name());
            assertNotNull(m.description());
            assertNotNull(m.category());
        }
    }

    @Test
    void isActiveRequiresGlobalSwitch() {
        PerformanceModule module = ModuleRegistry.get("rendering.weather-cache");
        assertNotNull(module);
        module.setEnabled(true);
        PerformanceLabConfig.enabled = true;
        assertTrue(ModuleRegistry.isActive(module.id()));
        PerformanceLabConfig.enabled = false;
        assertFalse(ModuleRegistry.isActive(module.id()));
        // Module flag untouched by the global switch.
        assertTrue(module.isEnabled());
    }

    @Test
    void experimentalModulesDefaultOff() {
        for (PerformanceModule m : ModuleRegistry.all()) {
            if (m.isExperimental()) {
                assertFalse(m.isEnabled(), m.id() + " should default to off");
            }
        }
    }

    @Test
    void moduleDotIdKeyWinsOverLegacyKey() {
        Properties props = new Properties();
        props.setProperty("module.networking.packet-batching", "true");
        props.setProperty("packetBatching", "false");
        ModuleRegistry.syncFromProperties(props);
        assertTrue(ModuleRegistry.get("networking.packet-batching").isEnabled());

        props = new Properties();
        props.setProperty("packetBatching", "true"); // legacy fallback
        ModuleRegistry.syncFromProperties(props);
        assertTrue(ModuleRegistry.get("networking.packet-batching").isEnabled());

        props = new Properties();
        ModuleRegistry.syncFromProperties(props);
        assertFalse(ModuleRegistry.get("networking.packet-batching").isEnabled());
    }

    @Test
    void invalidModuleBooleanFallsBackToDefault() {
        Properties props = new Properties();
        props.setProperty("module.rendering.weather-cache", "notabool");
        ModuleRegistry.syncFromProperties(props);
        // weather-cache default is enabled
        assertTrue(ModuleRegistry.get("rendering.weather-cache").isEnabled());
    }

    @Test
    void snapshotRestoreRoundTrips() {
        PerformanceModule m = ModuleRegistry.get("rendering.dynamic-fps");
        m.setEnabled(false);
        Map<String, Boolean> snap = ModuleRegistry.snapshot();
        m.setEnabled(true);
        ModuleRegistry.restore(snap);
        assertFalse(m.isEnabled());
    }

    @Test
    void disableAllExceptKeepsOnlyTarget() {
        ModuleRegistry.disableAllExcept("memory.component-map-equals");
        for (PerformanceModule m : ModuleRegistry.all()) {
            assertEquals(m.id().equals("memory.component-map-equals"), m.isEnabled(), m.id());
        }
    }

    @Test
    void unknownModuleIsRejected() {
        assertNull(ModuleRegistry.get("does.not.exist"));
        assertThrows(IllegalArgumentException.class, () -> ModuleRegistry.setEnabled("does.not.exist", true));
    }
}
