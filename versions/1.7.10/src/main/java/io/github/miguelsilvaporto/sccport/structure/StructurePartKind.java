/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Part types, ghost model names, boxes and texts adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), client/star/{StarForgeRenderer,GreatHarvesterRenderer,
 * GreatCrafterRenderer,StellarCradleRenderer}.java and the corresponding block classes.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.structure;

import net.minecraft.block.Block;
import net.minecraft.item.Item;

import io.github.miguelsilvaporto.sccport.cradle.BlockConfinementCoil;
import io.github.miguelsilvaporto.sccport.cradle.BlockCradleDeck;
import io.github.miguelsilvaporto.sccport.cradle.BlockCradleObelisk;
import io.github.miguelsilvaporto.sccport.cradle.Cradle;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterLattice;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterSpire;
import io.github.miguelsilvaporto.sccport.crafter.CrafterBlocks;
import io.github.miguelsilvaporto.sccport.forge.BlockFocusPylon;
import io.github.miguelsilvaporto.sccport.forge.BlockStarForgeFrame;
import io.github.miguelsilvaporto.sccport.forge.ForgeBlocks;
import io.github.miguelsilvaporto.sccport.sky.BlockHarvesterMast;
import io.github.miguelsilvaporto.sccport.sky.BlockHarvesterMirror;
import io.github.miguelsilvaporto.sccport.sky.Sky;

/** Every block part that can be shown as a ghost, with its original model and shape box. */
public enum StructurePartKind {

    STAR_FORGE_FRAME("star_forge_frame", box(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D), "tile.star_forge_frame.name",
        "Star Forge Frame") {

        @Override
        public boolean matches(Block block) {
            return block instanceof BlockStarForgeFrame;
        }

        @Override
        public Item item() {
            return itemOf(ForgeBlocks.STAR_FORGE_FRAME);
        }
    },

    FOCUS_PYLON("focus_pylon", box(2.0D / 16.0D, 0.0D, 2.0D / 16.0D, 14.0D / 16.0D, 1.0D, 14.0D / 16.0D),
        "tile.focus_pylon.name", "Focus Pylon") {

        @Override
        public boolean matches(Block block) {
            return block instanceof BlockFocusPylon;
        }

        @Override
        public Item item() {
            return itemOf(ForgeBlocks.FOCUS_PYLON);
        }
    },

    HARVESTER_MIRROR("harvester_mirror", box(0.0D, 0.0D, 0.0D, 1.0D, 12.0D / 16.0D, 1.0D), "tile.harvester_mirror.name",
        "Harvester Mirror") {

        @Override
        public boolean matches(Block block) {
            return block instanceof BlockHarvesterMirror;
        }

        @Override
        public Item item() {
            return Sky.HARVESTER_MIRROR == null ? null : Sky.blockItem(Sky.HARVESTER_MIRROR);
        }
    },

    HARVESTER_MAST("harvester_mast", box(3.0D / 16.0D, 0.0D, 3.0D / 16.0D, 13.0D / 16.0D, 1.0D, 13.0D / 16.0D),
        "tile.harvester_mast.name", "Harvester Mast") {

        @Override
        public boolean matches(Block block) {
            return block instanceof BlockHarvesterMast;
        }

        @Override
        public Item item() {
            return Sky.HARVESTER_MAST == null ? null : Sky.blockItem(Sky.HARVESTER_MAST);
        }
    },

    CRAFTER_LATTICE("crafter_lattice", box(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D), "tile.crafter_lattice.name",
        "Crafter Lattice") {

        @Override
        public boolean matches(Block block) {
            return block instanceof BlockCrafterLattice;
        }

        @Override
        public Item item() {
            return itemOf(CrafterBlocks.LATTICE);
        }
    },

    CRAFTER_SPIRE("crafter_spire", box(0.25D, 0.0D, 0.25D, 0.75D, 1.0D, 0.75D), "tile.crafter_spire.name",
        "Crafter Spire") {

        @Override
        public boolean matches(Block block) {
            return block instanceof BlockCrafterSpire;
        }

        @Override
        public Item item() {
            return itemOf(CrafterBlocks.SPIRE);
        }
    },

    CONFINEMENT_COIL("confinement_coil", box(2.0D / 16.0D, 0.0D, 2.0D / 16.0D, 14.0D / 16.0D, 1.0D, 14.0D / 16.0D),
        "tile.confinement_coil.name", "Confinement Coil") {

        @Override
        public boolean matches(Block block) {
            return block instanceof BlockConfinementCoil;
        }

        @Override
        public Item item() {
            return Cradle.blockItem(Cradle.CONFINEMENT_COIL);
        }
    },

    CRADLE_DECK("cradle_deck", box(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D), "tile.cradle_deck.name", "Cradle Deck") {

        @Override
        public boolean matches(Block block) {
            return block instanceof BlockCradleDeck;
        }

        @Override
        public Item item() {
            return Cradle.blockItem(Cradle.CRADLE_DECK);
        }
    },

    CRADLE_OBELISK("cradle_obelisk", box(0.25D, 0.0D, 0.25D, 0.75D, 1.0D, 0.75D), "tile.cradle_obelisk.name",
        "Cradle Obelisk") {

        @Override
        public boolean matches(Block block) {
            return block instanceof BlockCradleObelisk;
        }

        @Override
        public Item item() {
            return Cradle.blockItem(Cradle.CRADLE_OBELISK);
        }
    };

    private static double[] box(double x1, double y1, double z1, double x2, double y2, double z2) {
        return new double[] { x1, y1, z1, x2, y2, z2 };
    }

    private static Item itemOf(Block block) {
        return block == null ? null : Item.getItemFromBlock(block);
    }

    private final String model;
    private final double[] box;
    private final String nameKey;
    private final String fallbackName;

    StructurePartKind(String model, double[] box, String nameKey, String fallbackName) {
        this.model = model;
        this.box = box;
        this.nameKey = nameKey;
        this.fallbackName = fallbackName;
    }

    public abstract boolean matches(Block block);

    /** The registered item of this part, or null before the block exists in unit tests. */
    public abstract Item item();

    public String model() {
        return model;
    }

    /** Read-only bounds {x1,y1,z1,x2,y2,z2} used for the ghost outline box. */
    public double[] box() {
        return box;
    }

    public String nameKey() {
        return nameKey;
    }

    public String fallbackName() {
        return fallbackName;
    }

    public String localizedName() {
        return StructureHintText.tr(nameKey, fallbackName);
    }
}
