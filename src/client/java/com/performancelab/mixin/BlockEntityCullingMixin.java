package com.performancelab.mixin;

import com.performancelab.config.PerformanceLabConfig;
import com.performancelab.module.ModuleRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * More Culling / Enhanced Block Entities-style optimization: vanilla extracts
 * render state for every block entity inside every visible section, even ones
 * far outside the camera frustum. Skipping extraction for culled block entities
 * saves per-frame CPU. Renderers flagged shouldRenderOffScreen (e.g. conduits)
 * are never culled.
 */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityCullingMixin {
    @Shadow
    private Vec3 cameraPos;

    @Inject(
            method = "tryExtractRenderState(Lnet/minecraft/world/level/block/entity/BlockEntity;FLnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;Z)Lnet/minecraft/client/renderer/blockentity/state/BlockEntityRenderState;",
            at = @At("HEAD"),
            cancellable = true
    )
    private <E extends BlockEntity, S extends BlockEntityRenderState> void performancelab$cullDistantBlockEntities(E blockEntity, float partialTick, ModelFeatureRenderer.CrumblingOverlay crumblingOverlay, boolean forceGlobal, CallbackInfoReturnable<S> cir) {
        double cullDistance = ModuleRegistry.isActive("blockentities.cull-distance")
                ? PerformanceLabConfig.blockEntityCullDistance : 0.0;
        boolean frustumCulling = ModuleRegistry.isActive("blockentities.frustum-culling");
        if ((cullDistance <= 0.0 && !frustumCulling) || forceGlobal || cameraPos == null) {
            return;
        }
        BlockEntityRenderDispatcher self = (BlockEntityRenderDispatcher) (Object) this;
        BlockEntityRenderer<E, S> renderer = self.getRenderer(blockEntity);
        if (renderer == null || renderer.shouldRenderOffScreen()) {
            return;
        }
        BlockPos pos = blockEntity.getBlockPos();
        Vec3 center = Vec3.atCenterOf(pos);
        if (cullDistance > 0.0) {
            // Never cull beyond what this renderer would draw anyway: vanilla
            // culls at renderer.getViewDistance() inside shouldRender().
            double effectiveDistance = Math.min(cullDistance, renderer.getViewDistance());
            if (effectiveDistance <= 0.0) {
                return;
            }
            double dx = center.x - cameraPos.x;
            double dy = center.y - cameraPos.y;
            double dz = center.z - cameraPos.z;
            if (dx * dx + dy * dy + dz * dz > effectiveDistance * effectiveDistance) {
                cir.setReturnValue(null);
                return;
            }
        }
        if (frustumCulling) {
            // Use the block's real outline bounds plus a margin instead of a
            // fixed box: some block entity renderers draw outside a 2x2x2 area
            // (hanging signs, wall banners, conduits), and an empty shape means
            // we cannot prove bounds — in that case do not frustum-cull.
            net.minecraft.world.level.Level level = blockEntity.getLevel();
            if (level != null) {
                net.minecraft.world.phys.shapes.VoxelShape shape =
                        blockEntity.getBlockState().getShape(level, pos);
                if (!shape.isEmpty()) {
                    AABB bounds = shape.bounds().move(pos).inflate(0.5);
                    Frustum frustum = Minecraft.getInstance().gameRenderer.mainCamera().getCullFrustum();
                    if (frustum != null && !frustum.isVisible(bounds)) {
                        cir.setReturnValue(null);
                    }
                }
            }
        }
    }
}
