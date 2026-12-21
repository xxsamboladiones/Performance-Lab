package com.performancelab.mixin;

import com.performancelab.module.ModuleRegistry;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleGroup.class)
public abstract class ParticleGroupMixin<P extends Particle> {
    @Unique
    private double performancelab$camX;

    @Unique
    private double performancelab$camY;

    @Unique
    private double performancelab$camZ;

    @Unique
    private double performancelab$tickDistSq = -1.0;

    @Unique
    private double performancelab$cullDistSq = -1.0;

    @Unique
    private boolean performancelab$cameraValid;

    /**
     * Captures the camera once per tickParticles call. If the camera cannot be
     * resolved, ALL derived state is invalidated — a stale camera position must
     * never feed distance culling.
     */
    @Inject(method = "tickParticles", at = @At("HEAD"))
    private void performancelab$captureCamera(CallbackInfo ci) {
        performancelab$cameraValid = false;
        double dist = ModuleRegistry.isActive("particles.tick-distance")
                ? com.performancelab.config.PerformanceLabConfig.particleTickDistance : 0.0;
        double cull = ModuleRegistry.isActive("particles.cull-distance")
                ? com.performancelab.config.PerformanceLabConfig.particleCullDistance : 0.0;
        performancelab$tickDistSq = dist > 0.0 ? dist * dist : -1.0;
        performancelab$cullDistSq = cull > 0.0 ? cull * cull : -1.0;
        if (performancelab$tickDistSq < 0.0 && performancelab$cullDistSq < 0.0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.gameRenderer == null) {
            performancelab$tickDistSq = -1.0;
            performancelab$cullDistSq = -1.0;
            return;
        }
        Camera camera = mc.gameRenderer.mainCamera();
        Vec3 pos = camera == null ? null : camera.position();
        if (pos == null) {
            performancelab$tickDistSq = -1.0;
            performancelab$cullDistSq = -1.0;
            return;
        }
        performancelab$camX = pos.x;
        performancelab$camY = pos.y;
        performancelab$camZ = pos.z;
        performancelab$cameraValid = true;
    }

    @Inject(method = "tickParticle", at = @At("HEAD"), cancellable = true)
    private void performancelab$skipDistantParticleTick(Particle particle, CallbackInfo ci) {
        if (!performancelab$cameraValid
                || (performancelab$tickDistSq < 0.0 && performancelab$cullDistSq < 0.0)) {
            return;
        }
        AABB bb = particle.getBoundingBox();
        double cx = (bb.minX + bb.maxX) * 0.5;
        double cy = (bb.minY + bb.maxY) * 0.5;
        double cz = (bb.minZ + bb.maxZ) * 0.5;
        double dx = cx - performancelab$camX;
        double dy = cy - performancelab$camY;
        double dz = cz - performancelab$camZ;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (performancelab$cullDistSq >= 0.0 && distSq > performancelab$cullDistSq) {
            particle.remove();
            ci.cancel();
            return;
        }
        if (performancelab$tickDistSq < 0.0 || distSq <= performancelab$tickDistSq) {
            return;
        }
        ParticleAccessor accessor = (ParticleAccessor) particle;
        int age = accessor.performancelab$getAge();
        if (age + 1 >= accessor.performancelab$getLifetime()) {
            particle.remove();
        } else {
            accessor.performancelab$setAge(age + 1);
        }
        ci.cancel();
    }
}
