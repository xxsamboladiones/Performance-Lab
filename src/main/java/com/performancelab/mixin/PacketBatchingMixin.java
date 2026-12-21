package com.performancelab.mixin;

import com.performancelab.config.PerformanceLabConfig;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Krypton-style optimization: vanilla flushes the Netty channel on every
 * single packet send. Connection.tick() already flushes once per tick on
 * both client and server, so deferring per-packet flushes batches writes
 * into one socket flush per tick, cutting syscall/encoder overhead.
 */
@Mixin(Connection.class)
public abstract class PacketBatchingMixin {
    @Inject(
            method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void performancelab$batchPacketFlush(Packet<?> packet, ChannelFutureListener listener, boolean flush, CallbackInfo ci) {
        if (flush && PerformanceLabConfig.enabled && PerformanceLabConfig.packetBatching) {
            Connection self = (Connection) (Object) this;
            self.send(packet, listener, false);
            ci.cancel();
        }
    }
}
