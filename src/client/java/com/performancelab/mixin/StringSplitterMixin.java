package com.performancelab.mixin;

import com.performancelab.module.ModuleRegistry;
import com.performancelab.util.BoundedCache;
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
    private static final Map<StringSplitter, BoundedCache<String, Float>> PERFORMANCELAB_WIDTH_CACHES =
            Collections.synchronizedMap(new WeakHashMap<>());

    @Unique
    private BoundedCache<String, Float> performancelab$cache() {
        StringSplitter self = (StringSplitter) (Object) this;
        synchronized (PERFORMANCELAB_WIDTH_CACHES) {
            return PERFORMANCELAB_WIDTH_CACHES.computeIfAbsent(self,
                    ignored -> new BoundedCache<>(PERFORMANCELAB_MAX_CACHED_WIDTHS));
        }
    }

    @Inject(method = "stringWidth(Ljava/lang/String;)F", at = @At("HEAD"), cancellable = true)
    private void performancelab$cachedStringWidthHead(String text, CallbackInfoReturnable<Float> cir) {
        if (!ModuleRegistry.isActive("rendering.string-width-cache")) {
            return;
        }
        Float cached = performancelab$cache().get(text);
        if (cached != null) {
            cir.setReturnValue(cached);
        }
    }

    @Inject(method = "stringWidth(Ljava/lang/String;)F", at = @At("RETURN"))
    private void performancelab$cachedStringWidthReturn(String text, CallbackInfoReturnable<Float> cir) {
        if (!ModuleRegistry.isActive("rendering.string-width-cache")) {
            return;
        }
        performancelab$cache().put(text, cir.getReturnValue());
    }
}
