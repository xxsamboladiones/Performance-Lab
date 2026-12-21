package com.performancelab.mixin;

import com.performancelab.TickProfiler;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ServerLevelTickProfilerMixin {
    @Unique
    private long performancelab$tickStartNanos;

    @Inject(method = "tick", at = @At("HEAD"))
    private void performancelab$tickStart(CallbackInfo ci) {
        performancelab$tickStartNanos = System.nanoTime();
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void performancelab$tickEnd(CallbackInfo ci) {
        TickProfiler.record((ServerLevel) (Object) this, System.nanoTime() - performancelab$tickStartNanos);
    }
}
