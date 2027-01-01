/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Deck spot choice, rotation and grand flag adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), file star/CradleDeckBlock.java and blockstates/cradle_deck.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.Locale;

import net.minecraft.block.Block;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.facade.FacadeLight;

/** Which deck model a great cradle deck block shows, as a pure function of its offset. */
public final class CradleDeckRules {

    public enum Spot {

        FIELD_A("field_a", 0),
        FIELD_B("field_b", 0),
        DIAG("diag", 0),
        CROSS_N("cross", 0),
        CROSS_E("cross", 1),
        CROSS_S("cross", 2),
        CROSS_W("cross", 3),
        EDGE_N("edge", 0),
        EDGE_E("edge", 1),
        EDGE_S("edge", 2),
        EDGE_W("edge", 3),
        GATE_N("gate", 0),
        GATE_E("gate", 1),
        GATE_S("gate", 2),
        GATE_W("gate", 3),
        CORNER_NW("corner", 0),
        CORNER_NE("corner", 1),
        CORNER_SE("corner", 2),
        CORNER_SW("corner", 3);

        private final String model;
        private final int rotation;

        Spot(String model, int rotation) {
            this.model = model;
            this.rotation = rotation;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** Model path under {@code models/star_parts/}, without the grand suffix or glow overlay. */
        public String modelBase() {
            return "cradle/deck_" + model;
        }

        public int rotationQuarters() {
            return rotation;
        }

        public static Spot byOrdinal(int ordinal) {
            Spot[] values = values();
            return ordinal >= 0 && ordinal < values.length ? values[ordinal] : FIELD_A;
        }
    }

    private CradleDeckRules() {}

    /** Same mapping as {@code CradleDeckBlock.spotAt} of 1.7.3. */
    public static Spot spotAt(int dx, int dz, int reach) {
        int ax = Math.abs(dx);
        int az = Math.abs(dz);
        if (ax == reach && az == reach) {
            if (dz < 0) {
                return dx < 0 ? Spot.CORNER_NW : Spot.CORNER_NE;
            }
            return dx < 0 ? Spot.CORNER_SW : Spot.CORNER_SE;
        }
        if (ax != reach && az != reach) {
            if (Math.max(ax, az) != 1) {
                return ((dx + dz) & 1) == 0 ? Spot.FIELD_A : Spot.FIELD_B;
            }
            if (dx == 0) {
                return dz < 0 ? Spot.CROSS_N : Spot.CROSS_S;
            }
            if (dz == 0) {
                return dx < 0 ? Spot.CROSS_W : Spot.CROSS_E;
            }
            return Spot.DIAG;
        }
        boolean axis = ax == 0 || az == 0;
        if (az == reach) {
            if (dz < 0) {
                return axis ? Spot.GATE_N : Spot.EDGE_N;
            }
            return axis ? Spot.GATE_S : Spot.EDGE_S;
        }
        if (dx < 0) {
            return axis ? Spot.GATE_W : Spot.EDGE_W;
        }
        return axis ? Spot.GATE_E : Spot.EDGE_E;
    }

    /** Blockstate {@code y} rotation: 90 degree quarters clockwise around Y, as Minecraft. */
    public static double rotateX(double x, double z, int quarters) {
        switch (quarters & 3) {
            case 1:
                return 1.0D - z;
            case 2:
                return 1.0D - x;
            case 3:
                return z;
            default:
                return x;
        }
    }

    public static double rotateZ(double x, double z, int quarters) {
        switch (quarters & 3) {
            case 1:
                return x;
            case 2:
                return 1.0D - z;
            case 3:
                return 1.0D - x;
            default:
                return z;
        }
    }

    public static double rotateNormalX(double nx, double nz, int quarters) {
        switch (quarters & 3) {
            case 1:
                return -nz;
            case 2:
                return -nx;
            case 3:
                return nz;
            default:
                return nx;
        }
    }

    public static double rotateNormalZ(double nx, double nz, int quarters) {
        switch (quarters & 3) {
            case 1:
                return nx;
            case 2:
                return -nz;
            case 3:
                return -nx;
            default:
                return nz;
        }
    }

    public static void arrange(World world, int x, int y, int z, int dx, int dz, int reach, boolean formed) {
        if (world == null || !world.blockExists(x, y, z)) {
            return;
        }
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockCradleDeck)) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int spot = spotAt(dx, dz, reach).ordinal() + 1;
        int next = BlockCradleDeck.META_FORMED | (spot << BlockCradleDeck.SPOT_SHIFT)
            | (reach >= 3 ? BlockCradleDeck.META_GRAND : 0);
        if (!formed) {
            // Keep the spot bits so a newly formed deck shows the right model immediately.
            next = (meta & ~BlockCradleDeck.META_FORMED) & BlockCradleDeck.META_MASK;
        }
        if (next != meta) {
            world.setBlockMetadataWithNotify(x, y, z, next, 2);
            io.github.miguelsilvaporto.sccport.storage.NetworkCache.invalidate(world);
            FacadeLight.refresh(world, x, y, z);
        }
    }
}
