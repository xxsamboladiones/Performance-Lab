package com.performancelab.client;

import net.fabricmc.api.ClientModInitializer;
import com.performancelab.PerformanceLab;
import com.performancelab.WorldVersion;

public class PerformanceLabClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        PerformanceLab.LOGGER.info("PerformanceLab client initialized");
        // Chunk load/unload changes which weather columns are available, so
        // caches keyed on WorldVersion must be invalidated on both events.
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_LOAD
                .register((chunk, world) -> WorldVersion.bump());
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_UNLOAD
                .register((chunk, world) -> WorldVersion.bump());
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK
                .register(client -> com.performancelab.BenchManager.onClientTick());
        com.performancelab.BenchManager.registerFrameProbe(new com.performancelab.BenchManager.FrameProbe() {
            @Override
            public void start() {
                com.performancelab.client.FrameTimeProfiler.start();
            }

            @Override
            public com.performancelab.BenchManager.FrameStats stop() {
                com.performancelab.client.FrameTimeProfiler.Result r =
                        com.performancelab.client.FrameTimeProfiler.stop();
                return new com.performancelab.BenchManager.FrameStats(r.avgNanos(), r.maxNanos(), r.frames());
            }
        });
    }
}
