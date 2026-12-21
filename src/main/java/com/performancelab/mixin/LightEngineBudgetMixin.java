package com.performancelab.mixin;

import com.performancelab.config.PerformanceLabConfig;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Overwrite;

/**
 * ScalableLux-style optimization: vanilla drains the entire light propagation
 * queue in a single tick, so large light changes (explosions, world edits,
 * mass torch placement) cause lag spikes. These overwrites cap the number of
 * queue entries processed per call; leftovers continue next tick.
 */
@Mixin(LightEngine.class)
public abstract class LightEngineBudgetMixin {
    @Shadow
    protected LayerLightSectionStorage storage;

    @Shadow
    private LongArrayFIFOQueue decreaseQueue;

    @Shadow
    private LongArrayFIFOQueue increaseQueue;

    /**
     * @author PerformanceLab
     * @reason Bound per-call light propagation work to avoid tick spikes.
     */
    @Overwrite
    private int propagateIncreases() {
        int count = 0;
        int budget = PerformanceLabConfig.lightPropagationBudget;
        while (!increaseQueue.isEmpty() && (budget <= 0 || count < budget)) {
            long pos = increaseQueue.dequeueLong();
            long entry = increaseQueue.dequeueLong();
            int level = ((LayerLightSectionStorageAccessor) storage).performancelab$getStoredLevel(pos);
            int entryLevel = LightEngine.QueueEntry.getFromLevel(entry);
            if (LightEngine.QueueEntry.isIncreaseFromEmission(entry) && level < entryLevel) {
                ((LayerLightSectionStorageAccessor) storage).performancelab$setStoredLevel(pos, entryLevel);
                level = entryLevel;
            }
            if (level == entryLevel) {
                propagateIncrease(pos, entry, level);
            }
            count++;
        }
        return count;
    }

    /**
     * @author PerformanceLab
     * @reason Bound per-call light propagation work to avoid tick spikes.
     */
    @Overwrite
    private int propagateDecreases() {
        int count = 0;
        int budget = PerformanceLabConfig.lightPropagationBudget;
        while (!decreaseQueue.isEmpty() && (budget <= 0 || count < budget)) {
            long pos = decreaseQueue.dequeueLong();
            long entry = decreaseQueue.dequeueLong();
            propagateDecrease(pos, entry);
            count++;
        }
        return count;
    }

    @Shadow
    protected abstract void propagateIncrease(long pos, long entry, int level);

    @Shadow
    protected abstract void propagateDecrease(long pos, long entry);
}
