package com.performancelab.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import com.performancelab.config.PerformanceLabConfig;
import com.performancelab.module.ModuleRegistry;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Dynamic FPS-style optimization: vanilla only throttles when the window is
 * minimized or the player is AFK. This additionally caps the frame rate while
 * the window merely lacks focus, cutting GPU/CPU use when alt-tabbed.
 */
@Mixin(FramerateLimitTracker.class)
public abstract class DynamicFpsMixin {
    @Shadow
    private Minecraft minecraft;

    @Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
    private void performancelab$dynamicFpsLimit(CallbackInfoReturnable<Integer> cir) {
        int limit = ModuleRegistry.isActive("rendering.dynamic-fps") ? PerformanceLabConfig.dynamicFpsLimit : 0;
        if (limit <= 0 || minecraft == null || minecraft.isWindowActive()) {
            return;
        }
        cir.setReturnValue(Math.min(cir.getReturnValue(), limit));
    }
}
