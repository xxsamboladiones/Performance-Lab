package com.performancelab.mixin;

import com.mojang.datafixers.DataFixer;
import com.performancelab.module.ModuleRegistry;
import com.mojang.serialization.Dynamic;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.datafix.DataFixTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * ModernFix-style optimization: chunk/entity NBT is run through the data fixer on
 * every load. When the stored version already matches the target version the fixer
 * is a no-op, so we can skip the Dynamic wrapper allocation and the DFU traversal.
 */
@Mixin(DataFixTypes.class)
public abstract class DataFixTypesMixin {
    @Inject(method = "update(Lcom/mojang/datafixers/DataFixer;Lnet/minecraft/nbt/CompoundTag;II)Lnet/minecraft/nbt/CompoundTag;", at = @At("HEAD"), cancellable = true)
    private void performancelab$skipUnneededNbtFix(DataFixer fixer, CompoundTag input, int version, int targetVersion,
                                              CallbackInfoReturnable<CompoundTag> cir) {
        if (ModuleRegistry.isActive("world.datafix-skip") && version == targetVersion) {
            cir.setReturnValue(input);
        }
    }

    @Inject(method = "update(Lcom/mojang/datafixers/DataFixer;Lcom/mojang/serialization/Dynamic;II)Lcom/mojang/serialization/Dynamic;", at = @At("HEAD"), cancellable = true)
    private <T> void performancelab$skipUnneededDynamicFix(DataFixer fixer, Dynamic<T> input, int version, int targetVersion,
                                                      CallbackInfoReturnable<Dynamic<T>> cir) {
        if (ModuleRegistry.isActive("world.datafix-skip") && version == targetVersion) {
            cir.setReturnValue(input);
        }
    }
}
