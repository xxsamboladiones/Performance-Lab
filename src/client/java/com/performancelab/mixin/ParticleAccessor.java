package com.performancelab.mixin;

import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Particle.class)
public interface ParticleAccessor {
    @Accessor("age")
    int performancelab$getAge();

    @Accessor("age")
    void performancelab$setAge(int age);

    @Accessor("lifetime")
    int performancelab$getLifetime();
}
