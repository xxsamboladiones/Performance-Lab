package com.performancelab;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class PerformanceLab implements ModInitializer {
    public static final String MOD_ID = "performancelab";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        String version = FabricLoader.getInstance()
                .getModContainer(MOD_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
        LOGGER.info("PerformanceLab {} initializing", version);
        com.performancelab.config.PerformanceLabConfig.load();
        PregenManager.init();
        BenchManager.init();
        com.performancelab.module.ModuleRegistry.registerCommands();
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(net.minecraft.commands.Commands.literal("performancelab")
                        .then(net.minecraft.commands.Commands.literal("status")
                                .executes(ctx -> {
                                    int active = 0;
                                    int total = 0;
                                    for (com.performancelab.module.PerformanceModule m
                                            : com.performancelab.module.ModuleRegistry.all()) {
                                        total++;
                                        if (m.isActive()) {
                                            active++;
                                        }
                                    }
                                    ctx.getSource().sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                            "PerformanceLab " + version + " — master switch "
                                                    + (com.performancelab.config.PerformanceLabConfig.enabled ? "ON" : "OFF")
                                                    + ", " + active + "/" + total + " modules active"
                                                    + (BenchManager.isRunning() ? ", benchmark running" : "")));
                                    return 1;
                                }))));
    }
}
