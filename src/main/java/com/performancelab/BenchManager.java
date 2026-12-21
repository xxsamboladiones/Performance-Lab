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
        IDLE, WARMUP_A, MEASURE_A, WARMUP_B, MEASURE_B
    }

    private static Phase phase = Phase.IDLE;
    private static int ticksPerPhase;
    private static int warmupTicks;
    private static int ticksLeft;
    private static ServerLevel benchLevel;
    private static boolean previousEnabled;
    /** When true, phase A runs with the mod enabled and phase B vanilla. */
    private static boolean firstPhaseIsMod;
    private static UUID reporter;
    private static TickProfiler.BenchResult firstResult;
    private static TickProfiler.BenchResult secondResult;
    private static boolean clientMeasureActive;
    private static int clientTicksFirst;
    private static int clientTicksSecond;
    private static FrameStats firstFrames;
    private static FrameStats secondFrames;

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
                                .executes(ctx -> start(ctx.getSource(), DEFAULT_TICKS, false))
                                .then(Commands.argument("ticks", IntegerArgument.integer(MIN_TICKS, MAX_TICKS))
                                        .executes(ctx -> start(ctx.getSource(),
                                                IntegerArgument.getInteger(ctx, "ticks"), false))
                                        .then(Commands.literal("mod-first")
                                                .executes(ctx -> start(ctx.getSource(),
                                                        IntegerArgument.getInteger(ctx, "ticks"), true)))))));
        ServerTickEvents.END_SERVER_TICK.register(BenchManager::onServerTick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> abort("server stopping"));
    }

    private static int start(CommandSourceStack source, int ticks, boolean modFirst) {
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
        firstResult = null;
        secondResult = null;
        clientTicksFirst = 0;
        clientTicksSecond = 0;
        firstFrames = null;
        secondFrames = null;
        ticksPerPhase = ticks;
        warmupTicks = Math.max(20, ticks / 10);
        firstPhaseIsMod = modFirst;

        PerformanceLabConfig.enabled = modFirst;
        phase = Phase.WARMUP_A;
        ticksLeft = warmupTicks;
        source.sendSuccess(() -> Component.literal(
                "PerformanceLab: benchmarking — " + ticks + " ticks per phase ("
                        + (modFirst ? "mod enabled first, then vanilla" : "vanilla baseline first, then mod enabled")
                        + "). Keep the world loaded."), false);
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
            case WARMUP_A -> {
                phase = Phase.MEASURE_A;
                ticksLeft = ticksPerPhase;
                beginMeasure();
            }
            case MEASURE_A -> {
                firstResult = TickProfiler.stopCollecting();
                clientMeasureActive = false;
                firstFrames = stopFrames();
                PerformanceLabConfig.enabled = !firstPhaseIsMod;
                phase = Phase.WARMUP_B;
                ticksLeft = warmupTicks;
            }
            case WARMUP_B -> {
                phase = Phase.MEASURE_B;
                ticksLeft = ticksPerPhase;
                beginMeasure();
            }
            case MEASURE_B -> {
                secondResult = TickProfiler.stopCollecting();
                clientMeasureActive = false;
                secondFrames = stopFrames();
                PerformanceLabConfig.enabled = previousEnabled;
                report();
                phase = Phase.IDLE;
            }
            default -> phase = Phase.IDLE;
        }
    }

    private static void beginMeasure() {
        clientMeasureActive = true;
        if (frameProbe != null) {
            frameProbe.start();
        }
        TickProfiler.startCollecting(benchLevel);
    }

    private static FrameStats stopFrames() {
        return frameProbe == null ? null : frameProbe.stop();
    }

    /** Called from the client tick event; counts client ticks during measure phases. */
    public static void onClientTick() {
        if (!clientMeasureActive) {
            return;
        }
        if (phase == Phase.MEASURE_A) {
            clientTicksFirst++;
        } else if (phase == Phase.MEASURE_B) {
            clientTicksSecond++;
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
        appendPhase(sb, firstPhaseIsMod ? "mod enabled (first)" : "vanilla (mod off, first)",
                firstResult, clientTicksFirst, firstFrames);
        appendPhase(sb, firstPhaseIsMod ? "vanilla (mod off, second)" : "mod enabled (second)",
                secondResult, clientTicksSecond, secondFrames);
        TickProfiler.BenchResult vanillaResult = firstPhaseIsMod ? secondResult : firstResult;
        TickProfiler.BenchResult modResult = firstPhaseIsMod ? firstResult : secondResult;
        if (vanillaResult != null && modResult != null
                && vanillaResult.avgNanos() > 0 && modResult.avgNanos() > 0) {
            double delta = (vanillaResult.avgNanos() - modResult.avgNanos()) / 1_000_000.0;
            double pct = delta / (vanillaResult.avgNanos() / 1_000_000.0) * 100.0;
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
