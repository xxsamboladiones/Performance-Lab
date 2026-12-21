package com.performancelab.mixin;

import com.performancelab.config.PerformanceLabConfig;
import com.performancelab.module.ModuleRegistry;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sodium Extra-style "animations" control: cycleAnimationFrames ticks every
 * animated sprite and re-uploads animation frames to the GPU each call.
 * Throttling it trades a subtle animation slowdown for less upload work.
 */
@Mixin(TextureAtlas.class)
public abstract class AnimatedTextureThrottleMixin {
    @Unique
    private int performancelab$frameCounter;

    @Inject(method = "cycleAnimationFrames", at = @At("HEAD"), cancellable = true)
    private void performancelab$throttleAnimatedTextures(CallbackInfo ci) {
        int interval = ModuleRegistry.isActive("rendering.animated-textures")
                ? PerformanceLabConfig.animatedTextureTickInterval : 1;
        if (interval <= 1) {
            return;
        }
        performancelab$frameCounter++;
        if (performancelab$frameCounter % interval != 0) {
            ci.cancel();
        }
    }
}
