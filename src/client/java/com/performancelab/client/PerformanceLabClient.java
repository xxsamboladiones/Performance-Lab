package com.performancelab.client;

import net.fabricmc.api.ClientModInitializer;
import com.performancelab.PerformanceLab;

public class PerformanceLabClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        PerformanceLab.LOGGER.info("PerformanceLab client initialized");
    }
}
