package org.sreeion.solsticecycle.mixin;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelTimeAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.sreeion.solsticecycle.season.SeasonalSky;

/**
 * Replaces the vanilla day-time curve with the seasonal one. Every consumer of
 * {@code getTimeOfDay} (sun angle, sky brightness/color, star brightness,
 * {@code skyDarken}, {@code isDay}/{@code isNight}, mob spawn light checks,
 * sleeping rules) then follows the season automatically.
 */
@Mixin(LevelTimeAccess.class)
public interface LevelTimeAccessMixin {
    @Inject(method = "getTimeOfDay", at = @At("HEAD"), cancellable = true)
    private void solsticecycle$seasonalTimeOfDay(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (this instanceof Level level) {
            float timeOfDay = SeasonalSky.remapTimeOfDay(level);
            if (!Float.isNaN(timeOfDay)) {
                cir.setReturnValue(timeOfDay);
            }
        }
    }
}
