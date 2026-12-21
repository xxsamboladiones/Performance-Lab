package com.performancelab;

import java.util.concurrent.atomic.AtomicLong;

public final class WorldVersion {
    private static final AtomicLong TERRAIN_VERSION = new AtomicLong();

    private WorldVersion() {
    }

    public static void bump() {
        TERRAIN_VERSION.incrementAndGet();
    }

    public static long get() {
        return TERRAIN_VERSION.get();
    }
}
