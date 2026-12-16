package org.sreeion.solsticecycle.mixin;

import com.mojang.math.Axis;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.sreeion.solsticecycle.client.CelestialCompat;
import org.sreeion.solsticecycle.season.SeasonalSky;

/**
 * Optional compatibility mixin for Iris (only applied when Iris is installed).
 * Iris derives {@code sunPosition}/{@code moonPosition}/{@code shadowLightPosition}
 * uniforms from {@code getTimeOfDay} alone, which can only express a single-DOF
 * great-circle path. This replaces them with the real solar direction computed
 * by {@link SeasonalSky#celestialRotation}, so shader packs that consume these
 * uniforms (e.g. a patched Complementary) get the true latitude/declination sun.
 */
@Mixin(targets = "net.irisshaders.iris.uniforms.CelestialUniforms", remap = false)
public abstract class IrisCelestialUniformsMixin {

    @Inject(method = "getSunPosition", at = @At("HEAD"), cancellable = true, remap = false)
    private void solsticecycle$sunPosition(CallbackInfoReturnable<Vector4f> cir) {
        Vector4f pos = realPosition(100.0f, false);
        if (pos != null) {
            cir.setReturnValue(pos);
        }
    }

    @Inject(method = "getMoonPosition", at = @At("HEAD"), cancellable = true, remap = false)
    private void solsticecycle$moonPosition(CallbackInfoReturnable<Vector4f> cir) {
        Vector4f pos = realPosition(-100.0f, false);
        if (pos != null) {
            cir.setReturnValue(pos);
        }
    }

    @Inject(method = "getShadowLightPosition", at = @At("HEAD"), cancellable = true, remap = false)
    private void solsticecycle$shadowLightPosition(CallbackInfoReturnable<Vector4f> cir) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        Vector4f pos = realPosition(SeasonalSky.isSunUp(level) ? 100.0f : -100.0f, false);
        if (pos != null) {
            cir.setReturnValue(pos);
        }
    }

    /**
     * Complementary-family packs derive the entire sun (direction, day/night
     * flips, moon timing) from the {@code sunAngle} uniform alone. When such a
     * pack is active this returns a synthetic angle that inverts the pack's
     * GLSL chain so it lands on the real seasonal sun; other packs and the
     * inactive model keep Iris's original value.
     */
    @Inject(method = "getSunAngle", at = @At("HEAD"), cancellable = true, remap = false)
    private static void solsticecycle$sunAngle(CallbackInfoReturnable<Float> cir) {
        float angle = CelestialCompat.sunAngle();
        if (!Float.isNaN(angle)) {
            cir.setReturnValue(angle);
        }
    }

    @Inject(method = "getShadowLightPositionInWorldSpace", at = @At("HEAD"), cancellable = true, remap = false)
    private void solsticecycle$shadowLightPositionInWorldSpace(CallbackInfoReturnable<Vector4f> cir) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        Vector4f pos = realPosition(SeasonalSky.isSunUp(level) ? 100.0f : -100.0f, true);
        if (pos != null) {
            cir.setReturnValue(pos);
        }
    }

    /**
     * Same transform chain Iris uses — gbuffer model view (unless world space),
     * YP(-90), then the celestial rotation — but with
     * {@link SeasonalSky#celestialRotation} in place of the vanilla
     * time-of-day XP rotation and without the pack's sunPathRotation tilt.
     */
    private static Vector4f realPosition(float y, boolean worldSpace) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return null;
        }
        Quaternionf celestial = SeasonalSky.celestialRotation(level);
        if (celestial == null) {
            return null;
        }
        Matrix4f m = worldSpace
                ? new Matrix4f()
                : new Matrix4f(CapturedRenderingState.INSTANCE.getGbufferModelView());
        // No ZP(sunPathRotation): the seasonal model owns the sun's tilt
        // (latitude + declination); a pack's cosmetic path-rotation slider
        // (e.g. Photon's) must not bend it.
        m.rotate(Axis.YP.rotationDegrees(-90.0f))
                .rotate(celestial);
        return m.transform(new Vector4f(0.0f, y, 0.0f, 0.0f));
    }
}
