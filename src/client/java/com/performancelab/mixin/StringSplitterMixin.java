package com.performancelab.mixin;

import it.unimi.dsi.fastutil.objects.Object2FloatMap;
import it.unimi.dsi.fastutil.objects.Object2FloatOpenHashMap;
import net.minecraft.client.StringSplitter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/** Caches measured widths per splitter because different fonts have different metrics. */
@Mixin(StringSplitter.class)
public abstract class StringSplitterMixin {
    @Unique
    private static final int PERFORMANCELAB_MAX_CACHED_WIDTHS = 8192;

    @Unique
    private static final Map<StringSplitter, Object2FloatMap<String>> PERFORMANCELAB_WIDTH_CACHES =
            Collections.synchronizedMap(new WeakHashMap<>());

    @Unique
    private Object2FloatMap<String> performancelab$cache() {
        StringSplitter self = (StringSplitter) (Object) this;
        synchronized (PERFORMANCELAB_WIDTH_CACHES) {
            return PERFORMANCELAB_WIDTH_CACHES.computeIfAbsent(self, ignored -> {
                Object2FloatMap<String> cache = new Object2FloatOpenHashMap<>();
                cache.defaultReturnValue(Float.NaN);
                return cache;
            });
        }
    }

    @Inject(method = "stringWidth(Ljava/lang/String;)F", at = @At("HEAD"), cancellable = true)
    private void performancelab$cachedStringWidthHead(String text, CallbackInfoReturnable<Float> cir) {
        Object2FloatMap<String> cache = performancelab$cache();
        synchronized (cache) {
            float cached = cache.getFloat(text);
            if (!Float.isNaN(cached)) {
                cir.setReturnValue(cached);
            }
        }
    }

    @Inject(method = "stringWidth(Ljava/lang/String;)F", at = @At("RETURN"))
    private void performancelab$cachedStringWidthReturn(String text, CallbackInfoReturnable<Float> cir) {
        Object2FloatMap<String> cache = performancelab$cache();
        synchronized (cache) {
            if (cache.size() >= PERFORMANCELAB_MAX_CACHED_WIDTHS) {
                cache.clear();
            }
            cache.put(text, cir.getReturnValue());
        }
    }
}
