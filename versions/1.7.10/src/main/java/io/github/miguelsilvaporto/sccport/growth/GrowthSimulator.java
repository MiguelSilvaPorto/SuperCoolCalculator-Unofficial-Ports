/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockGrass;
import net.minecraft.block.BlockSapling;
import net.minecraft.block.IGrowable;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.IPlantable;

import io.github.miguelsilvaporto.sccport.breaking.BreakingHarvester;

/**
 * Plants a seed or sapling in a {@link GrowthWorld}, lets it grow by its own rules and breaks all that came of it. The
 * drops are those of the real blocks with their real chances; nothing is listed by hand. Server thread only.
 */
public final class GrowthSimulator {

    /** Random ticks that a plant gets at most; a block in the world gets one in about 68 seconds. */
    private static final int MOST_TICKS = 6000;
    /** So many random ticks without any change: the plant is grown up. */
    private static final int QUIET_TICKS = 400;
    private static final long MOST_NANOS = 250000000L;

    public static final class Result {

        private final List<ItemStack> drops;
        private final int randomTicks;
        private final int blocks;
        private final String problem;
        private PlantLook look;

        Result(List<ItemStack> drops, int randomTicks, int blocks, String problem) {
            this.drops = drops;
            this.randomTicks = randomTicks;
            this.blocks = blocks;
            this.problem = problem;
        }

        public boolean grew() {
            return problem == null;
        }

        /** What one harvest gives; rolled anew for each one. */
        public List<ItemStack> drops() {
            return drops;
        }

        /** Random ticks from the planting to the last change. */
        public int randomTicks() {
            return randomTicks;
        }

        public int blocks() {
            return blocks;
        }

        Result seen(PlantLook pictures) {
            look = pictures;
            return this;
        }

        /** How it looked while it grew, or null. */
        public PlantLook look() {
            return look;
        }

        /** Null when it grew, otherwise a short word why not. */
        public String problem() {
            return problem;
        }
    }

    private static GrowthWorld garden;
    private static BreakingHarvester gardener;
    private static boolean busy;

    private GrowthSimulator() {}

    /** Lets go of the world when the server stops. */
    public static void clear() {
        garden = null;
        gardener = null;
    }

    /** One life of a plant on this ground. Errors of other mods end in a {@link Result#problem()}. */
    public static Result grow(World real, ItemStack seed, Block soil, int soilMeta, BiomeGenBase biome) {
        return grow(real, seed, soil, soilMeta, null, 0, biome);
    }

    /** The block below the soil matters to some crops, null for dirt. */
    public static Result grow(World real, ItemStack seed, Block soil, int soilMeta, Block below, int belowMeta,
        BiomeGenBase biome) {
        if (seed == null || seed.getItem() == null || soil == null) {
            return failed("empty");
        }
        if (busy) {
            return failed("busy");
        }
        busy = true;
        try {
            if (garden == null) {
                garden = new GrowthWorld(real);
                gardener = BreakingHarvester.create(garden);
            }
            Result result = live(real, seed, soil, soilMeta, below, belowMeta, biome);
            // Some trees only grow in a warm and wet land.
            return biome == null && "still".equals(result.problem())
                ? live(real, seed, soil, soilMeta, below, belowMeta, BiomeGenBase.jungle)
                : result;
        } catch (Throwable error) {
            garden = null;
            StackTraceElement[] trace = error.getStackTrace();
            return failed(
                "error " + error.getClass()
                    .getSimpleName() + (trace.length == 0 ? "" : " " + trace[0]));
        } finally {
            if (garden != null) {
                garden.end();
            }
            busy = false;
        }
    }

    private static Result live(World real, ItemStack seed, Block soil, int soilMeta, Block below, int belowMeta,
        BiomeGenBase biome) {
        garden.clear(real, soil, soilMeta, biome);
        if (below != null) {
            garden.lay(below, belowMeta);
        }
        if (!plant(seed, 0, 0)) {
            Result crop = ForeignPlants.crop(garden, seed, GrowthWorld.GROUND + 1);
            return crop == null ? failed("soil") : crop;
        }
        Result result = raise();
        // Large trees only grow from a full square of saplings.
        for (int side = 2; side <= 4 && "still".equals(result.problem()); side++) {
            for (int i = 0; i < side * side; i++) {
                int x = i % side;
                int z = i / side;
                if ((x == side - 1 || z == side - 1) && !plant(seed, x, z)) {
                    return result;
                }
            }
            result = raise();
        }
        return result;
    }

    static Result failed(String problem) {
        return new Result(Collections.<ItemStack>emptyList(), 0, 0, problem);
    }

    private static boolean plant(ItemStack seed, int x, int z) {
        int above = GrowthWorld.GROUND + 1;
        Item item = seed.getItem();
        ItemStack hand = seed.copy();
        hand.stackSize = 1;
        gardener.setSimulationTool(hand);
        gardener.setPosition(x + 0.5D, above + 1.0D, z + 2.5D);
        // By hand first: mods keep the kind of their saplings in the item and put it into the block here.
        try {
            item.onItemUse(
                gardener.inventory.getCurrentItem(),
                gardener,
                garden,
                x,
                GrowthWorld.GROUND,
                z,
                1,
                0.5F,
                1.0F,
                0.5F);
        } catch (RuntimeException ignored) {
            // The other ways follow.
        } finally {
            gardener.reset();
        }
        if (isPlant(garden.getBlock(x, above, z))) {
            return true;
        }
        if (ForeignPlants.plantTree(garden, seed, gardener.getGameProfile(), x, above, z)) {
            return true;
        }
        Block block = null;
        int meta = 0;
        if (item instanceof IPlantable) {
            block = ((IPlantable) item).getPlant(garden, x, above, z);
            meta = ((IPlantable) item).getPlantMetadata(garden, x, above, z);
        } else if (item instanceof ItemBlock) {
            block = Block.getBlockFromItem(item);
            meta = item.getMetadata(seed.getItemDamage());
        }
        if (!isPlant(block) || !block.canPlaceBlockAt(garden, x, above, z)) {
            return false;
        }
        garden.setBlock(x, above, z, block, meta, 3);
        return block.canBlockStay(garden, x, above, z);
    }

    private static boolean isPlant(Block block) {
        return block != null && block != Blocks.air
        // Farmland and wet foam change by themselves too; only real plants may be multiplied.
            && (block instanceof IPlantable || block instanceof IGrowable)
            && !(block instanceof BlockGrass);
    }

    private static Result raise() {
        Random random = garden.rand;
        long start = System.nanoTime();
        long seen = garden.changes();
        int last = 0;
        int ticks = 0;
        PlantLook look = new PlantLook();
        look.add(garden.plants());
        while (ticks < MOST_TICKS && ticks - last < QUIET_TICKS) {
            ticks++;
            List<GrowthWorld.Cell> standing = garden.plants();
            if (standing.size() > 64) {
                // A tree: only its sapling had to tick.
                break;
            }
            for (GrowthWorld.Cell cell : standing) {
                if (cell.block.getTickRandomly()) {
                    cell.block.updateTick(garden, cell.x, cell.y, cell.z, random);
                }
            }
            if (garden.changes() != seen) {
                seen = garden.changes();
                last = ticks;
                look.add(garden.plants());
            }
            if (System.nanoTime() - start > MOST_NANOS) {
                return failed("slow");
            }
        }
        if (last == 0) {
            return failed("still");
        }
        List<GrowthWorld.Cell> grown = garden.plants();
        if (onlySaplings(grown)) {
            // It counted towards growing, but no tree came of it.
            return failed("still");
        }
        List<ItemStack> tapped = new ArrayList<ItemStack>();
        for (GrowthWorld.Cell cell : grown) {
            ForeignPlants.tap(garden, cell.block, cell.x, cell.y, cell.z, cell.meta, tapped);
            cell.block.dropBlockAsItem(garden, cell.x, cell.y, cell.z, cell.meta, 0);
        }
        List<ItemStack> drops = new ArrayList<ItemStack>();
        for (ItemStack drop : garden.drops()) {
            if (drop != null && drop.getItem() != null && drop.stackSize > 0) {
                add(drops, drop);
            }
        }
        for (ItemStack drop : tapped) {
            add(drops, drop);
        }
        return drops.isEmpty() ? failed("nothing") : new Result(drops, last, grown.size(), null).seen(look.done());
    }

    private static boolean onlySaplings(List<GrowthWorld.Cell> grown) {
        for (GrowthWorld.Cell cell : grown) {
            if (!(cell.block instanceof BlockSapling)) {
                return false;
            }
        }
        return true;
    }

    private static void add(List<ItemStack> drops, ItemStack drop) {
        for (ItemStack there : drops) {
            if (there.isItemEqual(drop) && ItemStack.areItemStackTagsEqual(there, drop)) {
                there.stackSize += drop.stackSize;
                return;
            }
        }
        drops.add(drop.copy());
    }

    /** One line for a check of a whole pack: what comes of this seed on each usual soil. */
    public static String describe(World real, ItemStack seed) {
        StringBuilder text = new StringBuilder();
        Block[] soils = { Blocks.farmland, Blocks.grass, Blocks.sand, Blocks.soul_sand, Blocks.end_stone };
        for (Block soil : soils) {
            long start = System.nanoTime();
            Result result = grow(real, seed, soil, soil == Blocks.farmland ? 7 : 0, null);
            long micros = (System.nanoTime() - start) / 1000L;
            if (!result.grew()) {
                if (!"soil".equals(result.problem())) {
                    text.append(soil.getUnlocalizedName())
                        .append(": ")
                        .append(result.problem())
                        .append("; ");
                }
                continue;
            }
            text.append(soil.getUnlocalizedName())
                .append(" OK ")
                .append(result.randomTicks())
                .append("t ")
                .append(result.blocks())
                .append("b ")
                .append(micros)
                .append("us [");
            for (ItemStack drop : result.drops()) {
                text.append(drop.stackSize)
                    .append("x ")
                    .append(drop.getDisplayName())
                    .append(", ");
            }
            return text.append("]")
                .toString();
        }
        return text.toString();
    }
}
