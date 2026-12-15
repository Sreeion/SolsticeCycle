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
import org.sreeion.solsticecycle.season.SeasonalSky;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Shadow
    private ClientLevel level;

    @Redirect(
            method = "renderSky",
            at = @At(value = "INVOKE",
                    target = "Lcom/mojang/math/Axis;rotationDegrees(F)Lorg/joml/Quaternionf;",
                    ordinal = 4)
    )
    private Quaternionf solsticecycle$tiltCelestialOrbit(Axis axis, float degrees) {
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

    @Redirect(
            method = "renderSky",
            at = @At(value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/PoseStack;last()Lcom/mojang/blaze3d/vertex/PoseStack$Pose;",
                    ordinal = 1)
    )
    private PoseStack.Pose solsticecycle$alignSunsetFan(PoseStack posestack) {
        if (this.level != null) {
            Quaternionf alignment = SeasonalSky.sunsetFanAlignment(this.level);
            if (alignment != null) {
                posestack.mulPose(alignment);
            }
        }
        return posestack.last();
    }
}
