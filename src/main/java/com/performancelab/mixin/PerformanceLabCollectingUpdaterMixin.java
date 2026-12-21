package com.performancelab.mixin;

import com.performancelab.config.PerformanceLabConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.ArrayDeque;
import java.util.List;

/**
 * Alternate Current-style optimization: vanilla queues every neighbor update
 * even when an identical update is already pending in the same batch.
 * Redirecting the queue inserts drops exact duplicates, saving redundant
 * neighborChanged calls during large redstone cascades. Updates are records
 * with value equality, so duplicates compare equal; non-record updates fall
 * back to identity and are never falsely dropped.
 */
@Mixin(targets = "net.minecraft.world.level.redstone.CollectingNeighborUpdater")
public abstract class PerformanceLabCollectingUpdaterMixin {
    private static final int MAX_DEDUP_SCAN = 512;

    @Shadow
    private ArrayDeque stack;

    @Shadow
    private List addedThisLayer;

    private boolean performancelab$isDuplicatePending(Object update) {
        if (!PerformanceLabConfig.enabled || !PerformanceLabConfig.redstoneUpdateDedup) {
            return false;
        }
        int pending = stack.size() + addedThisLayer.size();
        if (pending == 0 || pending > MAX_DEDUP_SCAN) {
            return false;
        }
        return stack.contains(update) || addedThisLayer.contains(update);
    }

    @Redirect(
            method = "addAndRun",
            at = @At(value = "INVOKE", target = "Ljava/util/ArrayDeque;push(Ljava/lang/Object;)V")
    )
    private void performancelab$dedupStackPush(ArrayDeque deque, Object update) {
        if (!performancelab$isDuplicatePending(update)) {
            deque.push(update);
        }
    }

    @Redirect(
            method = "addAndRun",
            at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z")
    )
    private boolean performancelab$dedupLayerAdd(List list, Object update) {
        if (performancelab$isDuplicatePending(update)) {
            return true;
        }
        return list.add(update);
    }
}
