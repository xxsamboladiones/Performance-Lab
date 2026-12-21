package com.performancelab.mixin;

import com.performancelab.module.ModuleRegistry;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import net.minecraft.world.ticks.LevelTicks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C2ME-adjacent optimization: sortContainersToTick iterates every scheduled
 * tick container each tick even when nothing is pending. Skipping the scan
 * when the schedule map is empty avoids the iterator allocation and walk.
 */
@Mixin(LevelTicks.class)
public abstract class LevelTicksMixin {
    @Shadow
    private Long2LongMap nextTickForContainer;

    @Inject(method = "sortContainersToTick", at = @At("HEAD"), cancellable = true)
    private void performancelab$skipEmptyContainerSort(long gameTime, CallbackInfo ci) {
        if (ModuleRegistry.isActive("world.tick-empty-skip") && nextTickForContainer.isEmpty()) {
            ci.cancel();
        }
    }
}
