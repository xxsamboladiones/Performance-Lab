package com.performancelab.mixin;

import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LayerLightSectionStorage.class)
public interface LayerLightSectionStorageAccessor {
    @Invoker("getStoredLevel")
    int performancelab$getStoredLevel(long pos);

    @Invoker("setStoredLevel")
    void performancelab$setStoredLevel(long pos, int level);
}
