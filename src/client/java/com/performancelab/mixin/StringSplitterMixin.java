package com.performancelab.mixin;

import it.unimi.dsi.fastutil.objects.Object2FloatMap;
import it.unimi.dsi.fastutil.objects.Object2FloatOpenHashMap;
import net.minecraft.client.StringSplitter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * ImmediatelyFast-style optimization: Font.width() / text centering runs
 * StringSplitter.stringWidth() every frame for the same strings (button labels,
 * HUD text, item names). Glyph widths are deterministic per font, so results
 * can be cached. The cache is bounded and cleared when full.
 */
@Mixin(StringSplitter.class)
public abstract class StringSplitterMixin {
    @Unique
    private static final int TURBOTUNE_MAX_CACHED_WIDTHS = 8192;

    @Unique
    private static final Object2FloatMap<String> TURBOTUNE_WIDTH_CACHE = new Object2FloatOpenHashMap<>();

    @Inject(method = "stringWidth(Ljava/lang/String;)F", at = @At("HEAD"), cancellable = true)
    private void performancelab$cachedStringWidthHead(String text, CallbackInfoReturnable<Float> cir) {
        float cached = TURBOTUNE_WIDTH_CACHE.getFloat(text);
        if (!Float.isNaN(cached)) {
            cir.setReturnValue(cached);
        }
    }

    @Inject(method = "stringWidth(Ljava/lang/String;)F", at = @At("RETURN"))
    private void performancelab$cachedStringWidthReturn(String text, CallbackInfoReturnable<Float> cir) {
        if (TURBOTUNE_WIDTH_CACHE.size() >= TURBOTUNE_MAX_CACHED_WIDTHS) {
            TURBOTUNE_WIDTH_CACHE.clear();
        }
        TURBOTUNE_WIDTH_CACHE.put(text, cir.getReturnValue());
    }
}
