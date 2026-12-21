package com.performancelab.module;

import com.performancelab.PerformanceLab;
import com.performancelab.config.PerformanceLabConfig;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Central registry of optimization modules. Each module has a unique id, a
 * category, an experimental flag and its own enabled state persisted as
 * {@code module.ID} in performancelab.properties. The global
 * {@code enabled} switch in {@link PerformanceLabConfig} remains the master
 * gate: a module only takes effect when both are on.
 *
 * Modules bound to a pre-existing boolean config key (legacy keys such as
 * {@code packetBatching}) read that key as a fallback so old config files
 * keep working; the module.ID key always wins when present.
 */
public final class ModuleRegistry {
    private static final Map<String, PerformanceModule> MODULES = new LinkedHashMap<>();

    private ModuleRegistry() {
    }

    private static final class ModuleImpl implements PerformanceModule {
        private final String id;
        private final String name;
        private final String description;
        private final ModuleCategory category;
        private final boolean experimental;
        private final boolean defaultEnabled;
        private final String legacyKey;
        private volatile boolean enabled;

        ModuleImpl(String id, String name, String description, ModuleCategory category,
                   boolean experimental, boolean defaultEnabled, String legacyKey) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.category = category;
            this.experimental = experimental;
            this.defaultEnabled = defaultEnabled;
            this.legacyKey = legacyKey;
            this.enabled = defaultEnabled;
        }

        @Override public String id() { return id; }
        @Override public String name() { return name; }
        @Override public String description() { return description; }
        @Override public ModuleCategory category() { return category; }
        @Override public boolean isExperimental() { return experimental; }
        @Override public boolean isEnabled() { return enabled; }
        @Override public void setEnabled(boolean value) { enabled = value; }

        boolean defaultEnabled() { return defaultEnabled; }
        String legacyKey() { return legacyKey; }
    }

    private static ModuleImpl register(String id, String name, String description,
                                       ModuleCategory category, boolean experimental,
                                       boolean defaultEnabled, String legacyKey) {
        if (MODULES.containsKey(id)) {
            throw new IllegalStateException("Duplicate PerformanceLab module id: " + id);
        }
        ModuleImpl module = new ModuleImpl(id, name, description, category,
                experimental, defaultEnabled, legacyKey);
        MODULES.put(id, module);
        return module;
    }

    static {
        // --- Particles ---
        register("particles.cull-distance", "Particle cull distance",
                "Drops particles farther than particleCullDistance (blocks) at spawn and during tick. "
                        + "Visual trade-off: distant particles disappear. Default distance is 0 (off).",
                ModuleCategory.PARTICLES, false, true, null);
        register("particles.tick-distance", "Particle tick distance",
                "Particles farther than particleTickDistance stop simulating physics and only age. "
                        + "Visual trade-off: distant particles freeze in place. Default distance is 0 (off).",
                ModuleCategory.PARTICLES, false, true, null);
        register("particles.density", "Particle density",
                "Scales particle spawn rate by particleDensity (1.0 = vanilla). "
                        + "Visual trade-off: fewer particles when below 1.0. Default is 1.0 (no-op).",
                ModuleCategory.PARTICLES, false, true, null);

        // --- Entities ---
        register("entities.cull-distance", "Entity cull distance",
                "Replaces the vanilla entity render-cull distance (64 blocks) with entityCullDistance. "
                        + "Lower values cull more entities; 64 is vanilla-equivalent, 0 disables the override.",
                ModuleCategory.ENTITIES, false, true, null);

        // --- Block entities ---
        register("blockentities.cull-distance", "Block entity cull distance",
                "Skips render-state extraction for block entities beyond min(blockEntityCullDistance, "
                        + "renderer view distance). Experimental and OFF by default: culling at a fixed "
                        + "distance can hide block entities that renderers with larger view distances "
                        + "would draw. Enable only after visual validation.",
                ModuleCategory.BLOCK_ENTITIES, true, false, null);
        register("blockentities.frustum-culling", "Block entity frustum culling",
                "Frustum-culls block entities using the block outline shape plus a margin. "
                        + "Experimental: custom-rendered block entities may still pop in/out.",
                ModuleCategory.BLOCK_ENTITIES, true, false, "blockEntityFrustumCulling");

        // --- World ---
        register("world.datafix-skip", "DataFixer same-version skip",
                "Skips DFU traversal when stored and target data versions are equal. "
                        + "Experimental: same-version data fixes, if any exist, would be skipped.",
                ModuleCategory.WORLD, true, false, null);
        register("world.tick-empty-skip", "Empty tick-container skip",
                "Skips LevelTicks.sortContainersToTick when no tick containers are scheduled. "
                        + "Verified no-op: the vanilla loop cannot execute on an empty map.",
                ModuleCategory.WORLD, false, true, null);

        // --- Worldgen ---
        register("worldgen.noise-lut", "Noise permute LUT",
                "256-entry lookup table for GradientNoise.permute. Verified bit-identical: "
                        + "perms is final and permute(i) == perms[i & 255] & 255.",
                ModuleCategory.WORLDGEN, false, true, null);

        // --- Rendering ---
        register("rendering.weather-cache", "Weather column cache",
                "Caches rain/snow column layout per camera block, invalidated on block changes, "
                        + "chunk load/unload and world change.",
                ModuleCategory.RENDERING, false, true, "cacheWeatherColumns");
        register("rendering.string-width-cache", "String width cache",
                "Per-font bounded LRU cache for StringSplitter.stringWidth measurements.",
                ModuleCategory.RENDERING, false, true, null);
        register("rendering.animated-textures", "Animated texture throttle",
                "Advances animated texture frames every animatedTextureTickInterval calls "
                        + "instead of every call. 1 = vanilla.",
                ModuleCategory.RENDERING, false, true, null);
        register("rendering.dynamic-fps", "Dynamic FPS",
                "Caps the frame rate at dynamicFpsLimit while the window is unfocused. 0 disables.",
                ModuleCategory.RENDERING, false, true, null);
        register("rendering.debug-gizmos", "Debug gizmo early-out",
                "Skips DebugRenderer.emitGizmos work when no debug renderers are enabled.",
                ModuleCategory.RENDERING, false, true, null);

        // --- Memory ---
        register("memory.component-map-equals", "Component map fast equals",
                "Fast path for PatchedDataComponentMap.equals when both maps share the same "
                        + "prototype instance (common for stacks of the same item).",
                ModuleCategory.MEMORY, false, true, null);
        register("memory.player-team-cache", "Player team name cache",
                "Caches PlayerTeam.getFormattedDisplayName, invalidated on display name, "
                        + "style or color changes.",
                ModuleCategory.MEMORY, false, true, null);

        // --- Networking ---
        register("networking.packet-batching", "Packet flush batching",
                "Defers per-packet Netty flushes; Connection.tick flushes once per tick. "
                        + "Experimental: handshake/login/disconnect timing needs dedicated testing.",
                ModuleCategory.NETWORKING, true, false, "packetBatching");

        // --- Redstone ---
        register("redstone.update-dedup", "Redstone update dedup",
                "Drops duplicate pending neighbor updates in CollectingNeighborUpdater. "
                        + "Experimental: parity with vanilla update ordering is not yet proven.",
                ModuleCategory.REDSTONE, true, false, "redstoneUpdateDedup");
    }

    public static PerformanceModule get(String id) {
        return MODULES.get(id);
    }

    public static Collection<PerformanceModule> all() {
        return Collections.unmodifiableCollection(MODULES.values());
    }

    /** Effective state: global master switch AND module flag. */
    public static boolean isActive(String id) {
        PerformanceModule module = MODULES.get(id);
        return module != null && PerformanceLabConfig.enabled && module.isEnabled();
    }

    public static void setEnabled(String id, boolean value) {
        PerformanceModule module = MODULES.get(id);
        if (module == null) {
            throw new IllegalArgumentException("Unknown PerformanceLab module: " + id);
        }
        module.setEnabled(value);
    }

    /** Snapshot of all module flags for benchmark isolation / restore. */
    public static Map<String, Boolean> snapshot() {
        Map<String, Boolean> snapshot = new LinkedHashMap<>();
        for (PerformanceModule module : MODULES.values()) {
            snapshot.put(module.id(), module.isEnabled());
        }
        return snapshot;
    }

    public static void restore(Map<String, Boolean> snapshot) {
        for (Map.Entry<String, Boolean> entry : snapshot.entrySet()) {
            PerformanceModule module = MODULES.get(entry.getKey());
            if (module != null) {
                module.setEnabled(entry.getValue());
            }
        }
    }

    /** Disables every module except {@code keepId} (used by per-module benchmarks). */
    public static void disableAllExcept(String keepId) {
        for (PerformanceModule module : MODULES.values()) {
            module.setEnabled(module.id().equals(keepId));
        }
    }

    /** Reads module flags from properties; module.ID wins, legacy key is fallback. */
    public static void syncFromProperties(Properties props) {
        for (ModuleImpl module : modules()) {
            String value = props.getProperty("module." + module.id());
            if (value == null && module.legacyKey() != null) {
                value = props.getProperty(module.legacyKey());
            }
            module.enabled = parseBoolean(value, module.defaultEnabled(), "module." + module.id());
        }
    }

    /** Writes module flags as module.ID keys. */
    public static void writeTo(Properties props) {
        for (ModuleImpl module : modules()) {
            props.setProperty("module." + module.id(), Boolean.toString(module.enabled));
        }
    }

    private static Collection<ModuleImpl> modules() {
        return MODULES.values().stream().map(m -> (ModuleImpl) m).toList();
    }

    private static boolean parseBoolean(String value, boolean fallback, String key) {
        if (value == null) {
            return fallback;
        }
        String trimmed = value.trim();
        if (trimmed.equalsIgnoreCase("true")) {
            return true;
        }
        if (trimmed.equalsIgnoreCase("false")) {
            return false;
        }
        PerformanceLab.LOGGER.warn("Invalid boolean for {}: '{}' (expected true/false)", key, value);
        return fallback;
    }

    /** Command registration: /performancelab modules, module ID on|off. */
    public static void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("performancelab")
                        .then(Commands.literal("modules")
                                .executes(ctx -> listModules(ctx.getSource())))
                        .then(moduleCommand())));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> moduleCommand() {
        return Commands.literal("module")
                .then(Commands.argument("id", StringArgument.string())
                        .then(Commands.literal("on")
                                .executes(ctx -> setModule(ctx.getSource(),
                                        StringArgument.getString(ctx, "id"), true)))
                        .then(Commands.literal("off")
                                .executes(ctx -> setModule(ctx.getSource(),
                                        StringArgument.getString(ctx, "id"), false))));
    }

    private static int listModules(CommandSourceStack source) {
        for (PerformanceModule module : MODULES.values()) {
            source.sendSystemMessage(Component.literal(
                    (module.isEnabled() ? "[on] " : "[off]") + " " + module.id()
                            + " — " + module.name()
                            + (module.isExperimental() ? " (experimental)" : "")
                            + " [" + module.category() + "]"));
        }
        source.sendSystemMessage(Component.literal(
                PerformanceLabConfig.enabled
                        ? "Master switch: ON — modules marked [on] are active."
                        : "Master switch: OFF — all modules are inert (vanilla behavior)."));
        return MODULES.size();
    }

    private static int setModule(CommandSourceStack source, String id, boolean value) {
        if (!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_MODERATOR)) {
            source.sendFailure(Component.literal(
                    "PerformanceLab: module changes require moderator permissions or higher"));
            return 0;
        }
        PerformanceModule module = MODULES.get(id);
        if (module == null) {
            source.sendFailure(Component.literal("PerformanceLab: unknown module '" + id
                    + "'. Use /performancelab modules to list them."));
            return 0;
        }
        module.setEnabled(value);
        PerformanceLabConfig.save();
        source.sendSuccess(() -> Component.literal(
                "PerformanceLab: module " + id + " " + (value ? "enabled" : "disabled")
                        + (PerformanceLabConfig.enabled ? "" : " (master switch is OFF — still inert)")), false);
        return 1;
    }

}
