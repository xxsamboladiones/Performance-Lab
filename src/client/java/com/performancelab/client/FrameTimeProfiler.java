package com.performancelab.client;

/**
 * Client-side frame-time collector for /performancelab bench. Mirrors
 * TickProfiler but lives in the client source set because it is fed by a
 * mixin on Minecraft.runTick, which only exists on the client.
 */
public final class FrameTimeProfiler {
    private static boolean collecting;
    private static long sumNanos;
    private static long maxNanos;
    private static int frames;

    private FrameTimeProfiler() {
    }

    public record Result(long avgNanos, long maxNanos, int frames) {
    }

    public static synchronized void start() {
        collecting = true;
        sumNanos = 0;
        maxNanos = 0;
        frames = 0;
    }

    public static synchronized Result stop() {
        collecting = false;
        Result result = new Result(frames > 0 ? sumNanos / frames : -1, maxNanos, frames);
        frames = 0;
        return result;
    }

    public static synchronized void record(long nanos) {
        if (!collecting) {
            return;
        }
        sumNanos += nanos;
        if (nanos > maxNanos) {
            maxNanos = nanos;
        }
        frames++;
    }
}
