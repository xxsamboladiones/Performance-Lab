package com.performancelab.mixin;

import com.performancelab.module.ModuleRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debug.DebugScreenEntryList;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.DebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Debugify-style fix: emitGizmos builds a DebugValueAccess every frame even
 * when no debug renderers are enabled. When the renderer list is empty and
 * the debug-entry version is unchanged, the whole call is a no-op.
 */
@Mixin(DebugRenderer.class)
public abstract class DebugRendererEarlyOutMixin {
    @Shadow
    private List<DebugRenderer.SimpleDebugRenderer> renderers;

    @Shadow
    private long lastDebugEntriesVersion;

    @Inject(
            method = "emitGizmos(Lnet/minecraft/client/renderer/culling/Frustum;DDDF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void performancelab$skipEmptyGizmos(Frustum frustum, double x, double y, double z, float partialTick, CallbackInfo ci) {
        if (!ModuleRegistry.isActive("rendering.debug-gizmos") || !renderers.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        DebugScreenEntryList entries = mc.debugEntries;
        if (entries != null && entries.getCurrentlyEnabledVersion() == lastDebugEntriesVersion) {
            ci.cancel();
        }
    }
}
