package org.sreeion.solsticecycle.season;

import com.mojang.math.Axis;
import net.minecraft.world.level.Level;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.sreeion.solsticecycle.Config;
import org.sreeion.solsticecycle.astronomy.SolarGeometry;
import sereneseasons.api.season.ISeasonState;
import sereneseasons.api.season.SeasonHelper;

public final class SeasonalSky {
    private static final double TICKS_PER_DAY = 24000.0;
    // dayTime at which the sun crosses the meridian (solar noon).
    private static final long NOON_TICKS = 6000L;
    private static final int SUB_SEASONS_PER_YEAR = 12;
    /** Fixed yaw applied to the whole celestial sphere, in degrees. */
    public static final float CELESTIAL_YAW_DEG = 180.0f;

    public record Params(double yearProgress, double declinationDeg, double sunTiltDeg) {
    }

    // params() is called several times per frame; cache per level+dayTime.
    private static Level paramsLevel;
    private static long paramsDayTime = Long.MIN_VALUE;
    private static Params paramsCache;

    private SeasonalSky() {
    }

    public static void invalidateParams() {
        paramsLevel = null;
        paramsDayTime = Long.MIN_VALUE;
        paramsCache = null;
    }

    public static Params params(Level level) {
        long dayTime = level.getDayTime();
        if (level == paramsLevel && dayTime == paramsDayTime) {
            return paramsCache;
        }
        Params params = compute(level);
        paramsLevel = level;
        paramsDayTime = dayTime;
        paramsCache = params;
        return params;
    }

    private static Params compute(Level level) {
        if (!Config.seasonalDaylight) {
            return null;
        }
        ISeasonState state;
        try {
            state = SeasonHelper.getSeasonState(level);
        } catch (Throwable ignored) {
            return null; // Serene Seasons absent or not initialized yet
        }
        if (state == null) {
            return null;
        }

        // Position inside the current sub-season. Serene Seasons uses uniform
        // sub-season durations, so the tick within the sub-season is the cycle
        // tick modulo the sub-season duration.
        int subSeason = state.getSubSeason().ordinal();
        long subSeasonDuration = state.getSubSeasonDuration();
        double subProgress = subSeasonDuration > 0
                ? Math.floorMod(state.getSeasonCycleTicks(), subSeasonDuration) / (double) subSeasonDuration
                : 0.0;
        double yearProgress = (subSeason + Math.min(subProgress, 0.999999)) / SUB_SEASONS_PER_YEAR;

        double declination = SolarGeometry.declinationDeg(yearProgress);
        double tilt = SolarGeometry.sunTiltDeg(Config.latitude, declination);
        return new Params(yearProgress, declination, tilt);
    }

    public static double hourAngleDeg(long dayTime) {
        return Math.floorMod(dayTime - NOON_TICKS, (long) TICKS_PER_DAY) / TICKS_PER_DAY * 360.0;
    }

    public static float remapTimeOfDay(Level level) {
        if (!Config.seasonalDaylight || level.dimensionType().hasFixedTime()) {
            return Float.NaN;
        }
        Params params = params(level);
        if (params == null) {
            return Float.NaN;
        }
        double elevation = SolarGeometry.elevationDeg(
                Config.latitude, params.declinationDeg(), hourAngleDeg(level.getDayTime()));
        return (float) (0.25 - Math.toRadians(elevation) / (Math.PI * 2.0));
    }

    public static Quaternionf celestialRotation(Level level) {
        if (!Config.seasonalDaylight || level.dimensionType().hasFixedTime()) {
            return null;
        }
        Params params = params(level);
        if (params == null) {
            return null;
        }
        double phi = Math.toRadians(Config.latitude);
        // North celestial pole direction in the sky frame: (north, up, east).
        // Negative hour angle because afternoon (H > 0) must move the sun west.
        Quaternionf rotation = new Quaternionf().rotationAxis(
                (float) -Math.toRadians(hourAngleDeg(level.getDayTime())),
                (float) Math.cos(phi), (float) Math.sin(phi), 0.0f);
        // Noon tilt places the sun at elevation 90 - latitude + declination.
        rotation.mul(Axis.ZP.rotationDegrees((float) params.sunTiltDeg()));
        // Fixed yaw of the whole celestial sphere about the vertical axis.
        return new Quaternionf().rotationY((float) Math.toRadians(CELESTIAL_YAW_DEG)).mul(rotation);
    }

    public static Quaternionf sunsetFanAlignment(Level level) {
        Quaternionf celestial = celestialRotation(level);
        if (celestial == null) {
            return null;
        }
        // Sun direction in dome-local space: YP(-90) * celestialRotation * +Y,
        // matching how the sun quad is transformed in renderSky.
        Vector3f sunDir = new Vector3f(0.0f, 1.0f, 0.0f);
        Axis.YP.rotationDegrees(-90.0f).mul(celestial).transform(sunDir);
        // The glow is a horizon arc: keep only the sun's azimuth, flatten the
        // elevation, so the fan yaws with the sun instead of tumbling with it.
        sunDir.y = 0.0f;
        if (sunDir.lengthSquared() < 1.0e-6f) {
            return null;
        }
        sunDir.normalize();

        // Vanilla fan frame F = XP(90) * ZP(f3) * ZP(90); f3 flips 180° during
        // the night/morning half (same sign rule as Level#getSunAngle).
        float flip = Math.sin(Math.toRadians(hourAngleDeg(level.getDayTime()))) < 0.0 ? 180.0f : 0.0f;
        Quaternionf fan = Axis.XP.rotationDegrees(90.0f)
                .mul(Axis.ZP.rotationDegrees(flip))
                .mul(Axis.ZP.rotationDegrees(90.0f));

        // The fan's glow center is its +Y vertex; rotate +Y onto F^-1 * sunDir
        // so that after F is applied the glow lands on the sun.
        Vector3f target = fan.transformInverse(sunDir, new Vector3f());
        Vector3f axis = new Vector3f(0.0f, 1.0f, 0.0f).cross(target);
        if (axis.lengthSquared() < 1.0e-6f) {
            return target.y >= 0.0f
                    ? new Quaternionf()
                    : new Quaternionf().rotationAxis((float) Math.PI, 1.0f, 0.0f, 0.0f);
        }
        axis.normalize();
        float angle = (float) Math.acos(Math.max(-1.0, Math.min(1.0, target.y)));
        return new Quaternionf().rotationAxis(angle, axis.x(), axis.y(), axis.z());
    }

    public static Float sunAngleRadians(Level level) {
        if (!Config.seasonalDaylight || level.dimensionType().hasFixedTime()) {
            return null;
        }
        if (params(level) == null) {
            return null;
        }
        return (float) Math.toRadians(hourAngleDeg(level.getDayTime()));
    }

    public static boolean isSunUp(Level level) {
        Params params = params(level);
        if (params == null || !Config.seasonalDaylight || level.dimensionType().hasFixedTime()) {
            return false;
        }
        return SolarGeometry.elevationDeg(
                Config.latitude, params.declinationDeg(), hourAngleDeg(level.getDayTime())) > 0.0;
    }

    public static Double sunTiltDeg(Level level) {
        Params params = params(level);
        return params == null ? null : params.sunTiltDeg();
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
