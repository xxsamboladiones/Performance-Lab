package com.performancelab.mixin;

import com.performancelab.PerformanceLab;
import com.performancelab.WorldVersion;
import com.performancelab.config.PerformanceLabConfig;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(WeatherEffectRenderer.class)
public abstract class WeatherEffectRendererMixin {
    @Unique
    private static ClientLevel performancelab$cachedLevel;

    @Unique
    private static BlockPos performancelab$cachedCamPos;

    @Unique
    private static int performancelab$cachedRadius = -1;

    @Unique
    private static long performancelab$cachedWorldVersion = -1;

    @Unique
    private static List<WeatherEffectRenderer.ColumnInstance> performancelab$cachedRain;

    @Unique
    private static List<WeatherEffectRenderer.ColumnInstance> performancelab$cachedSnow;

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void performancelab$useCachedColumns(ClientLevel level, float partialTick, Vec3 cameraPos,
                                            WeatherRenderState state, CallbackInfo ci) {
        if (!PerformanceLabConfig.enabled || !PerformanceLabConfig.cacheWeatherColumns) {
            return;
        }
        int radius = net.minecraft.client.Minecraft.getInstance().options.weatherRadius().get();
        BlockPos camBlock = BlockPos.containing(Mth.floor(cameraPos.x), Mth.floor(cameraPos.y), Mth.floor(cameraPos.z));
        long version = WorldVersion.get();

        if (performancelab$cachedLevel == level
                && performancelab$cachedCamPos != null && performancelab$cachedCamPos.equals(camBlock)
                && performancelab$cachedRadius == radius
                && performancelab$cachedWorldVersion == version
                && performancelab$cachedRain != null && performancelab$cachedSnow != null) {
            state.intensity = level.getRainLevel(partialTick);
            state.radius = radius;
            state.rainColumns.addAll(performancelab$cachedRain);
            state.snowColumns.addAll(performancelab$cachedSnow);
            ci.cancel();
        }
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void performancelab$captureColumns(ClientLevel level, float partialTick, Vec3 cameraPos,
                                          WeatherRenderState state, CallbackInfo ci) {
        if (!PerformanceLabConfig.enabled || !PerformanceLabConfig.cacheWeatherColumns) {
            return;
        }
        int radius = net.minecraft.client.Minecraft.getInstance().options.weatherRadius().get();
        BlockPos camBlock = BlockPos.containing(Mth.floor(cameraPos.x), Mth.floor(cameraPos.y), Mth.floor(cameraPos.z));
        performancelab$cachedLevel = level;
        performancelab$cachedCamPos = camBlock.immutable();
        performancelab$cachedRadius = radius;
        performancelab$cachedWorldVersion = WorldVersion.get();
        performancelab$cachedRain = new ArrayList<>(state.rainColumns);
        performancelab$cachedSnow = new ArrayList<>(state.snowColumns);
    }
}
