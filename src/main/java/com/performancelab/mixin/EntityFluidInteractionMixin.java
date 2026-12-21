package com.performancelab.mixin;

import com.performancelab.config.PerformanceLabConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lithium-style optimization: the per-tick fluid scan walks every block position in
 * the entity's interaction box. When an entity has not changed block and was not in
 * a fluid recently, the scan can safely run every N ticks instead of every tick.
 */
@Mixin(EntityFluidInteraction.class)
public abstract class EntityFluidInteractionMixin {
    @Unique
    private long performancelab$lastScanGameTime = Long.MIN_VALUE;

    @Unique
    private BlockPos performancelab$lastScanBlockPos;

    @Unique
    private boolean performancelab$lastScanHadFluid;

    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void performancelab$throttleFluidScan(Entity entity, boolean flag,
                                             CallbackInfoReturnable<Boolean> cir) {
        int interval = PerformanceLabConfig.fluidScanInterval;
        if (interval <= 1) {
            return;
        }
        if (performancelab$lastScanGameTime == Long.MIN_VALUE || performancelab$lastScanHadFluid) {
            return;
        }
        long now = entity.level().getGameTime();
        BlockPos pos = entity.blockPosition();
        boolean moved = !pos.equals(performancelab$lastScanBlockPos);
        boolean due = now - performancelab$lastScanGameTime >= interval;
        if (!moved && !due) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "update", at = @At("RETURN"))
    private void performancelab$captureScan(Entity entity, boolean flag, CallbackInfoReturnable<Boolean> cir) {
        EntityFluidInteraction self = (EntityFluidInteraction) (Object) this;
        performancelab$lastScanGameTime = entity.level().getGameTime();
        performancelab$lastScanBlockPos = entity.blockPosition();
        performancelab$lastScanHadFluid = self.isInFluid();
    }
}
