package com.performancelab.mixin;

import com.performancelab.client.FrameTimeProfiler;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Measures wall time of Minecraft.runTick — one invocation per client loop
 * iteration, covering game logic plus the CPU side of rendering. This is
 * "client loop time", NOT GPU frame time. The HEAD injection short-circuits
 * on a volatile flag so the steady-state cost is a single boolean read per
 * frame; full instrumentation only runs while a benchmark collects.
 */
@Mixin(Minecraft.class)
public abstract class FrameTimeMixin {
    @Unique
    private long performancelab$frameStartNanos;

    @Unique
    private boolean performancelab$frameCollecting;

    @Inject(method = "runTick(Z)V", at = @At("HEAD"))
    private void performancelab$frameStart(CallbackInfo ci) {
        performancelab$frameCollecting = FrameTimeProfiler.isCollecting();
        if (performancelab$frameCollecting) {
            performancelab$frameStartNanos = System.nanoTime();
        }
    }

    @Inject(method = "runTick(Z)V", at = @At("RETURN"))
    private void performancelab$frameEnd(CallbackInfo ci) {
        if (performancelab$frameCollecting) {
            FrameTimeProfiler.record(System.nanoTime() - performancelab$frameStartNanos);
        }
    }
}
