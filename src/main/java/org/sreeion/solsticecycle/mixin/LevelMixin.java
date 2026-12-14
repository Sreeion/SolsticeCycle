package org.sreeion.solsticecycle.mixin;

import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.sreeion.solsticecycle.season.SeasonalSky;

/**
 * Returns the real solar hour angle from {@code Level#getSunAngle} so consumers
 * that check its sign (the sunrise/sunset color band in {@code renderSky})
 * keep working with the elevation-based time-of-day curve.
 */
@Mixin(Level.class)
public abstract class LevelMixin {
    @Inject(method = "getSunAngle", at = @At("HEAD"), cancellable = true)
    private void solsticecycle$sunAngle(float partialTick, CallbackInfoReturnable<Float> cir) {
        Float angle = SeasonalSky.sunAngleRadians((Level) (Object) this);
        if (angle != null) {
            cir.setReturnValue(angle);
        }
    }
}
