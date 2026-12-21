package com.performancelab.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.TeamColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * BadOptimizations-style fix: getFormattedDisplayName() allocates several
 * components per call and runs for every visible player's nametag and the tab
 * list every frame. The result only depends on displayName, displayNameStyle
 * and color, which change rarely, so it can be cached by reference.
 */
@Mixin(PlayerTeam.class)
public abstract class PlayerTeamMixin {
    @Shadow
    private Component displayName;

    @Shadow
    private Style displayNameStyle;

    @Shadow
    private Optional<TeamColor> color;

    @Unique
    private Component performancelab$lastDisplayName;

    @Unique
    private Optional<TeamColor> performancelab$lastColor;

    @Unique
    private MutableComponent performancelab$cachedFormattedName;

    @Inject(method = "getFormattedDisplayName", at = @At("HEAD"), cancellable = true)
    private void performancelab$cachedFormattedDisplayName(CallbackInfoReturnable<MutableComponent> cir) {
        if (performancelab$cachedFormattedName != null
                && this.displayName == performancelab$lastDisplayName
                && this.color == performancelab$lastColor) {
            cir.setReturnValue(performancelab$cachedFormattedName);
        }
    }

    @Inject(method = "getFormattedDisplayName", at = @At("RETURN"))
    private void performancelab$storeFormattedDisplayName(CallbackInfoReturnable<MutableComponent> cir) {
        performancelab$lastDisplayName = this.displayName;
        performancelab$lastColor = this.color;
        performancelab$cachedFormattedName = cir.getReturnValue();
    }
}
