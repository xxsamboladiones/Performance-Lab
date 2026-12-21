package com.performancelab.module;

/**
 * A single optimizations module. Implementations are registered in
 * {@link ModuleRegistry}; the effective enabled state is
 * {@code PerformanceLabConfig.enabled && module flag}.
 */
public interface PerformanceModule {
    /** Unique stable id, used in commands, config keys and benchmarks. */
    String id();

    /** Human-readable name. */
    String name();

    /** What the module does and any behavioral trade-offs. */
    String description();

    ModuleCategory category();

    /** True when the module changes vanilla behavior in ways not yet fully validated. */
    boolean isExperimental();

    /** Module flag only (ignores the global master switch). */
    boolean isEnabled();

    /** Effective state: global switch AND module flag. */
    default boolean isActive() {
        return com.performancelab.config.PerformanceLabConfig.enabled && isEnabled();
    }

    void setEnabled(boolean enabled);
}
