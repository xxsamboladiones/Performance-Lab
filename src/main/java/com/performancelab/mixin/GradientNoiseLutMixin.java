package com.performancelab.mixin;

import com.performancelab.module.ModuleRegistry;
import net.minecraft.world.level.levelgen.synth.GradientNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Noisium-style optimization: permute masks its input to the low 8 bits and
 * resolves perms at that index on every lattice corner of every noise sample.
 * A per-instance 256-entry lookup table removes repeated permutation-table
 * work during worldgen.
 */
@Mixin(GradientNoise.class)
public abstract class GradientNoiseLutMixin {
    @Shadow
    protected byte[] perms;

    @Unique
    private int[] performancelab$permuteLut;

    @Inject(method = "permute", at = @At("HEAD"), cancellable = true)
    private void performancelab$usePermuteLut(int i, CallbackInfoReturnable<Integer> cir) {
        if (!ModuleRegistry.isActive("worldgen.noise-lut")) {
            return;
        }
        int[] lut = performancelab$permuteLut;
        if (lut == null) {
            lut = new int[256];
            for (int j = 0; j < 256; j++) {
                lut[j] = perms[j] & 255;
            }
            performancelab$permuteLut = lut;
        }
        cir.setReturnValue(lut[i & 255]);
    }
}
