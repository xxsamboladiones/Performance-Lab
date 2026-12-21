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

import com.performancelab.module.ModuleRegistry;
import java.util.Objects;
import java.util.Optional;

/** Caches the formatted team name without sharing a caller-mutable component. */
@Mixin(PlayerTeam.class)
public abstract class PlayerTeamMixin {
    @Shadow private Component displayName;
    @Shadow private Style displayNameStyle;
    @Shadow private Optional<TeamColor> color;

    @Unique private Component performancelab$lastDisplayName;
    @Unique private Style performancelab$lastDisplayNameStyle;
    @Unique private Optional<TeamColor> performancelab$lastColor;
    @Unique private MutableComponent performancelab$cachedFormattedName;

    @Inject(method = "getFormattedDisplayName", at = @At("HEAD"), cancellable = true)
    private void performancelab$cachedFormattedDisplayName(CallbackInfoReturnable<MutableComponent> cir) {
        if (!ModuleRegistry.isActive("memory.player-team-cache")) {
            return;
        }
        if (performancelab$cachedFormattedName != null
                && displayName == performancelab$lastDisplayName
                && Objects.equals(displayNameStyle, performancelab$lastDisplayNameStyle)
                && Objects.equals(color, performancelab$lastColor)) {
            cir.setReturnValue(performancelab$cachedFormattedName.copy());
        }
    }

    @Inject(method = "getFormattedDisplayName", at = @At("RETURN"))
    private void performancelab$storeFormattedDisplayName(CallbackInfoReturnable<MutableComponent> cir) {
        if (!ModuleRegistry.isActive("memory.player-team-cache")) {
            return;
        }
        performancelab$lastDisplayName = displayName;
        performancelab$lastDisplayNameStyle = displayNameStyle;
        performancelab$lastColor = color;
        performancelab$cachedFormattedName = cir.getReturnValue().copy();
    }
}
