package com.performancelab;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Chunky-style chunk pre-generation: force-loads (and therefore generates)
 * all chunks within a radius using the vanilla FORCED ticket mechanism.
 * Tickets are tracked so they can be released with /performancelab pregen clear.
 */
public final class PregenManager {
    private record PregenTicket(ServerLevel level, ChunkPos center, int radius) {
    }

    private static final List<PregenTicket> TICKETS = new ArrayList<>();

    private PregenManager() {
    }

    public static void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("performancelab")
                        .then(Commands.literal("pregen")
                                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 10000))
                                        .executes(ctx -> startPregen(ctx.getSource().getPlayerOrException(),
                                                IntegerArgumentType.getInteger(ctx, "radius"), null))
                                        .then(Commands.argument("center", BlockPosArgument.blockPos())
                                                .executes(ctx -> {
                                                    BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "center");
                                                    return startPregen(ctx.getSource().getPlayerOrException(),
                                                            IntegerArgumentType.getInteger(ctx, "radius"), pos);
                                                }))))
                        .then(Commands.literal("pregen")
                                .then(Commands.literal("clear")
                                        .executes(ctx -> clearPregen(ctx.getSource().getPlayerOrException()))))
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

    private static int startPregen(ServerPlayer player, int radius, BlockPos center) {
        ServerLevel level = (ServerLevel) player.level();
        Vec3 at = center == null ? player.position() : Vec3.atCenterOf(center);
        ChunkPos chunkPos = ChunkPos.containing(BlockPos.containing(at));
        level.getChunkSource().addTicketWithRadius(TicketType.FORCED, chunkPos, radius);
        TICKETS.add(new PregenTicket(level, chunkPos, radius));
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "PerformanceLab: force-loading " + (2 * radius + 1) + "x" + (2 * radius + 1)
                        + " chunks around " + chunkPos + " (radius " + radius + ")"));
        return 1;
    }

    private static int clearPregen(ServerPlayer player) {
        int removed = 0;
        for (PregenTicket ticket : TICKETS) {
            ticket.level().getChunkSource().removeTicketWithRadius(TicketType.FORCED, ticket.center(), ticket.radius());
            removed++;
        }
        TICKETS.clear();
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "PerformanceLab: removed " + removed + " pregen ticket(s)"));
        return removed;
    }
}
