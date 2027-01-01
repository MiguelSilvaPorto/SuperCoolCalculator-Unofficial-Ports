package io.github.miguelsilvaporto.sccport.sparks;

/**
 * Pure numbers of the four 1.21.1 spark particles, the dust particle, the particle setting and
 * the packet limits. No Minecraft or GL classes, so the tests can check movement and life
 * without starting a game window.
 */
public final class SparkMath {

    /** 1.21.1 end rod: friction, and the fall per tick (gravity 0.0125 times 0.04). */
    public static final double END_ROD_FRICTION = 0.91D;
    public static final double END_ROD_FALL = 0.0005D;
    /** 1.21.1 electric spark: friction, and the share of the supplied velocity that it keeps. */
    public static final double ELECTRIC_SPARK_FRICTION = 0.96D;
    public static final double ELECTRIC_SPARK_VELOCITY_SCALE = 0.25D;
    public static final double DUST_FRICTION = 0.96D;
    /** 1.21.1 DustParticle scales the supplied velocity by 0.1. */
    public static final double DUST_VELOCITY_SCALE = 0.1D;
    public static final double ELECTRIC_SPARK_GRAVITY = 0.0D;
    public static final double REVERSE_PORTAL_GRAVITY = 0.0D;
    public static final double DUST_GRAVITY = 0.0D;

    public static final int END_ROD_END_RGB = 0xF2DEC9;

    public static final int MAX_COUNT = 512;
    public static final double MAX_SPREAD = 32.0D;
    public static final double MAX_SPEED = 4.0D;
    public static final double MAX_COORD = 30_000_000.0D;
    public static final float MIN_SIZE = 0.05F;
    public static final float MAX_SIZE = 8.0F;

    private SparkMath() {}

    public static float clamp01(float value) {
        if (value <= 0.0F) {
            return 0.0F;
        }
        if (value >= 1.0F) {
            return 1.0F;
        }
        return value;
    }

    public static boolean finite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }

    public static boolean finite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    // ------------------------------------------------------------------ life

    /** About three seconds: a burst needs this time to open. */
    public static int endRodLifetime(float random01) {
        return 60 + randomInt(random01, 12);
    }

    public static int electricSparkLifetime(float random01) {
        return 2 + randomInt(random01, 2);
    }

    public static int reversePortalLifetime(float random01) {
        return 60 + randomInt(random01, 2);
    }

    /** 1.21.1 DustParticle: (int)(8 / (random*0.8+0.2) * scale), at least 1. */
    public static int dustLifetime(float random01, float size) {
        float r = clamp01(random01);
        int life = (int) (8.0D / (r * 0.8D + 0.2D) * size);
        return Math.max(1, life);
    }

    private static int randomInt(float random01, int span) {
        int value = (int) (clamp01(random01) * span);
        return value >= span ? span - 1 : (value < 0 ? 0 : value);
    }

    // ------------------------------------------------------------------ size

    public static float endRodScale(float baseScale) {
        return baseScale * 0.75F;
    }

    public static float electricSparkScale(float baseScale) {
        return baseScale * 0.75F;
    }

    public static float reversePortalScale(float random01) {
        return (clamp01(random01) * 0.2F + 0.5F) * 1.5F;
    }

    public static float dustScale(float baseScale, float size) {
        return baseScale * 0.75F * size;
    }

    /** Reverse portal: shrinks evenly to a third of its size. */
    public static float reversePortalScaleFactor(float progress) {
        return 1.0F - clamp01(progress) / 1.5F;
    }

    /** End rod: full in the first half of its life, then fades to half. */
    public static float endRodAlpha(int age, int lifetime) {
        return age > lifetime / 2 ? 1.0F - (float) (age - lifetime / 2) / lifetime : 1.0F;
    }

    /** End rod colour channel: in the second half every tick goes a fifth of the way to the end colour. */
    public static float endRodChannel(float now, float end, int age, int lifetime) {
        return age > lifetime / 2 ? now + (end - now) * 0.2F : now;
    }

    // ------------------------------------------------------------------ movement

    public static double dustFrictionStep(double velocity) {
        return velocity * DUST_FRICTION;
    }

    public static double dustVelocity(double inputVelocity) {
        return inputVelocity * DUST_VELOCITY_SCALE;
    }

    /** Reverse portal: starts at rest and speeds up to the whole velocity at the end of its life. */
    public static double reversePortalStep(double velocity, int age, int lifetime) {
        return velocity * age / lifetime;
    }

    public static double nextPosition(double position, double velocity) {
        return position + velocity;
    }

    /** 1.21.1 PortalParticle/dust colour transition easing: p squared. */
    public static float transitionFactor(float progress) {
        float p = clamp01(progress);
        return p * p;
    }

    // ------------------------------------------------------------------ colour

    public static int lerpRgb(int from, int to, float amount) {
        float f = clamp01(amount);
        int r = Math.round((from >> 16 & 0xFF) + ((to >> 16 & 0xFF) - (from >> 16 & 0xFF)) * f);
        int g = Math.round((from >> 8 & 0xFF) + ((to >> 8 & 0xFF) - (from >> 8 & 0xFF)) * f);
        int b = Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * f);
        return (Math.max(0, Math.min(255, r)) << 16) | (Math.max(0, Math.min(255, g)) << 8)
            | Math.max(0, Math.min(255, b));
    }

    public static int fadeFromWhite(int endRgb, float progress) {
        return lerpRgb(0xFFFFFF, endRgb, clamp01(progress));
    }

    // ------------------------------------------------------------------ particle setting and limits

    /**
     * 1.7.10 game particle setting: 0 all, 1 decreased (random.nextInt(3) == 0 skips one in three),
     * 2 minimal (none). {@code roll} is a non-negative random integer in 0..2.
     */
    public static boolean particleAllowed(int setting, int roll) {
        if (setting >= 2) {
            return false;
        }
        if (setting <= 0) {
            return true;
        }
        return roll % 3 != 0;
    }

    public static int limitCount(int count) {
        if (count <= 0) {
            return 0;
        }
        return Math.min(MAX_COUNT, count);
    }

    public static double limitSpread(double value) {
        if (!finite(value)) {
            return 0.0D;
        }
        return Math.max(-MAX_SPREAD, Math.min(MAX_SPREAD, value));
    }

    public static double limitSpeed(double value) {
        if (!finite(value)) {
            return 0.0D;
        }
        return Math.max(0.0D, Math.min(MAX_SPEED, value));
    }

    public static float limitSize(float value) {
        if (!finite(value)) {
            return 1.0F;
        }
        return Math.max(MIN_SIZE, Math.min(MAX_SIZE, value));
    }

    public static int maskRgb(int rgb) {
        return rgb & 0xFFFFFF;
    }

    public static boolean validCoordinate(double value) {
        return finite(value) && Math.abs(value) <= MAX_COORD;
    }
}
