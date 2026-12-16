package org.sreeion.solsticecycle.client;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

/**
 * Runtime GLSL patcher for Complementary-family shader packs. Applied by
 * {@code IrisIncludeGraphMixin} to every shader source Iris reads while
 * loading a pack, so stock (unpatched) Complementary / Unbound /
 * Euphoria-Complementary packs get the same integration as the pre-patched
 * zips — no pack edit needed.
 *
 * The patches mirror lib/common.glsl, lib/util/commonFunctions.glsl and
 * program/gbuffers_skybasic.glsl of Complementary r5.10.x:
 *  - declares the solsticecycle* uniforms (values fed by IrisExclusiveUniformsMixin)
 *  - blends timeAngle toward solsticecycleTimeAngle so day/night factors,
 *    lightVec flips, moon and stars follow the real seasonal sun
 *  - blends GetSunVector() toward solsticecycleSunVector (real sun direction)
 *  - makes the moon antipodal to the real sun in gbuffers_skybasic
 *
 * Detection is content-based (Complementary-specific anchors), so it works for
 * Reimagined, Unbound and Euphoria-generated variants and is a no-op for other
 * packs. Already-patched sources are skipped via the solsticecycleSunVector marker.
 */
public final class ComplementaryGlslPatcher {
    private static final Logger LOGGER = LogUtils.getLogger();

    private ComplementaryGlslPatcher() {
    }

    private static final String UNIFORM_DECLS =
            "uniform vec3 solsticecycleSunVector;\n" +
            "uniform float solsticecycleActive;\n" +
            "uniform float solsticecycleTimeAngle;\n";

    // SHADOW_QUALITY == -1 branches differ between pack variants:
    // Euphoria builds use worldTimeSmooth, stock Unbound uses worldTime.
    private static final String[] TIMEANGLE_FALLBACKS = {
            "float timeAngle = worldTimeSmooth / 24000.0;",
            "float timeAngle = worldTime / 24000.0;"
    };
    private static final String TIMEANGLE_MAIN =
            "float timeAngle = (tAfrc * (1.0-tAmix) + tAfrs * tAmix + hA) * 0.5;";

    private static final String GET_SUN_VECTOR_OLD =
            "#define GetSunVector() normalize((gbufferModelView * vec4(vec3(-sin(overworldAngle), cos(overworldAngle) * SUN_ROTATION_DATA) * 2000.0, 1.0)).xyz)";
    private static final String GET_SUN_VECTOR_NEW =
            "#define GetSunVector() normalize(mix((gbufferModelView * vec4(vec3(-sin(overworldAngle), cos(overworldAngle) * SUN_ROTATION_DATA) * 2000.0, 1.0)).xyz, solsticecycleSunVector, solsticecycleActive))";

    private static final String MOON_VEC_OLD =
            "vec3 rawSunVec2 = (gbufferModelView * vec4(vec3(-sin(ang), cos(ang) * sunRotationData2) * 2000.0, 1.0)).xyz;";
    private static final String MOON_VEC_NEW =
            MOON_VEC_OLD + "\n                        rawSunVec2 = normalize(mix(normalize(rawSunVec2), -solsticecycleSunVector, solsticecycleActive));";

    /**
     * Returns the patched source, or the original string when the file is not
     * part of a Complementary-family pack.
     */
    public static String patch(String path, String source) {
        if (source == null || source.contains("solsticecycleSunVector")) {
            return source;
        }
        String out = source;
        boolean changed = false;

        // lib/common.glsl — Complementary-specific timeAngle computation.
        if (out.contains(TIMEANGLE_MAIN) && out.contains("tAmix")) {
            out = UNIFORM_DECLS + out;
            for (String fallback : TIMEANGLE_FALLBACKS) {
                if (out.contains(fallback)) {
                    out = out.replace(fallback,
                            "float timeAngle = mix(" + fallback.substring("float timeAngle = ".length(),
                                    fallback.length() - 1) + ", solsticecycleTimeAngle, solsticecycleActive);");
                    changed = true;
                }
            }
            out = out.replace(TIMEANGLE_MAIN,
                    "float timeAngle = mix((tAfrc * (1.0-tAmix) + tAfrs * tAmix + hA) * 0.5, solsticecycleTimeAngle, solsticecycleActive);");
            changed = true;
        }

        // lib/util/commonFunctions.glsl — GetSunVector() macro (any variant that
        // still uses the stock overworldAngle circle).
        if (out.contains(GET_SUN_VECTOR_OLD)) {
            out = out.replace(GET_SUN_VECTOR_OLD, GET_SUN_VECTOR_NEW);
            changed = true;
        }

        // program/gbuffers_skybasic.glsl — moon vector antipodal to real sun.
        if (out.contains(MOON_VEC_OLD)) {
            out = out.replace(MOON_VEC_OLD, MOON_VEC_NEW);
            changed = true;
        }

        if (changed) {
            LOGGER.info("[SolsticeCycle] GLSL patch applied: {}", path);
        }
        return out;
    }
}
