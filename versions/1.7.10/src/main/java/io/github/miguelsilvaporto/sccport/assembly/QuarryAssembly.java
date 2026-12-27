/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Timelines, flight motion and bounds adapted from Super Cool Calculator 1.7.3 by XxRonaldxX
 * (MIT), client/star/StarQuarryRenderer.java and network/StarQuarryBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.assembly;

/** Pure flight, frame, star and culling maths of the Star Quarry. No GL and no Minecraft classes. */
public final class QuarryAssembly {

    public static final int FLIGHT_TICKS = 22;
    public static final int FLIGHT_DELAY = 2;
    public static final int FLIGHT_BEAM_TICKS = 8;
    public static final int FLIGHT_REMOVE_TICKS = 30;
    public static final double VIEW_DISTANCE = 160.0D;

    private QuarryAssembly() {}

    public static int colourForOrdinal(int tierOrdinal) {
        switch (tierOrdinal) {
            case 1:
                return 0xFF6A4A; // RED_DWARF
            case 2:
                return 0xF0BE2C; // YELLOW_STAR
            case 3:
                return 0x5F9BFF; // BLUE_GIANT
            case 4:
                return 0xD8EAF6; // NEUTRON_STAR
            case 5:
                return 0xB06CFF; // SINGULARITY
            default:
                return 0xFFD27A; // BASIC
        }
    }

    // ------------------------------------------------------------------ star position / star layers

    /**
     * Star position relative to the core block origin. {@code coreX/coreY/coreZ} are the core
     * block coordinates; area coordinates are absolute block coordinates (inclusive maximum).
     */
    public static void starPosition(double minX, double maxX, double minZ, double maxZ, double maxY, double coreX,
        double coreY, double coreZ, boolean orbital, double[] out3) {
        if (orbital) {
            out3[0] = 0.5D;
            out3[1] = 3.5D;
            out3[2] = 0.5D;
            return;
        }
        double sizeX = maxX - minX + 1.0D;
        double sizeZ = maxZ - minZ + 1.0D;
        double height = 4.5D + Math.min(6.0D, Math.max(sizeX, sizeZ) / 10.0D);
        out3[0] = (minX + maxX + 1.0D) / 2.0D - coreX;
        out3[1] = maxY + 1.0D + height - coreY;
        out3[2] = (minZ + maxZ + 1.0D) / 2.0D - coreZ;
    }

    public static double starLife(boolean running, boolean done) {
        return running && !done ? 1.0D : 0.35D;
    }

    public static double starPulse(double time, boolean anim) {
        return anim ? 1.0D + 0.06D * Math.sin(time * 0.09D) : 1.0D;
    }

    public static double starRotation(double time, boolean anim) {
        return anim ? AssemblyMath.wrap(time) * 0.04D : 0.0D;
    }

    public static double starBaseSize(int tierOrdinal, double time, boolean anim) {
        return (0.5D + 0.06D * tierOrdinal) * starPulse(time, anim);
    }

    public static double starSecondaryRotation(double time, boolean anim) {
        return anim ? AssemblyMath.wrap(time) * 0.04D : 0.0D;
    }

    public static double voxelHoleTime(double time, boolean anim) {
        return anim ? time : 0.0D;
    }

    public static double voxelHoleScale(double life) {
        return Math.max(0.5D, life);
    }

    // ------------------------------------------------------------------ frame

    public static double framePulse(double time) {
        return 0.75D + 0.25D * Math.sin(time * 0.12D);
    }

    public static float frameAlpha(boolean preview, double time) {
        return (float) ((preview ? 0.9D : 0.55D) * framePulse(time));
    }

    public static float frameBottomAlpha() {
        return 0.45F;
    }

    public static double frameWidth() {
        return 0.13D;
    }

    public static double framePostWidthStart() {
        return 0.14D;
    }

    public static double framePostWidthEnd() {
        return 0.02D;
    }

    public static double framePostHeight() {
        return 1.2D;
    }

    /** Fills the top frame rectangle relative to the core: x1,y,z1, x2,y,z2. */
    public static void frameTop(double minX, double maxX, double minZ, double maxZ, double maxY, double coreX,
        double coreY, double coreZ, double[] out) {
        double x1 = minX - coreX - 0.02D;
        double x2 = maxX + 1.0D - coreX + 0.02D;
        double z1 = minZ - coreZ - 0.02D;
        double z2 = maxZ + 1.0D - coreZ + 0.02D;
        double y = maxY + 1.0D - coreY + 0.03D;
        out[0] = x1;
        out[1] = y;
        out[2] = z1;
        out[3] = x2;
        out[4] = y;
        out[5] = z2;
    }

    public static void frameBottom(double minX, double minZ, double maxX, double maxZ, double minY, double coreX,
        double coreY, double coreZ, double[] out) {
        double x1 = minX - coreX - 0.02D;
        double x2 = maxX + 1.0D - coreX + 0.02D;
        double z1 = minZ - coreZ - 0.02D;
        double z2 = maxZ + 1.0D - coreZ + 0.02D;
        double y = minY - coreY - 0.02D;
        out[0] = x1;
        out[1] = y;
        out[2] = z1;
        out[3] = x2;
        out[4] = y;
        out[5] = z2;
    }

    // ------------------------------------------------------------------ beams

    public static double orbitalBeamPulse(double time) {
        return 0.6D + 0.4D * Math.abs(Math.sin(time * 0.05D));
    }

    public static double orbitalBeamU(double time) {
        return AssemblyMath.wrap(time) * 0.05D;
    }

    public static double miningBeamU(double time) {
        return -AssemblyMath.wrap(time) * 0.15D;
    }

    public static double miningBeamGlowRotation(double time) {
        return AssemblyMath.wrap(time) * 0.3D;
    }

    // ------------------------------------------------------------------ flights

    public static double flightProgress(double elapsed) {
        return Math.max(0.0D, Math.min(1.0D, (elapsed - FLIGHT_DELAY) / (double) FLIGHT_TICKS));
    }

    public static boolean flightAlive(double elapsed) {
        return elapsed >= 0.0D && elapsed <= FLIGHT_REMOVE_TICKS;
    }

    public static boolean flightBeam(double elapsed) {
        return elapsed >= 0.0D && elapsed < FLIGHT_BEAM_TICKS;
    }

    public static boolean flightBlockVisible(double elapsed) {
        if (elapsed < 0.0D || elapsed > FLIGHT_REMOVE_TICKS) {
            return false;
        }
        double p = flightProgress(elapsed);
        return p > 0.0D && p < 1.0D;
    }

    /**
     * Position of a flying block relative to the core. {@code blockCenter} is the block centre
     * relative to the core, {@code star} the star position relative to the core.
     */
    public static void flightPosition(double elapsed, double blockX, double blockY, double blockZ, double starX,
        double starY, double starZ, boolean singularity, double[] out3) {
        double p = flightProgress(elapsed);
        double pp = p * p;
        double x = blockX + (starX - blockX) * pp;
        double y = blockY + (starY - blockY) * pp;
        double z = blockZ + (starZ - blockZ) * pp;
        if (singularity && p > 0.0D && p < 1.0D) {
            double angle = p * Math.PI * 4.0D;
            double radius = (1.0D - pp) * 0.9D;
            x += Math.cos(angle) * radius;
            z += Math.sin(angle) * radius;
        }
        out3[0] = x;
        out3[1] = y;
        out3[2] = z;
    }

    public static float flightScale(double elapsed, boolean singularity) {
        double p = flightProgress(elapsed);
        double pp = p * p;
        return (float) (0.45D * (1.0D - pp) + 0.05D);
    }

    public static float flightScaleY(double elapsed, boolean singularity) {
        double p = flightProgress(elapsed);
        float scale = flightScale(elapsed, singularity);
        return singularity ? scale * (float) (1.0D + p * 1.5D) : scale;
    }

    public static double flightRotationY(double elapsed) {
        return elapsed * 0.25D;
    }

    public static double flightRotationX(double elapsed) {
        return elapsed * 0.17D;
    }

    /** Reverse-portal particles are emitted only for a singularity flight before p = 0.9. */
    public static boolean flightParticles(double elapsed, boolean singularity) {
        return singularity && flightBlockVisible(elapsed) && flightProgress(elapsed) < 0.9D;
    }

    /** Beam alpha scale for a beam to the cursor (0.45) or to a flying block. */
    public static float miningBeamStrength(double elapsed) {
        if (elapsed < 0.0D) {
            return 0.45F;
        }
        return (float) (1.0D - elapsed / 8.0D * 0.5D);
    }

    // ------------------------------------------------------------------ culling and boxes

    public static double distanceSquaredToBox(double px, double py, double pz, double minX, double minY, double minZ,
        double maxX, double maxY, double maxZ) {
        double dx = Math.max(0.0D, Math.max(minX - px, px - maxX));
        double dy = Math.max(0.0D, Math.max(minY - py, py - maxY));
        double dz = Math.max(0.0D, Math.max(minZ - pz, pz - maxZ));
        return dx * dx + dy * dy + dz * dz;
    }

    /**
     * Original StarQuarryRenderer.shouldRender: distance from the camera to the union of the
     * area box and the core block (or just the core for orbital) must be at most 160.
     */
    public static boolean shouldRender(double camX, double camY, double camZ, double coreX, double coreY,
        double coreZ, double minX, double maxX, double minY, double maxY, double minZ, double maxZ, boolean orbital) {
        double boxMinX = coreX;
        double boxMaxX = coreX + 1.0D;
        double boxMinY = coreY;
        double boxMaxY = coreY + 1.0D;
        double boxMinZ = coreZ;
        double boxMaxZ = coreZ + 1.0D;
        if (!orbital) {
            boxMinX = Math.min(boxMinX, minX);
            boxMinY = Math.min(boxMinY, minY);
            boxMinZ = Math.min(boxMinZ, minZ);
            boxMaxX = Math.max(boxMaxX, maxX + 1.0D);
            boxMaxY = Math.max(boxMaxY, maxY + 1.0D);
            boxMaxZ = Math.max(boxMaxZ, maxZ + 1.0D);
        }
        double distance = distanceSquaredToBox(camX, camY, camZ, boxMinX, boxMinY, boxMinZ, boxMaxX, boxMaxY, boxMaxZ);
        return distance <= VIEW_DISTANCE * VIEW_DISTANCE;
    }

    /**
     * Fills absolute render box coordinates (minX,minY,minZ,maxX,maxY,maxZ) as the original
     * {@code getRenderBoundingBox}: core inflated 1, star ±4, orbital expands +96 Y, else union
     * with the area box inflated 0.5.
     */
    public static void renderBox(double coreX, double coreY, double coreZ, double minX, double maxX, double minY,
        double maxY, double minZ, double maxZ, double starX, double starY, double starZ, boolean orbital,
        double[] out6) {
        double boxMinX = coreX - 1.0D;
        double boxMinY = coreY - 1.0D;
        double boxMinZ = coreZ - 1.0D;
        double boxMaxX = coreX + 2.0D;
        double boxMaxY = coreY + 2.0D;
        double boxMaxZ = coreZ + 2.0D;
        double absStarX = coreX + starX;
        double absStarY = coreY + starY;
        double absStarZ = coreZ + starZ;
        boxMinX = Math.min(boxMinX, absStarX - 4.0D);
        boxMinY = Math.min(boxMinY, absStarY - 4.0D);
        boxMinZ = Math.min(boxMinZ, absStarZ - 4.0D);
        boxMaxX = Math.max(boxMaxX, absStarX + 4.0D);
        boxMaxY = Math.max(boxMaxY, absStarY + 4.0D);
        boxMaxZ = Math.max(boxMaxZ, absStarZ + 4.0D);
        if (orbital) {
            boxMaxY += 96.0D;
        } else {
            boxMinX = Math.min(boxMinX, minX - 0.5D);
            boxMinY = Math.min(boxMinY, minY - 0.5D);
            boxMinZ = Math.min(boxMinZ, minZ - 0.5D);
            boxMaxX = Math.max(boxMaxX, maxX + 1.5D);
            boxMaxY = Math.max(boxMaxY, maxY + 1.5D);
            boxMaxZ = Math.max(boxMaxZ, maxZ + 1.5D);
        }
        out6[0] = boxMinX;
        out6[1] = boxMinY;
        out6[2] = boxMinZ;
        out6[3] = boxMaxX;
        out6[4] = boxMaxY;
        out6[5] = boxMaxZ;
    }
}
