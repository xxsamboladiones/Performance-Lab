package com.performancelab.mixin;

import com.performancelab.config.PerformanceLabConfig;
import com.performancelab.module.ModuleRegistry;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {
    @Shadow
    @Final
    private RandomSource random;

    @Shadow
    protected ClientLevel level;

    @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
    private void performancelab$cullDistantParticles(ParticleOptions parameters, double x, double y, double z,
                                                double velocityX, double velocityY, double velocityZ,
                                                CallbackInfoReturnable<net.minecraft.client.particle.Particle> cir) {
        double cullDist = ModuleRegistry.isActive("particles.cull-distance")
                ? PerformanceLabConfig.particleCullDistance : 0.0;
        double density = ModuleRegistry.isActive("particles.density")
                ? PerformanceLabConfig.particleDensity : 1.0;
        if (cullDist <= 0.0 && density >= 1.0) {
            return;
        }
        if (density < 1.0 && this.random.nextDouble() >= density) {
            cir.setReturnValue(null);
            return;
        }
        if (cullDist > 0.0) {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.gameRenderer == null) {
                return;
            }
            Camera camera = mc.gameRenderer.mainCamera();
            Vec3 pos = camera == null ? null : camera.position();
            if (pos == null) {
                return;
            }
            double dx = x - pos.x;
            double dy = y - pos.y;
            double dz = z - pos.z;
            if (dx * dx + dy * dy + dz * dz > cullDist * cullDist) {
                cir.setReturnValue(null);
            }
        }
    }
}
