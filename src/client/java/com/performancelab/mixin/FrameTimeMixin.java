package com.performancelab.mixin;

import com.performancelab.client.FrameTimeProfiler;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Measures wall time of Minecraft.runTick — one invocation per rendered
 * frame, covering game logic plus the render pipeline on the CPU side.
 * Feeds FrameTimeProfiler, which only accumulates while a benchmark
 * measure phase is active.
 */
@Mixin(Minecraft.class)
public abstract class FrameTimeMixin {
    @Unique
    private long performancelab$frameStartNanos;

    @Inject(method = "runTick(Z)V", at = @At("HEAD"))
    private void performancelab$frameStart(CallbackInfo ci) {
        performancelab$frameStartNanos = System.nanoTime();
    }

    @Inject(method = "runTick(Z)V", at = @At("RETURN"))
    private void performancelab$frameEnd(CallbackInfo ci) {
        FrameTimeProfiler.record(System.nanoTime() - performancelab$frameStartNanos);
    }
}
