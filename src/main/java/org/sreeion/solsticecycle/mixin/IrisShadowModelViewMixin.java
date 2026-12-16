package org.sreeion.solsticecycle.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.irisshaders.iris.shadows.ShadowMatrices;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.irisshaders.iris.uniforms.CameraUniforms;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.irisshaders.iris.uniforms.CelestialUniforms;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.sreeion.solsticecycle.client.CelestialCompat;

/**
 * Optional compatibility mixin for Iris (only applied when Iris is installed).
 * Iris builds the shadow camera from {@code getTimeOfDay} alone — a single-DOF
 * celestial circle that cannot express the seasonal sun. When the seasonal
 * model is active this rebuilds {@code createShadowModelView} with an extra
 * frame-alignment rotation so the shadow camera tracks the real sun direction,
 * keeping shadows consistent with the patched shader's lighting vector.
 */
@Mixin(targets = "net.irisshaders.iris.shadows.ShadowRenderer", remap = false)
public abstract class IrisShadowModelViewMixin {

    @Inject(method = "createShadowModelView", at = @At("HEAD"), cancellable = true, remap = false)
    private static void solsticecycle$shadowModelView(float sunPathRotation, float intervalSize,
                                                      float near, float far,
                                                      CallbackInfoReturnable<PoseStack> cir) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        Matrix4f fix = CelestialCompat.shadowFrameFix(level);
        if (fix == null) {
            return; // seasonal model inactive — let Iris build the vanilla matrix
        }

        // Replicates ShadowRenderer.createShadowModelView, with the frame fix
        // inserted between the baseline celestial rotation and the camera snap.
        float skyAngle = level.getTimeOfDay(CapturedRenderingState.INSTANCE.getTickDelta());
        float sunAngle = skyAngle < 0.75f ? skyAngle + 0.25f : skyAngle - 0.25f;
        if (!CelestialUniforms.isDay()) {
            sunAngle -= 0.5f;
        }

        Vector3d cam = CameraUniforms.getUnshiftedCameraPosition();
        PoseStack pose = new PoseStack();
        // sunPathRotation is zeroed: the seasonal model owns the sun's tilt,
        // so the baseline must not apply the pack's cosmetic path rotation.
        ShadowMatrices.createBaselineModelViewMatrix(pose, sunAngle, 0.0f, near, far);
        pose.mulPose(fix);
        ShadowMatrices.snapModelViewToGrid(pose, intervalSize, cam.x, cam.y, cam.z);
        cir.setReturnValue(pose);
    }
}
