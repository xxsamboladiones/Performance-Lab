package com.performancelab;

import com.performancelab.config.PerformanceLabConfig;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * Per-module benchmark harness: measures average server tick time with the
 * whole mod disabled (master switch off) versus enabled, using the same
 * tick-count windows. Results are honest but noisy — meaningful deltas need
 * a loaded world (pregen running, entities, redstone activity).
 */
public final class BenchManager {
    private static final int DEFAULT_TICKS = 400;
    private static final int MIN_TICKS = 40;
    private static final int MAX_TICKS = 20_000;

    private enum Phase {
        IDLE, WARMUP_DISABLED, MEASURE_DISABLED, WARMUP_ENABLED, MEASURE_ENABLED
    }

    private static Phase phase = Phase.IDLE;
    private static int ticksPerPhase;
    private static int warmupTicks;
    private static int ticksLeft;
    private static ServerLevel benchLevel;
    private static boolean previousEnabled;
    private static UUID reporter;
    private static TickProfiler.BenchResult disabledResult;
    private static TickProfiler.BenchResult enabledResult;
    private static boolean clientMeasureActive;
    private static int clientTicksDisabled;
    private static int clientTicksEnabled;
    private static FrameStats disabledFrames;
    private static FrameStats enabledFrames;

    /** Frame-time probe supplied by the client; null on dedicated servers. */
    public interface FrameProbe {
        void start();

        FrameStats stop();
    }

    public record FrameStats(long avgNanos, long maxNanos, int frames) {
    }

    private static volatile FrameProbe frameProbe;

    public static void registerFrameProbe(FrameProbe probe) {
        frameProbe = probe;
    }

    private BenchManager() {
    }

    public static void init() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("performancelab")
                        .then(Commands.literal("bench")
                                .executes(ctx -> start(ctx.getSource(), DEFAULT_TICKS))
                                .then(Commands.argument("ticks", IntegerArgument.integer(MIN_TICKS, MAX_TICKS))
                                        .executes(ctx -> start(ctx.getSource(),
                                                IntegerArgument.getInteger(ctx, "ticks")))))));
        ServerTickEvents.END_SERVER_TICK.register(BenchManager::onServerTick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> abort("server stopping"));
    }

    private static int start(CommandSourceStack source, int ticks) {
        if (!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_MODERATOR)) {
            source.sendFailure(Component.literal("PerformanceLab: bench requires moderator permissions or higher"));
            return 0;
        }
        if (phase != Phase.IDLE) {
            source.sendFailure(Component.literal("PerformanceLab: a benchmark is already running"));
            return 0;
        }
        benchLevel = source.getLevel();
        reporter = source.getEntity() instanceof ServerPlayer p ? p.getUUID() : null;
        previousEnabled = PerformanceLabConfig.enabled;
        disabledResult = null;
        enabledResult = null;
        clientTicksDisabled = 0;
        clientTicksEnabled = 0;
        disabledFrames = null;
        enabledFrames = null;
        ticksPerPhase = ticks;
        warmupTicks = Math.max(20, ticks / 10);

        PerformanceLabConfig.enabled = false;
        phase = Phase.WARMUP_DISABLED;
        ticksLeft = warmupTicks;
        source.sendSuccess(() -> Component.literal(
                "PerformanceLab: benchmarking — " + ticks + " ticks per phase "
                        + "(vanilla baseline first, then mod enabled). Keep the world loaded."), false);
        return 1;
    }

    private static void onServerTick(MinecraftServer server) {
        if (phase == Phase.IDLE) {
            return;
        }
        if (--ticksLeft > 0) {
            return;
        }
        switch (phase) {
            case WARMUP_DISABLED -> {
                phase = Phase.MEASURE_DISABLED;
                ticksLeft = ticksPerPhase;
                clientMeasureActive = true;
                if (frameProbe != null) {
                    frameProbe.start();
                }
                TickProfiler.startCollecting(benchLevel);
            }
            case MEASURE_DISABLED -> {
                disabledResult = TickProfiler.stopCollecting();
                clientMeasureActive = false;
                if (frameProbe != null) {
                    disabledFrames = frameProbe.stop();
                }
                PerformanceLabConfig.enabled = true;
                phase = Phase.WARMUP_ENABLED;
                ticksLeft = warmupTicks;
            }
            case WARMUP_ENABLED -> {
                phase = Phase.MEASURE_ENABLED;
                ticksLeft = ticksPerPhase;
                clientMeasureActive = true;
                if (frameProbe != null) {
                    frameProbe.start();
                }
                TickProfiler.startCollecting(benchLevel);
            }
            case MEASURE_ENABLED -> {
                enabledResult = TickProfiler.stopCollecting();
                clientMeasureActive = false;
                if (frameProbe != null) {
                    enabledFrames = frameProbe.stop();
                }
                PerformanceLabConfig.enabled = previousEnabled;
                report();
                phase = Phase.IDLE;
            }
            default -> phase = Phase.IDLE;
        }
    }

    /** Called from the client tick event; counts client ticks during measure phases. */
    public static void onClientTick() {
        if (!clientMeasureActive) {
            return;
        }
        if (phase == Phase.MEASURE_DISABLED) {
            clientTicksDisabled++;
        } else if (phase == Phase.MEASURE_ENABLED) {
            clientTicksEnabled++;
        }
    }

    private static void report() {
        String message = formatResult();
        PerformanceLab.LOGGER.info("{}", message);
        MinecraftServer server = benchLevel.getServer();
        if (reporter != null) {
            ServerPlayer player = server.getPlayerList().getPlayer(reporter);
            if (player != null) {
                for (String line : message.split("\n")) {
                    player.sendSystemMessage(Component.literal(line));
                }
            }
        }
        benchLevel = null;
        reporter = null;
    }

    private static String formatResult() {
        StringBuilder sb = new StringBuilder("PerformanceLab benchmark (")
                .append(benchLevel == null ? "?" : benchLevel.dimension().identifier())
                .append(", ").append(ticksPerPhase).append(" ticks/phase):\n");
        appendPhase(sb, "vanilla (mod off)", disabledResult, clientTicksDisabled, disabledFrames);
        appendPhase(sb, "mod enabled", enabledResult, clientTicksEnabled, enabledFrames);
        if (disabledResult != null && enabledResult != null
                && disabledResult.avgNanos() > 0 && enabledResult.avgNanos() > 0) {
            double delta = (disabledResult.avgNanos() - enabledResult.avgNanos()) / 1_000_000.0;
            double pct = delta / (disabledResult.avgNanos() / 1_000_000.0) * 100.0;
            sb.append(String.format("delta: %+.2f ms/tick (%+.1f%%)%n", delta, pct));
        }
        sb.append("note: deltas under ~1ms are within noise — benchmark under load "
                + "(pregen running, many entities, redstone activity) for meaningful results.");
        return sb.toString();
    }

    private static void appendPhase(StringBuilder sb, String label, TickProfiler.BenchResult result,
                                    int clientTicks, FrameStats frames) {
        if (result == null || result.ticks() == 0) {
            sb.append("  ").append(label).append(": no data\n");
            return;
        }
        sb.append("  ").append(label)
                .append(": avg ").append(String.format("%.2f", result.avgNanos() / 1_000_000.0)).append(" ms")
                .append(", worst ").append(String.format("%.2f", result.maxNanos() / 1_000_000.0)).append(" ms")
                .append(" (").append(result.ticks()).append(" ticks)");
        double phaseSeconds = ticksPerPhase / 20.0;
        if (clientTicks > 0 && phaseSeconds > 0) {
            sb.append(", ~").append(String.format("%.0f", clientTicks / phaseSeconds)).append(" client ticks/s");
        }
        if (frames != null && frames.frames() > 0 && frames.avgNanos() > 0) {
            double avgMs = frames.avgNanos() / 1_000_000.0;
            sb.append(", render avg ").append(String.format("%.2f", avgMs)).append(" ms/frame")
                    .append(" (~").append(String.format("%.0f", 1000.0 / avgMs)).append(" FPS)");
        }
        sb.append('\n');
    }

    private static void abort(String reason) {
        if (phase == Phase.IDLE) {
            return;
        }
        TickProfiler.stopCollecting();
        PerformanceLabConfig.enabled = previousEnabled;
        clientMeasureActive = false;
        if (frameProbe != null) {
            frameProbe.stop();
        }
        PerformanceLab.LOGGER.info("PerformanceLab benchmark aborted ({})", reason);
        phase = Phase.IDLE;
        benchLevel = null;
        reporter = null;
    }
}
