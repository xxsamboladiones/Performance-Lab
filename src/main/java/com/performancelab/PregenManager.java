package com.performancelab;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Chunky-style chunk pre-generation, processed as bounded tasks instead of a
 * single giant forced region. Each task walks its chunk queue a few chunks
 * per tick, holds a short FORCED ticket per chunk so it finishes generating,
 * then releases the ticket. Tasks are owned, cancellable and capped.
 */
public final class PregenManager {
    /** Hard cap on the square radius (chunks) per task. */
    private static final int MAX_RADIUS = 64;
    /** Maximum number of tasks running at the same time across all levels. */
    private static final int MAX_ACTIVE_TASKS = 4;
    /** Chunks forced per task per server tick. */
    private static final int CHUNKS_PER_TICK = 32;
    /** Fallback deadline: release the ticket anyway if the chunk never reports loaded. */
    private static final int MAX_TICKET_HOLD_TICKS = 600;
    /** Global cap on simultaneously force-loaded pregen chunks across all tasks. */
    private static final int MAX_OUTSTANDING_TICKETS = 384;
    /**
     * Dedicated ticket type for pregen. TicketStorage matches tickets by
     * TicketType <em>reference</em> (isTicketSameTypeAndLevel uses ==), so this
     * instance can never collide with vanilla TicketType.FORCED or player
     * tickets — releasing a pregen ticket cannot remove a /forceloaded chunk.
     * Flags: LOADING | SIMULATION | CAN_EXPIRE_IF_UNLOADED. PERSIST is
     * deliberately absent so pregen chunks are not marked force-loaded and
     * saved indefinitely; timeout 0 means the ticket never self-expires — the
     * task deadline in {@link PendingRelease} handles cleanup instead.
     */
    private static final TicketType PREGEN_TICKET = new TicketType(0L,
            TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_CAN_EXPIRE_IF_UNLOADED);
    /** Permission required to start a pregen task (COMMANDS_MODERATOR). */
    private static final net.minecraft.server.permissions.Permission REQUIRED_PERMISSION =
            net.minecraft.server.permissions.Permissions.COMMANDS_MODERATOR;

    private record PendingRelease(ServerLevel level, ChunkPos pos, long deadlineGameTime) {
    }

    private static final class PregenTask {
        final int id;
        final UUID owner;
        final String ownerName;
        final ServerLevel level;
        final ChunkPos center;
        final int radius;
        final List<ChunkPos> queue = new ArrayList<>();
        int cursor;
        int completed;
        int failed;
        final List<PendingRelease> pendingReleases = new ArrayList<>();

        PregenTask(int id, UUID owner, String ownerName, ServerLevel level, ChunkPos center, int radius) {
            this.id = id;
            this.owner = owner;
            this.ownerName = ownerName;
            this.level = level;
            this.center = center;
            this.radius = radius;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    queue.add(new ChunkPos(center.x() + dx, center.z() + dz));
                }
            }
            queue.sort(Comparator.comparingInt(c -> {
                int ddx = c.x() - center.x();
                int ddz = c.z() - center.z();
                return ddx * ddx + ddz * ddz;
            }));
        }

        boolean isOwnedBy(UUID callerId) {
            // A null owner means the task was started by a non-player source
            // (console/command block); only another non-player source owns it.
            return owner == null ? callerId == null : owner.equals(callerId);
        }
    }

    private static final List<PregenTask> TASKS = new ArrayList<>();
    private static int nextTaskId = 1;

    private PregenManager() {
    }

    public static void init() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("performancelab")
                        .then(Commands.literal("pregen")
                                .then(Commands.literal("list")
                                        .executes(ctx -> listTasks(ctx.getSource())))
                                .then(Commands.literal("clear")
                                        .executes(ctx -> clearOwnTasks(ctx.getSource())))
                                .then(Commands.literal("cancel")
                                        .then(Commands.argument("id", IntegerArgument.integer(1, Integer.MAX_VALUE))
                                                .executes(ctx -> cancelTask(ctx.getSource(),
                                                        IntegerArgument.getInteger(ctx, "id")))))
                                .then(Commands.argument("radius", IntegerArgument.integer(1, MAX_RADIUS))
                                        .executes(ctx -> startPregen(ctx.getSource(),
                                                IntegerArgument.getInteger(ctx, "radius"), null))
                                        .then(Commands.argument("center", BlockPosArgument.blockPos())
                                                .executes(ctx -> startPregen(ctx.getSource(),
                                                        IntegerArgument.getInteger(ctx, "radius"),
                                                        BlockPosArgument.getBlockPos(ctx, "center"))))))
                        .then(Commands.literal("ticks")
                                .executes(ctx -> {
                                    StringBuilder sb = new StringBuilder("PerformanceLab tick profiler (last 128 ticks/level):");
                                    ctx.getSource().getServer().getAllLevels().forEach(level ->
                                            com.performancelab.TickProfiler.report(level, sb));
                                    ctx.getSource().sendSystemMessage(Component.literal(sb.toString()));
                                    return 1;
                                }))));

        ServerTickEvents.END_SERVER_TICK.register(PregenManager::onServerTick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> cancelAllTasks("server stopping"));
    }

    private static int startPregen(CommandSourceStack source, int radius, BlockPos center) {
        if (!source.permissions().hasPermission(REQUIRED_PERMISSION)) {
            source.sendFailure(Component.literal("PerformanceLab: pregen requires moderator permissions or higher"));
            return 0;
        }
        ServerLevel level = source.getLevel();
        Vec3 at = center == null ? source.getPosition() : Vec3.atCenterOf(center);
        ChunkPos chunkPos = ChunkPos.containing(BlockPos.containing(at));

        for (PregenTask task : TASKS) {
            if (task.level == level && task.center.equals(chunkPos) && task.radius == radius) {
                source.sendFailure(Component.literal("PerformanceLab: identical pregen task already running (id " + task.id + ")"));
                return 0;
            }
        }
        if (TASKS.size() >= MAX_ACTIVE_TASKS) {
            source.sendFailure(Component.literal("PerformanceLab: too many active pregen tasks (max " + MAX_ACTIVE_TASKS + ")"));
            return 0;
        }

        var player = source.getEntity() instanceof net.minecraft.server.level.ServerPlayer p ? p : null;
        PregenTask task = new PregenTask(nextTaskId++,
                player == null ? null : player.getUUID(),
                player == null ? "<console>" : player.getName().getString(),
                level, chunkPos, radius);
        TASKS.add(task);
        source.sendSuccess(() -> Component.literal(
                "PerformanceLab: pregen task #" + task.id + " started — " + task.queue.size()
                        + " chunks around " + chunkPos + " (radius " + radius + ", owner " + task.ownerName + ")"), false);
        return 1;
    }

    private static int listTasks(CommandSourceStack source) {
        if (TASKS.isEmpty()) {
            source.sendSuccess(() -> Component.literal("PerformanceLab: no active pregen tasks"), false);
            return 1;
        }
        for (PregenTask task : TASKS) {
            int total = task.queue.size();
            source.sendSystemMessage(Component.literal(
                    "#" + task.id + " " + task.ownerName + " " + task.level.dimension().identifier()
                            + " center=" + task.center + " r=" + task.radius
                            + " done=" + task.completed + "/" + total
                            + " inflight=" + task.pendingReleases.size()
                            + (task.failed > 0 ? " failed=" + task.failed : "")));
        }
        return TASKS.size();
    }

    private static int cancelTask(CommandSourceStack source, int id) {
        PregenTask task = findTask(id);
        if (task == null) {
            source.sendFailure(Component.literal("PerformanceLab: no pregen task with id " + id));
            return 0;
        }
        UUID caller = source.getEntity() instanceof net.minecraft.server.level.ServerPlayer p ? p.getUUID() : null;
        boolean owner = task.isOwnedBy(caller);
        if (!owner && !source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_ADMIN)) {
            source.sendFailure(Component.literal("PerformanceLab: you can only cancel your own pregen tasks"));
            return 0;
        }
        removeTask(task);
        source.sendSuccess(() -> Component.literal("PerformanceLab: pregen task #" + id + " cancelled"), false);
        return 1;
    }

    private static int clearOwnTasks(CommandSourceStack source) {
        UUID caller = source.getEntity() instanceof net.minecraft.server.level.ServerPlayer p ? p.getUUID() : null;
        ServerLevel level = source.getLevel();
        int removed = 0;
        Iterator<PregenTask> it = TASKS.iterator();
        while (it.hasNext()) {
            PregenTask task = it.next();
            if (task.level == level && task.isOwnedBy(caller)) {
                releaseTask(task);
                it.remove();
                removed++;
            }
        }
        int count = removed;
        source.sendSuccess(() -> Component.literal(
                "PerformanceLab: cancelled " + count + " of your pregen task(s) in " + level.dimension().identifier()), false);
        return removed;
    }

    private static PregenTask findTask(int id) {
        for (PregenTask task : TASKS) {
            if (task.id == id) {
                return task;
            }
        }
        return null;
    }

    private static void removeTask(PregenTask task) {
        releaseTask(task);
        TASKS.remove(task);
    }

    private static void releaseTask(PregenTask task) {
        for (PendingRelease pending : task.pendingReleases) {
            pending.level().getChunkSource().removeTicketWithRadius(PREGEN_TICKET, pending.pos(), 0);
        }
        task.pendingReleases.clear();
    }

    private static void cancelAllTasks(String reason) {
        for (PregenTask task : new ArrayList<>(TASKS)) {
            releaseTask(task);
            notifyOwner(task, "PerformanceLab: pregen task #" + task.id + " stopped (" + reason + ")");
        }
        TASKS.clear();
    }

    private static void notifyOwner(PregenTask task, String message) {
        MinecraftServer server = task.level.getServer();
        if (task.owner != null) {
            var player = server.getPlayerList().getPlayer(task.owner);
            if (player != null) {
                player.sendSystemMessage(Component.literal(message));
            }
        }
    }

    private static int outstandingTickets() {
        int total = 0;
        for (PregenTask task : TASKS) {
            total += task.pendingReleases.size();
        }
        return total;
    }

    private static void onServerTick(MinecraftServer server) {
        if (TASKS.isEmpty()) {
            return;
        }
        long now = server.overworld().getGameTime();
        // Round-robin: rotate the task list each tick so a long-running task
        // cannot starve newer tasks when the global ticket budget is tight.
        java.util.Collections.rotate(TASKS, 1);
        Iterator<PregenTask> it = TASKS.iterator();
        while (it.hasNext()) {
            PregenTask task = it.next();

            // Release tickets once the chunk reports fully loaded (hasChunk
            // requires ChunkStatus.FULL), or count a failure when the fallback
            // deadline hits without the chunk ever completing generation.
            Iterator<PendingRelease> rel = task.pendingReleases.iterator();
            while (rel.hasNext()) {
                PendingRelease pending = rel.next();
                if (pending.level().hasChunk(pending.pos().x(), pending.pos().z())) {
                    pending.level().getChunkSource().removeTicketWithRadius(PREGEN_TICKET, pending.pos(), 0);
                    task.completed++;
                    rel.remove();
                } else if (pending.deadlineGameTime() <= now) {
                    pending.level().getChunkSource().removeTicketWithRadius(PREGEN_TICKET, pending.pos(), 0);
                    task.failed++;
                    rel.remove();
                }
            }

            // Force the next batch of chunks, bounded by a global outstanding
            // ticket budget shared across all tasks.
            int budget = Math.min(CHUNKS_PER_TICK, Math.max(0, MAX_OUTSTANDING_TICKETS - outstandingTickets()));
            while (budget > 0 && task.cursor < task.queue.size()) {
                ChunkPos pos = task.queue.get(task.cursor++);
                task.level.getChunkSource().addTicketWithRadius(PREGEN_TICKET, pos, 0);
                task.pendingReleases.add(new PendingRelease(task.level, pos, now + MAX_TICKET_HOLD_TICKS));
                budget--;
            }

            if (task.cursor >= task.queue.size() && task.pendingReleases.isEmpty()) {
                notifyOwner(task, "PerformanceLab: pregen task #" + task.id + " finished — "
                        + task.completed + "/" + task.queue.size() + " chunks generated"
                        + (task.failed > 0 ? " (" + task.failed + " failed)" : "")
                        + " around " + task.center);
                it.remove();
            }
        }
    }
}
