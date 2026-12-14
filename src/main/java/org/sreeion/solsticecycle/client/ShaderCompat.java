package org.sreeion.solsticecycle.client;

import java.lang.reflect.Method;

/**
 * Detects whether an Iris shader pack is actively rendering the world.
 * Iris is an optional runtime dependency, so everything is resolved
 * reflectively — the mod must keep working when Iris is absent.
 */
public final class ShaderCompat {
    private static boolean initialized;
    private static boolean irisPresent;
    private static Object irisApi;
    private static Method isShaderPackInUse;
    private static Method getSunPathRotation;

    private ShaderCompat() {
    }

    private static void init() {
        initialized = true;
        try {
            Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            irisApi = apiClass.getMethod("getInstance").invoke(null);
            isShaderPackInUse = apiClass.getMethod("isShaderPackInUse");
            try {
                getSunPathRotation = apiClass.getMethod("getSunPathRotation");
            } catch (NoSuchMethodException ignored) {
                getSunPathRotation = null;
            }
            irisPresent = true;
        } catch (Throwable ignored) {
            irisApi = null;
            isShaderPackInUse = null;
        }
    }

    /** True while an Iris shader pack (e.g. Complementary) is rendering. */
    public static boolean shaderPackInUse() {
        if (!initialized) {
            init();
        }
        if (!irisPresent) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(isShaderPackInUse.invoke(irisApi));
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Sun path rotation (degrees) of the active shader pack, or 0. */
    public static float sunPathRotation() {
        if (!initialized) {
            init();
        }
        if (!irisPresent || getSunPathRotation == null) {
            return 0.0f;
        }
        try {
            return ((Number) getSunPathRotation.invoke(irisApi)).floatValue();
        } catch (Throwable ignored) {
            return 0.0f;
        }
    }
}
