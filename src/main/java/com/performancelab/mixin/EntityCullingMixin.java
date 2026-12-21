package com.performancelab.mixin;

import com.performancelab.config.PerformanceLabConfig;
import com.performancelab.module.ModuleRegistry;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Entity Culling-style optimization: vanilla culls entities beyond
 * boundingBoxSize * 64 * viewScale blocks. Making the base distance
 * configurable lets users trade visibility for frustum/extract savings.
 */
@Mixin(Entity.class)
public abstract class EntityCullingMixin {
    @Inject(method = "shouldRenderAtSqrDistance", at = @At("HEAD"), cancellable = true)
    private void performancelab$configurableCullDistance(double distanceSqr, CallbackInfoReturnable<Boolean> cir) {
        if (!ModuleRegistry.isActive("entities.cull-distance")) {
            return;
        }
        double cullDistance = PerformanceLabConfig.entityCullDistance;
        if (cullDistance <= 0.0) {
            return;
        }
        Entity self = (Entity) (Object) this;
        double size = self.getBoundingBox().getSize();
        if (Double.isNaN(size)) {
            size = 1.0;
        }
        double maxDistance = size * cullDistance * Entity.getViewScale();
        cir.setReturnValue(distanceSqr < maxDistance * maxDistance);
    }
}
