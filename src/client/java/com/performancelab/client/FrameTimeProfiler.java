package com.performancelab.client;

import java.util.List;

/**
 * Client-side collector for /performancelab bench. Fed by FrameTimeMixin on
 * Minecraft.runTick — one sample per client loop iteration (game logic plus
 * CPU-side render submission). This is NOT GPU frame time: it does not
 * include GPU execution or VSync wait beyond what runTick itself blocks on.
 * Samples are only recorded while a benchmark measure phase is active.
 */
public final class FrameTimeProfiler {
    private static volatile boolean collecting;
    private static List<Long> sink;

    private FrameTimeProfiler() {
    }

    /** Cheap check used by the mixin hot path; safe to call every frame. */
    public static boolean isCollecting() {
        return collecting;
    }

    public static synchronized void start(List<Long> sampleSink) {
        sink = sampleSink;
        collecting = true;
    }

    public static synchronized void stop() {
        collecting = false;
        sink = null;
    }

    /** Called from the render thread via the mixin; no-op when not collecting. */
    public static void record(long nanos) {
        if (!collecting) {
            return;
        }
        synchronized (FrameTimeProfiler.class) {
            if (sink != null) {
                sink.add(nanos);
            }
        }
    }
}
