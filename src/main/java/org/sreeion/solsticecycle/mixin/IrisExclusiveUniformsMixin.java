package org.sreeion.solsticecycle.mixin;

import net.irisshaders.iris.gl.uniform.UniformHolder;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.sreeion.solsticecycle.client.CelestialCompat;

/**
 * Optional compatibility mixin for Iris (only applied when Iris is installed).
 * Registers the {@code solsticecycleSunVector}/{@code solsticecycleActive}
 * custom uniforms consumed by patched shader packs (e.g. Euphoria-patched
 * Complementary) to render the real seasonal sun position.
 */
@Mixin(targets = "net.irisshaders.iris.uniforms.IrisExclusiveUniforms", remap = false)
public abstract class IrisExclusiveUniformsMixin {

    @Inject(method = "addIrisExclusiveUniforms", at = @At("TAIL"), remap = false)
    private static void solsticecycle$addUniforms(UniformHolder holder, CallbackInfo ci) {
        holder.uniform3f(UniformUpdateFrequency.PER_FRAME, "solsticecycleSunVector", CelestialCompat::sunVector);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "solsticecycleActive",
                (net.irisshaders.iris.gl.uniform.FloatSupplier) CelestialCompat::activeFlag);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "solsticecycleTimeAngle",
                (net.irisshaders.iris.gl.uniform.FloatSupplier) CelestialCompat::timeAngle);
    }
}
