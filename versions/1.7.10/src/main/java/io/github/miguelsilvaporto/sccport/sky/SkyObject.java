package io.github.miguelsilvaporto.sccport.sky;

import java.util.Locale;

/**
 * The five celestial objects of Super Cool Calculator 1.7.3 and their orbital mathematics.
 *
 * <p>
 * Ported from Super Cool Calculator 1.7.3 (MIT) by XxRonaldxX: SkyObject.java. See
 * licenses/SuperCoolCalculator-1.7.3-LICENSE.txt. This class has no Minecraft or OpenGL dependencies so it can be
 * tested and reused on both sides.
 */
public enum SkyObject {

    RED_DWARF(13.0, 0.0, 5.0F, 16738894, 0.0),
    YELLOW_STAR(24.0, 144.0, 6.5F, 16765514, 12.0),
    BLUE_GIANT(34.0, 288.0, 9.0F, 7316223, -9.0),
    NEUTRON_STAR(27.0, 196.0, 3.5F, 15135999, 30.0),
    SINGULARITY(43.0, 70.0, 11.0F, 16754768, 3.0);

    public static final double POLE_ALTITUDE = 45.0;
    public static final long DAY_LENGTH = 24000L;

    private static final double POLE_Y = Math.sin(Math.toRadians(45.0));
    private static final double POLE_Z = -Math.cos(Math.toRadians(45.0));
    private static final double SIDE_Y = Math.cos(Math.toRadians(45.0));
    private static final double SIDE_Z = Math.sin(Math.toRadians(45.0));

    public final double polarDistance;
    public final double phase;
    public final float size;
    public final int color;
    public final double drift;
    private final String id;

    SkyObject(double polarDistance, double phase, float size, int color, double drift) {
        this.polarDistance = polarDistance;
        this.phase = phase;
        this.size = size;
        this.color = color;
        this.drift = drift;
        this.id = name().toLowerCase(Locale.ROOT);
    }

    public String id() {
        return id;
    }

    /** Returns the object whose id or enum name matches, or null. Accepts dashes and any letter case. */
    public static SkyObject byId(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim()
            .toLowerCase(Locale.ROOT)
            .replace('-', '_');
        for (SkyObject object : values()) {
            if (object.id.equals(normalized)) {
                return object;
            }
        }
        return null;
    }

    public static double turn(long dayTime, float partialTick) {
        return ((double) dayTime + partialTick) / 24000.0;
    }

    public double orbitDegrees(double turn) {
        return this.phase + turn * (360.0 + this.drift);
    }

    /** Writes the normalized direction vector for the given turn into {@code out[0..2]}. */
    public void direction(double turn, double[] out) {
        double polar = Math.toRadians(this.polarDistance);
        double orbit = Math.toRadians(this.orbitDegrees(turn) % 360.0);
        double cosOrbit = Math.cos(orbit);
        double sinOrbit = Math.sin(orbit);

        // pole = (0, sin 45, -cos 45); east = (1, 0, 0);
        // side = -normalize(pole x east) = (0, cos 45, sin 45)
        double circleX = cosOrbit;
        double circleY = SIDE_Y * sinOrbit;
        double circleZ = SIDE_Z * sinOrbit;

        double sinPolar = Math.sin(polar);
        double cosPolar = Math.cos(polar);
        double x = circleX * sinPolar;
        double y = POLE_Y * cosPolar + circleY * sinPolar;
        double z = POLE_Z * cosPolar + circleZ * sinPolar;

        double length = Math.sqrt(x * x + y * y + z * z);
        if (length != 0.0) {
            x /= length;
            y /= length;
            z /= length;
        }
        out[0] = x;
        out[1] = y;
        out[2] = z;
    }

    public double[] direction(double turn) {
        double[] out = new double[3];
        this.direction(turn, out);
        return out;
    }

    public double altitude(double turn) {
        double[] dir = new double[3];
        this.direction(turn, dir);
        return Math.toDegrees(Math.asin(clamp(dir[1], -1.0, 1.0)));
    }

    public double heightFactor(double turn) {
        double altitude = Math.max(0.0, this.altitude(turn));
        return 0.5 + Math.sin(Math.toRadians(altitude));
    }

    public static int moonPhase(long dayTime) {
        return (int) ((dayTime / 24000L % 8L + 8L) % 8L);
    }

    /**
     * Visibility factor used by the sky renderer: {@code timeOfDay} is the celestial angle from the world provider
     * (0..1) and {@code rainLevel} the interpolated rain strength.
     */
    public static float visibility(float timeOfDay, float rainLevel) {
        float cos = (float) Math.cos(timeOfDay * (float) (Math.PI * 2.0));
        float b = clamp(1.0F - (cos * 2.0F + 0.25F), 0.0F, 1.0F);
        float c = b * b * 0.5F;
        float clear = 0.42F + Math.min(1.0F, c * 2.0F) * 0.58F;
        return clear * (1.0F - rainLevel * 0.6F);
    }

    private static double clamp(double value, double min, double max) {
        return value < min ? min : (value > max ? max : value);
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : (value > max ? max : value);
    }
}
