package org.sreeion.solsticecycle.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.sreeion.solsticecycle.client.ShaderCompat;
import org.sreeion.solsticecycle.season.SeasonalSky;

/**
 * Tilts the sun and moon path around the horizon axis by the seasonal declination,
 * so the noon sun sits higher in summer and lower in winter.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Shadow
    private ClientLevel level;

    /**
     * The celestial rotation in renderSky is
     * {@code mulPose(YP(-90))} then {@code mulPose(XP(timeOfDay * 360))}.
     * This redirects the XP call — the 5th Axis.rotationDegrees call site in
     * renderSky (ordinal 4). When seasonal daylight is enabled it is replaced by
     * a rotation about the celestial pole, giving a uniform sun speed and real
     * sunrise/sunset hour angles; otherwise it falls back to the seasonal
     * orbit-plane tilt.
     */
    @Redirect(
            method = "renderSky",
            at = @At(value = "INVOKE",
                    target = "Lcom/mojang/math/Axis;rotationDegrees(F)Lorg/joml/Quaternionf;",
                    ordinal = 4)
    )
    private Quaternionf solsticecycle$tiltCelestialOrbit(Axis axis, float degrees) {
        // With an Iris shader pack the sky is rendered by the shader pipeline,
        // which derives the sun position from getTimeOfDay itself — leave the
        // vanilla dome transform untouched.
        if (ShaderCompat.shaderPackInUse()) {
            return axis.rotationDegrees(degrees);
        }
        if (this.level != null) {
            Quaternionf polar = SeasonalSky.celestialRotation(this.level);
            if (polar != null) {
                return polar;
            }
            Quaternionf rotation = axis.rotationDegrees(degrees);
            Double tilt = SeasonalSky.sunTiltDeg(this.level);
            if (tilt != null) {
                rotation.mul(Axis.ZP.rotationDegrees(tilt.floatValue()));
            }
            return rotation;
        }
        return axis.rotationDegrees(degrees);
    }

    /**
     * The sunrise/sunset color fan in renderSky is a view-space gradient
     * centered on a fixed direction. Right before its matrix is captured
     * ({@code posestack.last()}, ordinal 1 in renderSky — after the sky disc's)
     * an alignment rotation is appended so the glow sits on the actual sun.
     */
    @Redirect(
            method = "renderSky",
            at = @At(value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/PoseStack;last()Lcom/mojang/blaze3d/vertex/PoseStack$Pose;",
                    ordinal = 1)
    )
    private PoseStack.Pose solsticecycle$alignSunsetFan(PoseStack posestack) {
        if (ShaderCompat.shaderPackInUse()) {
            return posestack.last();
        }
        if (this.level != null) {
            Quaternionf alignment = SeasonalSky.sunsetFanAlignment(this.level);
            if (alignment != null) {
                posestack.mulPose(alignment);
            }
        }
        return posestack.last();
    }
}
