package com.performancelab;

import com.performancelab.benchmark.BenchmarkExporter;
import com.performancelab.benchmark.BenchmarkResult;
import com.performancelab.benchmark.BenchmarkStatistics;
import com.performancelab.config.PerformanceLabConfig;
import com.performancelab.module.ModuleRegistry;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Benchmark harness. Each run executes N repetitions of a two-condition A/B
 * cycle — baseline (master switch off = vanilla) versus treatment (all
 * modules, or a single module via {@code bench module <id>}). Phase order
 * alternates every repetition to cancel warm-up/drift bias. Per measure
 * phase we collect raw per-tick server durations, per-iteration client loop
 * times (NOT GPU frame time), real wall-clock duration and client tick count.
 * Results aggregate per condition and can be exported as JSON/CSV.
 */
public final class BenchManager {
    private static final int DEFAULT_TICKS = 400;
    private static final int MIN_TICKS = 40;
    private static final int MAX_TICKS = 20_000;
    private static final int DEFAULT_REPS = 1;
    private static final int MAX_REPS = 10;
    private static final String TARGET_ALL = "all";

    private enum Step {
        WARMUP, MEASURE
    }

    private static final class PhasePlan {
        final boolean treatment;

        PhasePlan(boolean treatment) {
            this.treatment = treatment;
        }
    }

    private static final class PhaseResult {
        boolean treatment;
        long wallNanos;
        int serverTicks;
        int clientTicks;
        final List<Long> tickSamples = new ArrayList<>();
        final List<Long> loopSamples = new ArrayList<>();
    }

    private static List<PhasePlan> plan;
    private static int planIndex;
    private static Step step;
    private static int ticksPerPhase;
    private static int warmupTicks;
    private static int repetitions;
    private static int ticksLeft;
    private static ServerLevel benchLevel;
    private static String benchTarget = TARGET_ALL;
    private static boolean previousEnabled;
    private static Map<String, Boolean> moduleSnapshot;
    // Metadata captured during the run: module states must be snapshotted
    // while each condition is actually applied — buildMetadata() runs after
    // the restore, so reading ModuleRegistry there would describe the user's
    // original config instead of what was tested.
    private static Map<String, Boolean> treatmentModuleStates;
    private static boolean treatmentStatesCaptured;
    private static boolean benchModFirst;
    private static UUID reporter;
    private static boolean currentTreatment;
    // Written on the server thread (phase transitions), read/incremented on the
    // client thread (ClientTickEvents) — must be safely published.
    private static volatile boolean clientMeasureActive;
    private static final java.util.concurrent.atomic.AtomicInteger CLIENT_TICKS =
            new java.util.concurrent.atomic.AtomicInteger();
    private static long measureStartNanos;
    private static final List<PhaseResult> phaseResults = new ArrayList<>();
    private static List<BenchmarkResult> lastResults;
    private static Map<String, String> lastMetadata;

    /** Frame-time probe supplied by the client; null on dedicated servers. */
    public interface FrameProbe {
        void start(List<Long> sink);

        void stop();
    }

    private static volatile FrameProbe frameProbe;

    public static void registerFrameProbe(FrameProbe probe) {
        frameProbe = probe;
    }

    private BenchManager() {
    }

    public static boolean isRunning() {
        return plan != null;
    }

    public static void init() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("performancelab")
                        .then(benchCommand())
                        .then(Commands.literal("export")
                                .then(Commands.literal("json")
                                        .executes(ctx -> export(ctx.getSource(), "json")))
                                .then(Commands.literal("csv")
                                        .executes(ctx -> export(ctx.getSource(), "csv"))))));
        ServerTickEvents.END_SERVER_TICK.register(BenchManager::onServerTick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> abort("server stopping"));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> benchCommand() {
        return Commands.literal("bench")
                .executes(ctx -> start(ctx.getSource(), DEFAULT_TICKS, false, DEFAULT_REPS, TARGET_ALL))
                .then(Commands.literal("cancel")
                        .executes(ctx -> {
                            abort("cancelled by user");
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    "PerformanceLab: benchmark cancelled"), false);
                            return 1;
                        }))
                .then(moduleBenchCommand())
                .then(ticksArgument());
    }

    /** {@code bench module <target> [ticks] [mod-first|reps <n>]} */
    private static com.mojang.brigadier.builder.ArgumentBuilder<CommandSourceStack, ?> moduleBenchCommand() {
        return Commands.literal("module")
                .then(Commands.argument("target", StringArgument.string())
                        .executes(ctx -> start(ctx.getSource(), DEFAULT_TICKS, false,
                                DEFAULT_REPS, StringArgument.getString(ctx, "target")))
                        .then(ticksOptions(ctx -> StringArgument.getString(ctx, "target"))));
    }

    /** {@code bench <ticks> [mod-first|reps <n>]} — target fixed to "all". */
    private static com.mojang.brigadier.builder.ArgumentBuilder<CommandSourceStack, ?> ticksArgument() {
        return ticksOptions(ctx -> TARGET_ALL);
    }

    /**
     * Shared {@code <ticks> [mod-first] [reps <n>]} subtree. {@code mod-first}
     * may be combined with {@code reps}; {@code reps} alone keeps vanilla-first
     * order with alternating phases per rep.
     */
    private static com.mojang.brigadier.builder.ArgumentBuilder<CommandSourceStack, ?> ticksOptions(
            java.util.function.Function<com.mojang.brigadier.context.CommandContext<CommandSourceStack>, String> target) {
        return Commands.argument("ticks", IntegerArgument.integer(MIN_TICKS, MAX_TICKS))
                .executes(ctx -> start(ctx.getSource(),
                        IntegerArgument.getInteger(ctx, "ticks"), false, DEFAULT_REPS, target.apply(ctx)))
                .then(Commands.literal("mod-first")
                        .executes(ctx -> start(ctx.getSource(),
                                IntegerArgument.getInteger(ctx, "ticks"), true, DEFAULT_REPS, target.apply(ctx)))
                        .then(Commands.literal("reps")
                                .then(Commands.argument("count", IntegerArgument.integer(1, MAX_REPS))
                                        .executes(ctx -> start(ctx.getSource(),
                                                IntegerArgument.getInteger(ctx, "ticks"), true,
                                                IntegerArgument.getInteger(ctx, "count"), target.apply(ctx))))))
                .then(Commands.literal("reps")
                        .then(Commands.argument("count", IntegerArgument.integer(1, MAX_REPS))
                                .executes(ctx -> start(ctx.getSource(),
                                        IntegerArgument.getInteger(ctx, "ticks"), false,
                                        IntegerArgument.getInteger(ctx, "count"), target.apply(ctx)))));
    }

    private static int start(CommandSourceStack source, int ticks, boolean modFirst,
                            int reps, String target) {
        if (!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_MODERATOR)) {
            source.sendFailure(Component.literal("PerformanceLab: bench requires moderator permissions or higher"));
            return 0;
        }
        if (plan != null) {
            source.sendFailure(Component.literal("PerformanceLab: a benchmark is already running"));
            return 0;
        }
        if (!TARGET_ALL.equals(target) && ModuleRegistry.get(target) == null) {
            source.sendFailure(Component.literal("PerformanceLab: unknown module '" + target
                    + "'. Use /performancelab modules to list them."));
            return 0;
        }
        benchLevel = source.getLevel();
        reporter = source.getEntity() instanceof ServerPlayer p ? p.getUUID() : null;
        previousEnabled = PerformanceLabConfig.enabled;
        moduleSnapshot = ModuleRegistry.snapshot();
        benchTarget = target;
        benchModFirst = modFirst;
        ticksPerPhase = ticks;
        repetitions = reps;
        warmupTicks = Math.max(20, ticks / 10);
        phaseResults.clear();
        lastResults = null;
        lastMetadata = null;
        treatmentModuleStates = null;
        treatmentStatesCaptured = false;

        // Build the phase plan: reps alternating A/B order, mod-first inverts
        // the base order. Each plan entry produces WARMUP + MEASURE.
        plan = new ArrayList<>();
        for (int r = 0; r < reps; r++) {
            boolean treatmentFirst = (r % 2 == 1) != modFirst;
            if (treatmentFirst) {
                plan.add(new PhasePlan(true));
                plan.add(new PhasePlan(false));
            } else {
                plan.add(new PhasePlan(false));
                plan.add(new PhasePlan(true));
            }
        }
        planIndex = 0;
        startPhase(plan.get(0));

        String order = modFirst ? "mod first" : "vanilla first";
        source.sendSuccess(() -> Component.literal(
                "PerformanceLab: benchmarking '" + target + "' — " + ticks + " ticks/phase, "
                        + reps + " rep(s), " + order + ", order alternates each rep. "
                        + "Keep the world loaded."), false);
        return 1;
    }

    private static void startPhase(PhasePlan phasePlan) {
        currentTreatment = phasePlan.treatment;
        applyCondition(currentTreatment);
        if (currentTreatment && !treatmentStatesCaptured) {
            // Snapshot while the treatment condition is actually applied.
            treatmentModuleStates = ModuleRegistry.snapshot();
            treatmentStatesCaptured = true;
        }
        step = Step.WARMUP;
        ticksLeft = warmupTicks;
    }

    private static void applyCondition(boolean treatment) {
        if (!treatment) {
            PerformanceLabConfig.enabled = false;
            return;
        }
        PerformanceLabConfig.enabled = true;
        if (!TARGET_ALL.equals(benchTarget)) {
            ModuleRegistry.disableAllExcept(benchTarget);
        }
    }

    private static void onServerTick(MinecraftServer server) {
        if (plan == null || benchLevel == null) {
            return;
        }
        if (--ticksLeft > 0) {
            return;
        }
        if (step == Step.WARMUP) {
            beginMeasure();
            return;
        }
        endMeasure();
        planIndex++;
        if (planIndex >= plan.size()) {
            finish();
            return;
        }
        startPhase(plan.get(planIndex));
    }

    private static void beginMeasure() {
        step = Step.MEASURE;
        ticksLeft = ticksPerPhase;
        CLIENT_TICKS.set(0);
        clientMeasureActive = true;
        pendingTickSink = new ArrayList<>();
        pendingLoopSink = new ArrayList<>();
        measureStartNanos = System.nanoTime();
        FrameProbe probe = frameProbe;
        if (probe != null) {
            probe.start(pendingLoopSink);
        }
        TickProfiler.startCollecting(benchLevel, pendingTickSink);
    }

    private static List<Long> pendingTickSink;
    private static List<Long> pendingLoopSink;

    private static void endMeasure() {
        clientMeasureActive = false;
        TickProfiler.stopCollecting();
        FrameProbe probe = frameProbe;
        if (probe != null) {
            probe.stop();
        }
        PhaseResult result = new PhaseResult();
        result.treatment = currentTreatment;
        result.wallNanos = System.nanoTime() - measureStartNanos;
        result.serverTicks = ticksPerPhase;
        result.clientTicks = CLIENT_TICKS.get();
        result.tickSamples.addAll(pendingTickSink);
        result.loopSamples.addAll(pendingLoopSink);
        phaseResults.add(result);
        pendingTickSink = null;
        pendingLoopSink = null;
    }

    /** Called from the client tick event; counts client ticks during measure phases. */
    public static void onClientTick() {
        if (clientMeasureActive) {
            CLIENT_TICKS.incrementAndGet();
        }
    }

    private static void finish() {
        PerformanceLabConfig.enabled = previousEnabled;
        if (moduleSnapshot != null) {
            ModuleRegistry.restore(moduleSnapshot);
        }
        clientMeasureActive = false;
        FrameProbe probe = frameProbe;
        if (probe != null) {
            probe.stop();
        }

        lastResults = aggregate();
        lastMetadata = buildMetadata();
        String message = formatReport();
        PerformanceLab.LOGGER.info("{}", message);
        if (reporter != null) {
            MinecraftServer server = benchLevel.getServer();
            ServerPlayer player = server.getPlayerList().getPlayer(reporter);
            if (player != null) {
                for (String line : message.split("\n")) {
                    player.sendSystemMessage(Component.literal(line));
                }
            }
        }
        plan = null;
        benchLevel = null;
        reporter = null;
    }

    private static List<BenchmarkResult> aggregate() {
        List<BenchmarkResult> out = new ArrayList<>();
        for (boolean treatment : new boolean[]{false, true}) {
            List<Long> ticks = new ArrayList<>();
            List<Long> loops = new ArrayList<>();
            int serverTicks = 0;
            int clientTicksTotal = 0;
            long wall = 0;
            int reps = 0;
            for (PhaseResult r : phaseResults) {
                if (r.treatment != treatment) {
                    continue;
                }
                reps++;
                ticks.addAll(r.tickSamples);
                loops.addAll(r.loopSamples);
                serverTicks += r.serverTicks;
                clientTicksTotal += r.clientTicks;
                wall += r.wallNanos;
            }
            if (reps == 0) {
                continue;
            }
            String condition = treatment
                    ? (TARGET_ALL.equals(benchTarget) ? "mod (all modules)" : "module " + benchTarget)
                    : "vanilla (all modules off)";
            out.add(new BenchmarkResult(condition, benchTarget, reps, wall,
                    serverTicks, clientTicksTotal, ticks, loops));
        }
        return out;
    }

    private static Map<String, String> buildMetadata() {
        Map<String, String> meta = new LinkedHashMap<>();
        meta.put("timestamp", Instant.now().toString());
        meta.put("minecraftVersion", net.minecraft.SharedConstants.getCurrentVersion().name());
        meta.put("modVersion", FabricLoader.getInstance().getModContainer(PerformanceLab.MOD_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("unknown"));
        meta.put("javaVersion", System.getProperty("java.version"));
        meta.put("target", benchTarget);
        meta.put("ticksPerPhase", Integer.toString(ticksPerPhase));
        meta.put("warmupTicks", Integer.toString(warmupTicks));
        meta.put("repetitions", Integer.toString(repetitions));
        meta.put("dimension", benchLevel == null ? "?" : benchLevel.dimension().identifier().toString());
        meta.put("phaseOrderInitial", benchModFirst ? "mod-first" : "vanilla-first");
        meta.put("phaseOrderNote", "phase order alternates every repetition");
        meta.put("note", "baseline = master switch off (all modules inert) with tick/frame instrumentation active; "
                + "clientLoop = wall time of Minecraft.runTick per iteration; "
                + "NOT GPU frame time and does NOT include GPU execution or pure VSync wait");
        // moduleSnapshot holds the user's pre-bench config (baseline context);
        // treatmentModuleStates holds what was actually enabled during
        // treatment phases. Both were captured before the restore.
        meta.put("moduleStates.userConfigBeforeBench", moduleStatesString(moduleSnapshot));
        meta.put("moduleStates.treatment", moduleStatesString(treatmentModuleStates));
        return meta;
    }

    private static String moduleStatesString(Map<String, Boolean> states) {
        if (states == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Boolean> e : states.entrySet()) {
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(e.getKey()).append('=').append(e.getValue() ? "on" : "off");
        }
        return sb.toString();
    }

    private static String formatReport() {
        StringBuilder sb = new StringBuilder("PerformanceLab benchmark (")
                .append(benchTarget).append(", ").append(ticksPerPhase)
                .append(" ticks/phase, ").append(repetitions).append(" rep(s)):\n");
        BenchmarkResult vanilla = null;
        BenchmarkResult treatment = null;
        for (BenchmarkResult r : lastResults) {
            sb.append("  ").append(r.condition()).append(":\n");
            sb.append("    server tick  ").append(r.tickStats().summary()).append('\n');
            sb.append("    client loop ").append(r.clientLoopStats().summary()).append('\n');
            sb.append("    observed ~").append(String.format("%.1f", r.clientTicksPerSecond()))
                    .append(" client ticks/s, ~").append(String.format("%.1f", r.serverTicksPerSecond()))
                    .append(" server ticks/s over ")
                    .append(String.format("%.1f", r.measureWallNanos() / 1_000_000_000.0)).append("s\n");
            if (r.condition().startsWith("vanilla")) {
                vanilla = r;
            } else {
                treatment = r;
            }
        }
        if (vanilla != null && treatment != null
                && vanilla.tickStats().hasData() && treatment.tickStats().hasData()) {
            double delta = treatment.tickStats().meanMs() - vanilla.tickStats().meanMs();
            double pct = delta / vanilla.tickStats().meanMs() * 100.0;
            sb.append(String.format("delta (treatment - vanilla): %+.2f ms/tick (%+.1f%%)%n", delta, pct));
            double loopDelta = treatment.clientLoopStats().meanMs() - vanilla.clientLoopStats().meanMs();
            sb.append(String.format("delta (client loop): %+.2f ms/iter (%+.1f%%)%n",
                    loopDelta, vanilla.clientLoopStats().meanMs() != 0
                            ? loopDelta / vanilla.clientLoopStats().meanMs() * 100.0 : Double.NaN));
        }
        sb.append("note: client loop time is wall time of Minecraft.runTick — it is NOT GPU "
                + "frame time and says nothing about GPU-bound scenarios. "
                + "Deltas under ~1ms are within noise; benchmark under load for meaningful results. "
                + "Use /performancelab export json|csv to save this report.");
        return sb.toString();
    }

    private static int export(CommandSourceStack source, String format) {
        if (!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_MODERATOR)) {
            source.sendFailure(Component.literal("PerformanceLab: export requires moderator permissions or higher"));
            return 0;
        }
        if (lastResults == null || lastResults.isEmpty() || lastMetadata == null) {
            source.sendFailure(Component.literal("PerformanceLab: no benchmark results to export — run /performancelab bench first"));
            return 0;
        }
        String content = "json".equals(format)
                ? BenchmarkExporter.toJson(lastResults, lastMetadata)
                : BenchmarkExporter.toCsv(lastResults, lastMetadata);
        String ext = "json".equals(format) ? "json" : "csv";
        Path path = FabricLoader.getInstance().getConfigDir()
                .resolve("performancelab-bench-" + System.currentTimeMillis() + "." + ext);
        try {
            Files.writeString(path, content);
            source.sendSuccess(() -> Component.literal(
                    "PerformanceLab: benchmark exported to " + path), false);
            return 1;
        } catch (IOException | RuntimeException e) {
            PerformanceLab.LOGGER.warn("Failed to export benchmark", e);
            source.sendFailure(Component.literal("PerformanceLab: failed to write export: " + e.getMessage()));
            return 0;
        }
    }

    private static void abort(String reason) {
        if (plan == null) {
            return;
        }
        TickProfiler.stopCollecting();
        PerformanceLabConfig.enabled = previousEnabled;
        if (moduleSnapshot != null) {
            ModuleRegistry.restore(moduleSnapshot);
        }
        clientMeasureActive = false;
        FrameProbe probe = frameProbe;
        if (probe != null) {
            probe.stop();
        }
        PerformanceLab.LOGGER.info("PerformanceLab benchmark aborted ({})", reason);
        plan = null;
        benchLevel = null;
        reporter = null;
    }
}
