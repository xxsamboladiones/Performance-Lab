package com.performancelab.mixin;

import com.performancelab.WorldVersion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
public abstract class LevelMixin {
    @Inject(method = "setBlock", at = @At("HEAD"))
    private void performancelab$onSetBlock(BlockPos pos, BlockState state, int flags, int recursion,
                                      CallbackInfoReturnable<Boolean> cir) {
        WorldVersion.bump();
    }
}
