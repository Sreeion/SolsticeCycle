package org.sreeion.solsticecycle.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.sreeion.solsticecycle.season.SeasonalSky;

/**
 * FogRenderer#setupColor tints the fog toward the sunrise/sunset colors when
 * looking toward the sun's azimuth. With the seasonal sky that tint is wrong,
 * so getSunriseColor is suppressed for the fog path only — the sky fan in
 * renderSky still draws (aligned to the sun via LevelRendererMixin).
 */
@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
    @Redirect(
            method = "setupColor",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/DimensionSpecialEffects;getSunriseColor(FF)[F")
    )
    private static float @org.jetbrains.annotations.Nullable [] solsticecycle$noFogSunriseTint(
            DimensionSpecialEffects effects, float timeOfDay, float partialTick) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && SeasonalSky.celestialRotation(level) != null) {
            return null;
        }
        return effects.getSunriseColor(timeOfDay, partialTick);
    }
}
