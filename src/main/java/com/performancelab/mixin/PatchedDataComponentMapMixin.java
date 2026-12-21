package com.performancelab.mixin;

import com.performancelab.module.ModuleRegistry;
import net.minecraft.core.component.PatchedDataComponentMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * FerriteCore-style optimization: ItemStack component comparisons run constantly
 * (inventory ops, item merging, container checks). When two patched maps share the
 * same prototype instance — the common case for stacks of the same item — equality
 * only needs to compare the (usually empty) patch maps instead of iterating the
 * whole prototype key set.
 */
@Mixin(PatchedDataComponentMap.class)
public abstract class PatchedDataComponentMapMixin {
    @Inject(method = "equals", at = @At("HEAD"), cancellable = true)
    private void performancelab$fastComponentEquals(Object obj, CallbackInfoReturnable<Boolean> cir) {
        if (!ModuleRegistry.isActive("memory.component-map-equals")) {
            return;
        }
        if (obj == this) {
            cir.setReturnValue(true);
            return;
        }
        if (!(obj instanceof PatchedDataComponentMapAccessor other)) {
            return;
        }
        PatchedDataComponentMapAccessor self = (PatchedDataComponentMapAccessor) this;
        if (self.performancelab$getPrototype() != other.performancelab$getPrototype()) {
            return;
        }
        cir.setReturnValue(self.performancelab$getPatch().equals(other.performancelab$getPatch()));
    }
}
