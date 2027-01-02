/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * Real harvests of one seed on one soil. Growing a plant takes up to some milliseconds, so the first harvests are kept
 * and drawn from at random; now and then one is replaced by a new one. The mean stays that of the real plant and a hall
 * full of these blocks costs next to nothing. Server thread only.
 */
public final class GrowthSamples {

    /** Grows one plant; the tests put their own in. */
    public interface Grower {

        GrowthSimulator.Result grow(World world, ItemStack seed, Ground ground);
    }

    /** A soil and the block under it, which is dirt when null. */
    static final class Ground {

        final Block soil;
        final int meta;
        final Block below;
        final int belowMeta;

        Ground(Block soil, int meta, Block below, int belowMeta) {
            this.soil = soil;
            this.meta = meta;
            this.below = below;
            this.belowMeta = belowMeta;
        }
    }

    static final int KEPT = 32;
    /** A plant that gives nothing so many times in a row never gives anything. */
    private static final int MOST_EMPTY = 12;
    private static final int RENEW_ONE_IN = 16;
    private static final int MOST_KINDS = 256;
    /** Plants grown in one tick for all blocks together. */
    static int livesPerTick = 2;
    /** A seed that did not grow is tried again after this time. */
    private static final long RETRY_TICKS = 1200L;

    private static final Grower REAL = new Grower() {

        @Override
        public GrowthSimulator.Result grow(World world, ItemStack seed, Ground ground) {
            return GrowthSimulator.grow(world, seed, ground.soil, ground.meta, ground.below, ground.belowMeta, null);
        }
    };

    private static final Map<String, GrowthSamples> KNOWN = new LinkedHashMap<String, GrowthSamples>(64, 0.75F, true) {

        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, GrowthSamples> eldest) {
            return size() > MOST_KINDS;
        }
    };
    private static final Random RANDOM = new Random();

    static Grower grower = REAL;
    private static long tick = Long.MIN_VALUE;
    private static int lives;

    private final ItemStack seed;
    private final ItemStack soil;
    private final List<List<ItemStack>> harvests = new ArrayList<List<ItemStack>>();
    private Ground ground;
    private int trying;
    private int empty;
    private String problem;
    private String worst = "soil";
    private long failedAt;
    private int version;
    private PlantLook look;

    private GrowthSamples(ItemStack seed, ItemStack soil) {
        this.seed = seed.copy();
        this.seed.stackSize = 1;
        this.soil = soil == null ? null : soil.copy();
    }

    public static void clear() {
        KNOWN.clear();
        lives = 0;
        tick = Long.MIN_VALUE;
    }

    /** The harvests of this seed; an empty soil means that the right one is looked for. */
    public static GrowthSamples of(ItemStack seed, ItemStack soil) {
        String key = keyOf(seed) + "|" + (soil == null ? "" : keyOf(soil));
        GrowthSamples known = KNOWN.get(key);
        if (known == null) {
            known = new GrowthSamples(seed, soil);
            KNOWN.put(key, known);
        }
        return known;
    }

    private static String keyOf(ItemStack stack) {
        return Item.getIdFromItem(stack.getItem()) + "@" + stack.getItemDamage() + "#" + stack.getTagCompound();
    }

    /** True once a plant came up; false while it is not known yet or when it does not grow. */
    public boolean ready(World world) {
        if (!harvests.isEmpty()) {
            return true;
        }
        long now = world == null ? 0L : world.getTotalWorldTime();
        if (problem != null) {
            if (now - failedAt < RETRY_TICKS && now >= failedAt) {
                return false;
            }
            problem = null;
            worst = "soil";
            trying = 0;
        }
        List<Ground> grounds = grounds(soil);
        while (trying < grounds.size()) {
            if (!mayGrow(now)) {
                return false;
            }
            Ground candidate = grounds.get(trying);
            GrowthSimulator.Result result = grower.grow(world, seed, candidate);
            if ("busy".equals(result.problem())) {
                return false;
            }
            if (result.grew()) {
                ground = candidate;
                look = result.look();
                while (empty-- > 0) {
                    keep(Collections.<ItemStack>emptyList());
                }
                keep(result.drops());
                return true;
            }
            if ("nothing".equals(result.problem()) && ++empty < MOST_EMPTY) {
                // Bad luck with its chances; it is planted again and the empty harvest counts.
                continue;
            }
            empty = 0;
            if (!"soil".equals(result.problem())) {
                worst = result.problem();
            }
            trying++;
        }
        problem = worst;
        failedAt = now;
        return false;
    }

    /** Null while it grows or is still looked at, otherwise a short word why it does not grow. */
    public String problem() {
        return problem;
    }

    /** What one harvest gives now, or null when it has to wait for the next tick. */
    public List<ItemStack> harvest(World world) {
        if (!ready(world)) {
            return null;
        }
        boolean fresh = harvests.size() < KEPT || RANDOM.nextInt(RENEW_ONE_IN) == 0;
        if (fresh && mayGrow(world == null ? 0L : world.getTotalWorldTime())) {
            GrowthSimulator.Result result = grower.grow(world, seed, ground);
            // A plant that gave nothing this time counts too, or the mean would be too good.
            if (result.grew() || "nothing".equals(result.problem())) {
                keep(result.drops());
                return copy(harvests.get(harvests.size() - 1));
            }
        }
        return copy(harvests.get(RANDOM.nextInt(harvests.size())));
    }

    private void keep(List<ItemStack> drops) {
        if (harvests.size() >= KEPT) {
            harvests.remove(0);
        }
        harvests.add(copy(drops));
        version++;
    }

    /** Changes with every newly grown plant. */
    public int version() {
        return version;
    }

    /** The pictures of the first plant, or null. */
    public PlantLook look() {
        return look;
    }

    /** The soil it grows on. */
    public Block ground() {
        return ground == null ? null : ground.soil;
    }

    /** Each kind once; the numbers are hundredths of an item per harvest. */
    public List<Yield> yields() {
        List<Yield> all = new ArrayList<Yield>();
        for (List<ItemStack> harvest : harvests) {
            for (ItemStack drop : harvest) {
                Yield found = null;
                for (Yield there : all) {
                    if (there.stack.isItemEqual(drop) && ItemStack.areItemStackTagsEqual(there.stack, drop)) {
                        found = there;
                        break;
                    }
                }
                if (found == null) {
                    found = new Yield(drop, 0L);
                    all.add(found);
                }
                found.hundredths += drop.stackSize * 100L;
            }
        }
        for (Yield each : all) {
            each.hundredths = Math.max(1L, each.hundredths / harvests.size());
        }
        Collections.sort(all);
        return all;
    }

    public static final class Yield implements Comparable<Yield> {

        private final ItemStack stack;
        private long hundredths;

        public Yield(ItemStack stack, long hundredths) {
            this.stack = stack.copy();
            this.stack.stackSize = 1;
            this.hundredths = hundredths;
        }

        public ItemStack stack() {
            return stack;
        }

        public long hundredths() {
            return hundredths;
        }

        @Override
        public int compareTo(Yield other) {
            return Long.compare(other.hundredths, hundredths);
        }
    }

    private static List<ItemStack> copy(List<ItemStack> stacks) {
        List<ItemStack> out = new ArrayList<ItemStack>(stacks.size());
        for (ItemStack stack : stacks) {
            out.add(stack.copy());
        }
        return out;
    }

    private static boolean mayGrow(long now) {
        if (now != tick) {
            tick = now;
            lives = 0;
        }
        return lives++ < livesPerTick;
    }

    private static List<Ground> grounds(ItemStack soil) {
        List<Ground> out = new ArrayList<Ground>();
        if (soil == null) {
            out.add(new Ground(Blocks.farmland, 7, null, 0));
            for (Block block : new Block[] { Blocks.grass, Blocks.sand, Blocks.soul_sand, Blocks.end_stone }) {
                out.add(new Ground(block, 0, null, 0));
            }
            return out;
        }
        Block block = soil.getItem() instanceof ItemBlock ? Block.getBlockFromItem(soil.getItem()) : null;
        if (block == null || block == Blocks.air) {
            return out;
        }
        int meta = soil.getItem()
            .getMetadata(soil.getItemDamage());
        if (block == Blocks.dirt || block == Blocks.grass) {
            // A hoe would be used on it in the world.
            out.add(new Ground(Blocks.farmland, 7, null, 0));
        }
        out.add(new Ground(block, meta, null, 0));
        // Crops that want an ore or a metal block want it under their soil.
        out.add(new Ground(Blocks.farmland, 7, block, meta));
        return out;
    }
}
