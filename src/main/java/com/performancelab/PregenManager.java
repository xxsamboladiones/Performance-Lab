package com.performancelab;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Chunky-style chunk pre-generation: force-loads (and therefore generates)
 * all chunks within a radius using the vanilla FORCED ticket mechanism.
 * Tickets are tracked per level so they can be released with
 * /performancelab pregen clear.
 */
public final class PregenManager {
    /** Hard cap: a FORCED ticket of radius R generates (2R+1)^2 chunks. */
    private static final int MAX_RADIUS = 256;

    private record PregenTicket(ServerLevel level, ChunkPos center, int radius) {
    }

    private static final List<PregenTicket> TICKETS = new ArrayList<>();

    private PregenManager() {
    }

    public static void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("performancelab")
                        .then(Commands.literal("pregen")
                                .then(Commands.literal("clear")
                                        .executes(ctx -> clearPregen(ctx.getSource())))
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
                                    ctx.getSource().sendSystemMessage(
                                            net.minecraft.network.chat.Component.literal(sb.toString()));
                                    return 1;
                                }))));
    }

    private static int startPregen(CommandSourceStack source, int radius, BlockPos center) {
        ServerLevel level = source.getLevel();
        Vec3 at = center == null ? source.getPosition() : Vec3.atCenterOf(center);
        ChunkPos chunkPos = ChunkPos.containing(BlockPos.containing(at));

        for (PregenTicket ticket : TICKETS) {
            if (ticket.level() == level && ticket.center().equals(chunkPos) && ticket.radius() == radius) {
                source.sendFailure(Component.literal("PerformanceLab: identical pregen ticket already active"));
                return 0;
            }
        }

        level.getChunkSource().addTicketWithRadius(TicketType.FORCED, chunkPos, radius);
        TICKETS.add(new PregenTicket(level, chunkPos, radius));
        source.sendSuccess(() -> Component.literal(
                "PerformanceLab: force-loading " + (2 * radius + 1) + "x" + (2 * radius + 1)
                        + " chunks around " + chunkPos + " (radius " + radius + ")"), false);
        return 1;
    }

    private static int clearPregen(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        int removed = 0;
        Iterator<PregenTicket> it = TICKETS.iterator();
        while (it.hasNext()) {
            PregenTicket ticket = it.next();
            if (ticket.level() == level) {
                ticket.level().getChunkSource().removeTicketWithRadius(TicketType.FORCED, ticket.center(), ticket.radius());
                it.remove();
                removed++;
            }
        }
        int count = removed;
        source.sendSuccess(() -> Component.literal(
                "PerformanceLab: removed " + count + " pregen ticket(s) in " + level.dimension().identifier()), false);
        return removed;
    }
}
