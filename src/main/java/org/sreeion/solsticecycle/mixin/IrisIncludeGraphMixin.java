package org.sreeion.solsticecycle.mixin;

import java.nio.file.Path;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.sreeion.solsticecycle.client.ComplementaryGlslPatcher;

/**
 * Optional compatibility mixin for Iris (only applied when Iris is installed).
 * Iris reads every shader source file through the private static
 * {@code IncludeGraph.readFile(Path)} while building the include graph at pack
 * load time. Patching the returned source there applies the Solstice Cycle
 * GLSL integration to stock Complementary-family packs at runtime — the same
 * edits as the pre-patched shader zips, without modifying the pack itself.
 */
@Mixin(targets = "net.irisshaders.iris.shaderpack.include.IncludeGraph", remap = false)
public abstract class IrisIncludeGraphMixin {

    @Inject(method = "readFile", at = @At("RETURN"), cancellable = true, remap = false)
    private static void solsticecycle$patchGlsl(Path path, CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(ComplementaryGlslPatcher.patch(path == null ? "?" : path.toString(), cir.getReturnValue()));
    }
}
