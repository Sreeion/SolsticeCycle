package org.sreeion.solsticecycle.astronomy;

/**
 * Simplified solar geometry used to derive realistic day length and sun path
 * from the season. Angles are in degrees unless noted otherwise.
 */
public final class SolarGeometry {
    /** Earth's axial tilt. */
    public static final double OBLIQUITY_DEG = 23.44;

    private static final double TWO_PI = Math.PI * 2.0;

    private SolarGeometry() {
    }

    /**
     * Solar declination in degrees for a position in the year.
     *
     * @param yearProgress position in the year, 0.0 = early spring, 0.25 = early summer,
     *                     0.5 = early autumn, 0.75 = early winter (Serene Seasons order).
     * @return declination between -{@link #OBLIQUITY_DEG} and +{@link #OBLIQUITY_DEG}
     */
    public static double declinationDeg(double yearProgress) {
        // Peaks at the summer solstice. 0.26 places it at the start of summer,
        // matching a Serene Seasons year where spring begins around the equinox.
        return OBLIQUITY_DEG * Math.cos(TWO_PI * (yearProgress - 0.26));
    }

    /**
     * Fraction of the full day (0.0 - 1.0) during which the sun is above the horizon.
     *
     * @param latitudeDeg    world latitude in degrees
     * @param declinationDeg solar declination from {@link #declinationDeg}
     */
    public static double daylightFraction(double latitudeDeg, double declinationDeg) {
        double phi = Math.toRadians(clamp(latitudeDeg, -89.9, 89.9));
        double delta = Math.toRadians(declinationDeg);
        // cos of the hour angle at sunrise/sunset: cos(H) = -tan(phi) * tan(delta)
        double cosHalfDay = -Math.tan(phi) * Math.tan(delta);
        if (cosHalfDay <= -1.0) {
            return 1.0; // midnight sun
        }
        if (cosHalfDay >= 1.0) {
            return 0.0; // polar night
        }
        double halfDayDeg = Math.toDegrees(Math.acos(cosHalfDay));
        // day length in hours = 2 * halfDayDeg / 15, fraction of 24h = halfDayDeg / 180
        return clamp(halfDayDeg / 180.0, 0.0, 1.0);
    }

    /**
     * Tilt of the sun's daily arc in degrees, used to render the seasonal sun path.
     * Equals latitude minus declination; at the solstices this is largest.
     * Values beyond ±90° are meaningful: they describe polar day/night, where the
     * noon sun sits below (or circles above) the horizon. The reachable range is
     * ±(90 + 23.44) = ±113.44°, so clamp to ±180° rather than ±90°.
     */
    public static double sunTiltDeg(double latitudeDeg, double declinationDeg) {
        return clamp(latitudeDeg - declinationDeg, -180.0, 180.0);
    }

    /**
     * Solar elevation above the horizon in degrees.
     *
     * @param latitudeDeg    world latitude
     * @param declinationDeg solar declination
     * @param hourAngleDeg   hour angle: 0 at solar noon, negative in the morning, positive in the afternoon
     */
    public static double elevationDeg(double latitudeDeg, double declinationDeg, double hourAngleDeg) {
        double phi = Math.toRadians(clamp(latitudeDeg, -89.9, 89.9));
        double delta = Math.toRadians(declinationDeg);
        double h = Math.toRadians(hourAngleDeg);
        double sinElev = Math.sin(phi) * Math.sin(delta) + Math.cos(phi) * Math.cos(delta) * Math.cos(h);
        return Math.toDegrees(Math.asin(clamp(sinElev, -1.0, 1.0)));
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
