package org.sreeion.solsticecycle.client;

import com.mojang.math.Axis;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import java.util.Locale;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import org.sreeion.solsticecycle.Config;
import org.sreeion.solsticecycle.astronomy.SolarGeometry;
import org.sreeion.solsticecycle.season.SeasonalSky;

/**
 * Feeds the real (seasonal) sun direction to shader packs that compute their
 * own celestial positions in GLSL — e.g. the Euphoria-patched Complementary —
 * through custom Iris uniforms, and aligns Iris's shadow camera with the same
 * direction so shadows match the rendered sun.
 *
 * Only referenced from Iris-targeted mixins, so Iris classes are always present
 * when this class is loaded.
 */
public final class CelestialCompat {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static boolean sunAngleLogged;

    private CelestialCompat() {
    }

    /** 1.0 while the seasonal celestial model is active, else 0.0. */
    public static float activeFlag() {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && SeasonalSky.celestialRotation(level) != null ? 1.0f : 0.0f;
    }

    /**
     * Synthetic day-cycle angle for patched shader packs, in the same 0..1
     * convention as Complementary's {@code timeAngle}: 0.25 at solar noon,
     * 0.75 at solar midnight, advancing uniformly with the real sun's hour
     * angle. Drives the pack's day/night flips, noon/night factors and moon
     * timing so lighting follows the seasonal sun.
     */
    public static float timeAngle() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return 0.0f;
        }
        double t = 0.25 + SeasonalSky.hourAngleDeg(level.getDayTime()) / 360.0;
        return (float) (t - Math.floor(t));
    }

    /**
     * Unit sun direction in view space (same space as the pack's
     * {@code GetSunVector()} output), or the zero vector when inactive.
     */
    public static Vector3f sunVector() {
        ClientLevel level = Minecraft.getInstance().level;
        Quaternionf celestial = level == null ? null : SeasonalSky.celestialRotation(level);
        if (celestial == null) {
            return new Vector3f();
        }
        Matrix4f m = new Matrix4f(CapturedRenderingState.INSTANCE.getGbufferModelView());
        m.rotate(Axis.YP.rotationDegrees(-90.0f))
                .rotate(celestial);
        Vector4f v = m.transform(new Vector4f(0.0f, 1.0f, 0.0f, 0.0f));
        return new Vector3f(v.x, v.y, v.z).normalize();
    }

    // ------------------------------------------------------------------
    // Synthetic sunAngle for unpatched Complementary-family packs.
    //
    // Complementary derives the sun purely from the Iris `sunAngle` uniform:
    //   sunAngle -> timeAngle -> overworldAngle -> GetSunVector()
    // (lib/common.glsl, lib/util/commonFunctions.glsl). Feeding a synthetic
    // `sunAngle` that inverts that chain makes the stock pack render the real
    // seasonal sun — including the correct day/night flips — with no pack
    // patch. Only applied while a Complementary-family pack is active.
    // ------------------------------------------------------------------

    private static boolean sunAngleComputed;
    private static long sunAngleDayTime = Long.MIN_VALUE;
    private static float sunAngleCache = Float.NaN;
    private static boolean sunAngleDiagLogged;
    private static boolean computeFailLogged;

    /**
     * Synthetic {@code sunAngle} uniform value (turns, mod 1), or NaN when the
     * seasonal model is inactive or the active pack is not Complementary-based.
     */
    public static float sunAngle() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return Float.NaN;
        }
        if (!sunAngleDiagLogged) {
            sunAngleDiagLogged = true;
            try {
                var pack = Iris.getCurrentPack();
                boolean hasOpt = pack.map(p -> p.getShaderPackOptions().getOptionValues()
                        .getStringValue("SUN_ANGLE").isPresent()).orElse(false);
                LOGGER.info("[SolsticeCycle] sunAngle diag: packPresent={} packName={} hasSunAngleOpt={} complementary={} celestialActive={}",
                        pack.isPresent(), Iris.getCurrentPackName(), hasOpt,
                        isComplementaryPack(), SeasonalSky.celestialRotation(level) != null);
            } catch (Throwable t) {
                LOGGER.info("[SolsticeCycle] sunAngle diag failed", t);
            }
        }
        if (isPhotonPack()) {
            // Photon only uses sunAngle for day/night flips (light_dir pick,
            // star rotation), so a continuous value that crosses 0.5 exactly
            // at the real horizon works: elevation +90 -> 0.0, horizon -> 0.5.
            SeasonalSky.Params params = SeasonalSky.params(level);
            if (params == null) {
                return Float.NaN;
            }
            double elevation = SolarGeometry.elevationDeg(
                    Config.latitude, params.declinationDeg(), SeasonalSky.hourAngleDeg(level.getDayTime()));
            return (float) (0.5 - elevation / 180.0);
        }
        if (!isComplementaryPack()) {
            return Float.NaN;
        }
        long dayTime = level.getDayTime();
        if (sunAngleComputed && dayTime == sunAngleDayTime) {
            return sunAngleCache;
        }
        sunAngleComputed = true;
        sunAngleDayTime = dayTime;
        try {
            sunAngleCache = computeSunAngle(level);
        } catch (Throwable t) {
            sunAngleCache = Float.NaN;
            if (!computeFailLogged) {
                computeFailLogged = true;
                LOGGER.warn("[SolsticeCycle] computeSunAngle failed", t);
            }
        }
        if (!sunAngleLogged && !Float.isNaN(sunAngleCache)) {
            sunAngleLogged = true;
            LOGGER.info("[SolsticeCycle] synthetic sunAngle active: s={} packSpr={}",
                    sunAngleCache, packSunPathRotation());
        }
        return sunAngleCache;
    }

    private static boolean isComplementaryPack() {
        try {
            var pack = Iris.getCurrentPack();
            if (pack.isEmpty()) {
                return false;
            }
            var values = pack.get().getShaderPackOptions().getOptionValues();
            // SUN_ANGLE is a Complementary-specific option — presence is a
            // more reliable check than the pack name.
            if (values.getStringValue("SUN_ANGLE").isPresent()) {
                return true;
            }
            return isComplementaryName();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Photon is not Complementary-based, but consumes the vanilla Iris
     * {@code sunPosition}/{@code moonPosition}/{@code sunAngle} uniforms
     * directly — no GLSL patch needed. Only the day/night {@code sunAngle}
     * flip needs a seasonal value (see {@link #sunAngle()}).
     */
    private static boolean isPhotonPack() {
        try {
            String name = Iris.getCurrentPackName();
            return name != null && name.toLowerCase(Locale.ROOT).contains("photon");
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isComplementaryName() {
        try {
            String name = Iris.getCurrentPackName();
            return name != null && name.toLowerCase(Locale.ROOT).contains("complementary");
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * The pack's compile-time {@code sunPathRotation} const, i.e. the user
     * {@code SUN_ANGLE} shader option resolved exactly like
     * {@code lib/common.glsl} does (including the SHADER_STYLE fallback for
     * {@code -1}). Returns 0 when unreadable.
     */
    private static float packSunPathRotation() {
        try {
            var pack = Iris.getCurrentPack();
            if (pack.isEmpty()) {
                return 0.0f;
            }
            var values = pack.get().getShaderPackOptions().getOptionValues();
            String sunAngle = values.getStringValueOrDefault("SUN_ANGLE");
            if ("-1".equals(sunAngle)) {
                return "4".equals(values.getStringValueOrDefault("SHADER_STYLE")) ? -40.0f : 0.0f;
            }
            return Float.parseFloat(sunAngle);
        } catch (Throwable ignored) {
            return 0.0f;
        }
    }

    private static float computeSunAngle(ClientLevel level) {
        Quaternionf celestial = SeasonalSky.celestialRotation(level);
        if (celestial == null) {
            return Float.NaN;
        }
        // Real sun direction in world space — the same space the pack's
        // GetSunVector() circle lives in (before gbufferModelView). No ZP
        // tilt: the sky sun is exactly YP(-90) * celestialRotation * +Y.
        float spr = packSunPathRotation();
        Matrix4f m = new Matrix4f()
                .rotate(Axis.YP.rotationDegrees(-90.0f))
                .rotate(celestial);
        Vector4f sv = m.transform(new Vector4f(0.0f, 1.0f, 0.0f, 0.0f));
        Vector3f sun = new Vector3f(sv.x, sv.y, sv.z).normalize();

        double sprR = Math.toRadians(spr);
        double cosS = Math.cos(sprR), sinS = Math.sin(sprR);

        // sunAngle -> timeAngle -> overworldAngle is monotonic and covers the
        // pack's sun circle exactly once, so a coarse scan plus a golden-section
        // refinement finds the unique best match.
        int n = 720;
        double bestS = 0.0, bestD = -2.0;
        for (int i = 0; i < n; i++) {
            double s = i / (double) n;
            double d = circleDot(s, sun, cosS, sinS);
            if (d > bestD) {
                bestD = d;
                bestS = s;
            }
        }
        double lo = bestS - 1.0 / n, hi = bestS + 1.0 / n;
        double gr = (Math.sqrt(5.0) - 1.0) / 2.0;
        double c = hi - gr * (hi - lo), d = lo + gr * (hi - lo);
        double fc = circleDot(c, sun, cosS, sinS), fd = circleDot(d, sun, cosS, sinS);
        for (int i = 0; i < 40; i++) {
            if (fc < fd) {
                lo = c; c = d; fc = fd;
                d = lo + gr * (hi - lo); fd = circleDot(d, sun, cosS, sinS);
            } else {
                hi = d; d = c; fd = fc;
                c = hi - gr * (hi - lo); fc = circleDot(c, sun, cosS, sinS);
            }
        }
        return (float) ((lo + hi) * 0.5 % 1.0 + 1.0) % 1.0f;
    }

    /** Dot product of the pack's sun-circle point at candidate sunAngle s with the real sun. */
    private static double circleDot(double s, Vector3f sun, double cosS, double sinS) {
        double ta = timeAngleOf(s);
        double raw = ta - 0.25 - Math.floor(ta - 0.25); // fract(timeAngle - 0.25)
        double oa = (raw + (Math.cos(raw * Math.PI) * -0.5 + 0.5 - raw) / 3.0) * (Math.PI * 2.0);
        double cx = -Math.sin(oa);
        double cy = Math.cos(oa) * cosS;
        double cz = -Math.cos(oa) * sinS;
        return cx * sun.x + cy * sun.y + cz * sun.z;
    }

    /** Port of the pack's sunAngle -> timeAngle remap (lib/common.glsl). */
    private static double timeAngleOf(double sunAngle) {
        double tAmin = sunAngle - 0.033333333 - Math.floor(sunAngle - 0.033333333);
        double tAlin = tAmin < 0.433333333 ? tAmin * 1.15384615385 : tAmin * 0.882352941176 + 0.117647058824;
        double hA = tAlin > 0.5 ? 1.0 : 0.0;
        double tAfrc = tAlin * 2.0 - Math.floor(tAlin * 2.0);
        double tAfrs = tAfrc * tAfrc * (3.0 - 2.0 * tAfrc);
        double tAmix = hA < 0.5 ? 0.3 : -0.1;
        return (tAfrc * (1.0 - tAmix) + tAfrs * tAmix + hA) * 0.5;
    }

    /**
     * World-space rotation that aligns the real celestial frame (sun + pole)
     * with the vanilla frame Iris's shadow camera assumes, or null when the
     * seasonal model is inactive. Applied between the baseline shadow rotation
     * and the camera snap in {@code ShadowRenderer.createShadowModelView}.
     */
    public static Matrix4f shadowFrameFix(ClientLevel level) {
        Quaternionf celestial = SeasonalSky.celestialRotation(level);
        if (celestial == null) {
            return null;
        }
        // No ZP(sunPathRotation): the seasonal model owns the sun's tilt.
        Matrix4f c0 = new Matrix4f()
                .rotate(Axis.YP.rotationDegrees(-90.0f));

        // Real frame: sun = C0 * celestial * +Y, pole = C0 * n
        // (n is the diurnal rotation axis used by SeasonalSky.celestialRotation).
        Vector3f sunR = transform(c0, celestial.transform(new Vector3f(0.0f, 1.0f, 0.0f), new Vector3f()));
        double phi = Math.toRadians(Config.latitude);
        Vector3f pole = new Quaternionf()
                .rotationY((float) Math.toRadians(SeasonalSky.CELESTIAL_YAW_DEG))
                .transform(new Vector3f((float) Math.cos(phi), (float) Math.sin(phi), 0.0f), new Vector3f());
        Vector3f poleR = transform(c0, pole);

        // Vanilla frame at the current (seasonally remapped) time of day:
        // sun = C0 * XP(skyAngle*360) * +Y, pole = C0 * x (XP fixes x).
        float skyAngle = level.getTimeOfDay(CapturedRenderingState.INSTANCE.getTickDelta());
        Quaternionf xp = Axis.XP.rotationDegrees(skyAngle * 360.0f);
        Vector3f sunV = transform(c0, xp.transform(new Vector3f(0.0f, 1.0f, 0.0f), new Vector3f()));
        Vector3f poleV = transform(c0, new Vector3f(1.0f, 0.0f, 0.0f));

        return frameBetween(sunR, poleR, sunV, poleV);
    }

    /**
     * Rotation taking the (sun, pole) frame R onto frame V. Both pairs are
     * orthonormalized identically (pole projected off the sun axis), giving a
     * proper rotation that preserves the roll of the celestial sphere.
     */
    private static Matrix4f frameBetween(Vector3f sunR, Vector3f poleR, Vector3f sunV, Vector3f poleV) {
        Vector3f e1r = new Vector3f(), e2r = new Vector3f(), e3r = new Vector3f();
        Vector3f e1v = new Vector3f(), e2v = new Vector3f(), e3v = new Vector3f();
        basis(sunR, poleR, e1r, e2r, e3r);
        basis(sunV, poleV, e1v, e2v, e3v);
        if (e2r.lengthSquared() < 1.0e-8f || e2v.lengthSquared() < 1.0e-8f) {
            return null; // sun (anti)parallel to the pole — degenerate frame
        }

        // A = Bv * Br^T, column-major set() (each group of 4 args is a column).
        Matrix4f br = new Matrix4f(), bv = new Matrix4f();
        br.set(e1r.x, e1r.y, e1r.z, 0.0f,
                e2r.x, e2r.y, e2r.z, 0.0f,
                e3r.x, e3r.y, e3r.z, 0.0f,
                0.0f, 0.0f, 0.0f, 1.0f);
        bv.set(e1v.x, e1v.y, e1v.z, 0.0f,
                e2v.x, e2v.y, e2v.z, 0.0f,
                e3v.x, e3v.y, e3v.z, 0.0f,
                0.0f, 0.0f, 0.0f, 1.0f);
        return bv.mul(br.transpose());
    }

    private static Vector3f transform(Matrix4f m, Vector3f v) {
        Vector4f r = m.transform(new Vector4f(v.x, v.y, v.z, 0.0f));
        return new Vector3f(r.x, r.y, r.z);
    }

    private static void basis(Vector3f sun, Vector3f pole, Vector3f e1, Vector3f e2, Vector3f e3) {
        e1.set(sun).normalize();
        float d = pole.dot(e1);
        e2.set(pole.x - d * e1.x, pole.y - d * e1.y, pole.z - d * e1.z).normalize();
        e3.set(e1).cross(e2);
    }
}
