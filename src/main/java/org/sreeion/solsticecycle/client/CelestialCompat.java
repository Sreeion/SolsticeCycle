package org.sreeion.solsticecycle.client;

import com.mojang.math.Axis;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.sreeion.solsticecycle.Config;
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
    private CelestialCompat() {
    }

    private static float sunPathRotation() {
        try {
            return IrisApi.getInstance().getSunPathRotation();
        } catch (Throwable ignored) {
            return 0.0f;
        }
    }

    /** 1.0 while the seasonal celestial model is active, else 0.0. */
    public static float activeFlag() {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && SeasonalSky.celestialRotation(level) != null ? 1.0f : 0.0f;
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
                .rotate(Axis.ZP.rotationDegrees(sunPathRotation()))
                .rotate(celestial);
        Vector4f v = m.transform(new Vector4f(0.0f, 1.0f, 0.0f, 0.0f));
        return new Vector3f(v.x, v.y, v.z).normalize();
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
        float spr = sunPathRotation();
        Matrix4f c0 = new Matrix4f()
                .rotate(Axis.YP.rotationDegrees(-90.0f))
                .rotate(Axis.ZP.rotationDegrees(spr));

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
