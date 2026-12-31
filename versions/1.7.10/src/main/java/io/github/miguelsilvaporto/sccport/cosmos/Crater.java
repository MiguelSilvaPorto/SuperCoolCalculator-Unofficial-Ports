/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Meteorite crater adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), cosmos/Crater.java.
 * 1.21 blocks (blackstone, basalt, magma, coarse dirt...) fall back to the closest 1.7.10 block;
 * see docs/research/sky-events.md §9.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockOre;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.registry.GameRegistry;

/** Pure-ish crater rules over a 1.7.10 world; never loads a chunk. */
public final class Crater {

    static String lastReason = "";

    private Crater() {}

    public static int depth(int radius, double distance) {
        return Math.max(1, (int) Math.round((radius + 0.5D - distance) * 0.9D));
    }

    private static boolean no(String reason) {
        lastReason = reason;
        return false;
    }

    /** Nearest loaded chunk test; 1.7.10 chunkExists never creates one. */
    public static boolean chunkLoaded(World world, int x, int z) {
        if (world == null) {
            return false;
        }
        if (!world.blockExists(x, 0, z)) {
            return false;
        }
        try {
            return world.getChunkProvider()
                .chunkExists(x >> 4, z >> 4);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean soft(World world, int x, int y, int z) {
        if (world == null || y < 0 || y > 255 || !chunkLoaded(world, x, z)) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        return soft(world, x, y, z, block, world.getBlockMetadata(x, y, z));
    }

    public static boolean soft(World world, int x, int y, int z, Block block, int meta) {
        if (block == null || block == Blocks.air) {
            return true;
        }
        if (isFluid(block)) {
            return false;
        }
        if (isPlant(block)) {
            return true;
        }
        try {
            return block.isReplaceable(world, x, y, z);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isFluid(Block block) {
        return block != null && block.getMaterial() != null
            && block.getMaterial()
                .isLiquid();
    }

    private static boolean isPlant(Block block) {
        return block == Blocks.tallgrass || block == Blocks.yellow_flower
            || block == Blocks.red_flower
            || block == Blocks.deadbush
            || block == Blocks.sapling
            || block == Blocks.vine
            || block == Blocks.waterlily
            || block == Blocks.double_plant
            || block == Blocks.brown_mushroom
            || block == Blocks.red_mushroom
            || block == Blocks.wheat
            || block == Blocks.carrots
            || block == Blocks.potatoes
            || block == Blocks.snow_layer
            || block == Blocks.fire;
    }

    /** Natural terrain the original allows the crater to replace (tag scc:meteor_replaceable). */
    public static boolean natural(World world, int x, int y, int z) {
        if (world == null || y < 0 || y > 255 || !chunkLoaded(world, x, z)) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        if (soft(world, x, y, z, block, meta)) {
            return true;
        }
        if (isFluid(block)) {
            return false;
        }
        return replaceable(block, meta);
    }

    /** Tag scc:meteor_replaceable for 1.7.10, including GTNH ore blocks by material/name. */
    public static boolean replaceable(Block block, int meta) {
        if (block == null) {
            return false;
        }
        if (block == Blocks.dirt || block == Blocks.grass
            || block == Blocks.mycelium
            || block == Blocks.stone
            || block == Blocks.sand
            || block == Blocks.gravel
            || block == Blocks.clay
            || block == Blocks.sandstone
            || block == Blocks.hardened_clay
            || block == Blocks.stained_hardened_clay
            || block == Blocks.snow
            || block == Blocks.snow_layer
            || block == Blocks.netherrack
            || block == Blocks.end_stone
            || block == Blocks.soul_sand
            || block == Blocks.nether_brick) {
            return true;
        }
        if (block == Blocks.coal_ore || block == Blocks.iron_ore
            || block == Blocks.gold_ore
            || block == Blocks.diamond_ore
            || block == Blocks.emerald_ore
            || block == Blocks.lapis_ore
            || block == Blocks.redstone_ore
            || block == Blocks.lit_redstone_ore
            || block == Blocks.quartz_ore) {
            return true;
        }
        if (block instanceof BlockOre) {
            return true;
        }
        // GT5U ore blocks use their own class; recognize them by the material/ore name.
        String name = block.getClass()
            .getName()
            .toLowerCase(java.util.Locale.ROOT);
        if (name.contains("ore") && (name.contains("gregtech") || name.contains("gt.blockores"))) {
            return true;
        }
        String unlocalized = block.getUnlocalizedName();
        return unlocalized != null && unlocalized.toLowerCase(java.util.Locale.ROOT)
            .contains("ore");
    }

    public static boolean fits(World world, int gx, int gy, int gz, int radius) {
        if (world == null || gy <= 0 || gy > 255) {
            return no("no ground");
        }
        if (!chunkLoaded(world, gx, gz)) {
            return no("not loaded");
        }
        if (!world.canBlockSeeTheSky(gx, gy + 1, gz)) {
            return no("no sky");
        }
        int reach = radius + 2;
        if (!areaLoaded(world, gx, gz, reach + 8)) {
            return no("not loaded");
        }
        int maxDepth = depth(radius, 0.0D);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double distance = Math.sqrt(dx * dx + dz * dz);
                if (distance > radius + 1.5D) {
                    continue;
                }
                for (int dy = -maxDepth - 1; dy <= 3; dy++) {
                    int x = gx + dx;
                    int y = gy + dy;
                    int z = gz + dz;
                    if (y < 0 || y > 255) {
                        return no("no room");
                    }
                    Block block = world.getBlock(x, y, z);
                    if (isFluid(block)) {
                        return no("fluid");
                    }
                    if (world.getTileEntity(x, y, z) != null) {
                        return no("block entity");
                    }
                    int meta = world.getBlockMetadata(x, y, z);
                    if (dy > 0) {
                        if (!soft(world, x, y, z, block, meta)) {
                            return no("blocked above: " + block + " at " + x + "," + y + "," + z);
                        }
                    } else if (!natural(world, x, y, z)) {
                        return no("not natural: " + block + " at " + x + "," + y + "," + z);
                    }
                }
            }
        }
        int scan = reach + 8;
        for (int cx = gx - scan >> 4; cx <= gx + scan >> 4; cx++) {
            for (int cz = gz - scan >> 4; cz <= gz + scan >> 4; cz++) {
                if (!chunkLoaded(world, cx << 4, cz << 4)) {
                    return no("chunk missing");
                }
                net.minecraft.world.chunk.Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
                if (chunk == null) {
                    return no("chunk missing");
                }
                for (Object object : chunk.chunkTileEntityMap.values()) {
                    if (!(object instanceof TileEntity)) {
                        continue;
                    }
                    TileEntity tile = (TileEntity) object;
                    if (Math.abs(tile.xCoord - gx) <= scan && Math.abs(tile.zCoord - gz) <= scan
                        && Math.abs(tile.yCoord - gy) <= 10) {
                        return no("base nearby");
                    }
                }
            }
        }
        return true;
    }

    private static boolean areaLoaded(World world, int x, int z, int radius) {
        for (int dx = -radius; dx <= radius; dx += 16) {
            for (int dz = -radius; dz <= radius; dz += 16) {
                if (!chunkLoaded(world, x + dx, z + dz)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Ring and debris block choices: optional GTNH blocks first, vanilla 1.7.10 fallbacks. */
    public static final class Blocks1_7 {

        public static Block magma(World world) {
            Block b = optional("etfuturum", "magma_block");
            return b != null ? b : net.minecraft.init.Blocks.netherrack;
        }

        public static int magmaMeta(World world) {
            return 0;
        }

        public static Block blackstone(World world) {
            Block b = optional("etfuturum", "blackstone");
            return b != null ? b : net.minecraft.init.Blocks.obsidian;
        }

        public static Block basalt(World world) {
            Block b = optional("etfuturum", "basalt");
            return b != null ? b : net.minecraft.init.Blocks.stone;
        }

        public static int basaltMeta(World world) {
            Block b = optional("etfuturum", "basalt");
            return b == null ? 0 : 0;
        }

        public static Block smoothBasalt(World world) {
            Block b = optional("etfuturum", "smooth_basalt");
            return b != null ? b : net.minecraft.init.Blocks.stone;
        }

        public static Block coarseDirt(World world) {
            Block b = optional("etfuturum", "coarse_dirt");
            return b != null ? b : net.minecraft.init.Blocks.dirt;
        }

        public static int coarseDirtMeta(World world) {
            Block b = optional("etfuturum", "coarse_dirt");
            return b != null ? 0 : 0;
        }

        public static Block rootedDirt(World world) {
            Block b = optional("etfuturum", "rooted_dirt");
            return b != null ? b : net.minecraft.init.Blocks.dirt;
        }

        public static Block blackstoneSlab(World world) {
            Block b = optional("etfuturum", "blackstone_slab");
            return b != null ? b : net.minecraft.init.Blocks.stone_slab;
        }

        public static int blackstoneSlabMeta(World world) {
            Block b = optional("etfuturum", "blackstone_slab");
            return b != null ? 0 : 0;
        }

        private static Block optional(String modid, String name) {
            try {
                return GameRegistry.findBlock(modid, name);
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    private static void set(World world, int x, int y, int z, Block block, int meta) {
        if (block != null) {
            world.setBlock(x, y, z, block, meta, 3);
        }
    }

    private static Block lining(World world, Random random, double distance) {
        if (distance < 0.4D) {
            return Blocks1_7.magma(world);
        }
        if (distance < 0.7D && random.nextFloat() < 0.45F) {
            return Blocks1_7.magma(world);
        }
        float pick = random.nextFloat();
        if (pick < 0.55F) {
            return Blocks1_7.blackstone(world);
        }
        return pick < 0.9F ? Blocks1_7.basalt(world) : Blocks1_7.smoothBasalt(world);
    }

    private static int liningMeta(World world, double distance, Random random, Block block) {
        if (block == Blocks1_7.magma(world) || block == net.minecraft.init.Blocks.netherrack) {
            return 0;
        }
        if (block == Blocks1_7.blackstone(world) || block == net.minecraft.init.Blocks.obsidian) {
            return 0;
        }
        return 0;
    }

    private static Block rim(World world, Random random) {
        return random.nextFloat() < 0.65F ? Blocks1_7.blackstone(world) : Blocks1_7.basalt(world);
    }

    private static Block scorched(World world, Random random) {
        return random.nextFloat() < 0.7F ? Blocks1_7.coarseDirt(world) : Blocks1_7.rootedDirt(world);
    }

    public static int[] dig(World world, int gx, int gy, int gz, int radius, Random random) {
        int reach = radius + 2;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double distance = Math.sqrt(dx * dx + dz * dz);
                if (distance > radius + 0.3D) {
                    continue;
                }
                int d = depth(radius, distance);
                for (int dy = -d + 1; dy <= 3; dy++) {
                    int x = gx + dx;
                    int y = gy + dy;
                    int z = gz + dz;
                    if (y >= 0 && y < 256 && natural(world, x, y, z)) {
                        set(world, x, y, z, Blocks.air, 0);
                    }
                }
                int by = gy - d;
                int bx = gx + dx;
                int bz = gz + dz;
                if (by >= 0 && natural(world, bx, by, bz)) {
                    Block block = lining(world, random, distance / radius);
                    set(world, bx, by, bz, block, liningMeta(world, distance / radius, random, block));
                }
            }
        }
        for (int dx = -radius - 1; dx <= radius + 1; dx++) {
            for (int dz = -radius - 1; dz <= radius + 1; dz++) {
                double distance = Math.sqrt(dx * dx + dz * dz);
                if (distance > radius + 1.3D) {
                    continue;
                }
                for (int dy = -depth(radius, 0.0D); dy <= 0; dy++) {
                    int x = gx + dx;
                    int y = gy + dy;
                    int z = gz + dz;
                    if (y < 0 || y >= 256) {
                        continue;
                    }
                    Block block = world.getBlock(x, y, z);
                    if (block != Blocks.air && replaceable(block, world.getBlockMetadata(x, y, z))
                        && !isMagmaBlock(world, block)
                        && !isBlackstone(world, block)
                        && !isBasalt(world, block)
                        && exposedInside(world, x, y, z, gx, gy, gz, radius)) {
                        set(world, x, y, z, rim(world, random), 0);
                    }
                }
            }
        }
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double distance = Math.sqrt(dx * dx + dz * dz);
                if (distance <= radius + 0.3D || distance > radius + 1.8D) {
                    continue;
                }
                int[] surface = surface(world, gx + dx, gy, gz + dz);
                if (surface == null) {
                    continue;
                }
                int sx = surface[0];
                int sy = surface[1];
                int sz = surface[2];
                boolean inner = distance < radius + 1.3D;
                if ((inner || random.nextFloat() < 0.65F)
                    && replaceable(world.getBlock(sx, sy, sz), world.getBlockMetadata(sx, sy, sz))) {
                    clearAbove(world, sx, sy, sz);
                    if (inner) {
                        set(world, sx, sy, sz, rim(world, random), 0);
                    } else {
                        set(world, sx, sy, sz, scorched(world, random), 0);
                    }
                }
                if (distance >= radius + 0.6D && distance < radius + 1.2D
                    && random.nextFloat() < 0.22F
                    && soft(world, sx, sy + 1, sz)) {
                    set(world, sx, sy + 1, sz, Blocks1_7.blackstoneSlab(world), Blocks1_7.blackstoneSlabMeta(world));
                }
            }
        }
        for (int i = 0; i < 4; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0D;
            double distance = radius + 2.5D + random.nextDouble() * 3.0D;
            int[] surface = surface(
                world,
                gx + (int) Math.round(Math.cos(angle) * distance),
                gy,
                gz + (int) Math.round(Math.sin(angle) * distance));
            if (surface == null) {
                continue;
            }
            int sx = surface[0];
            int sy = surface[1];
            int sz = surface[2];
            if (replaceable(world.getBlock(sx, sy, sz), world.getBlockMetadata(sx, sy, sz))) {
                clearAbove(world, sx, sy, sz);
                set(world, sx, sy, sz, Blocks1_7.coarseDirt(world), Blocks1_7.coarseDirtMeta(world));
                if (random.nextFloat() < 0.4F && soft(world, sx, sy + 1, sz)) {
                    set(world, sx, sy + 1, sz, Blocks1_7.blackstoneSlab(world), Blocks1_7.blackstoneSlabMeta(world));
                }
            }
        }
        int d = depth(radius, 0.0D);
        int magmaY = gy - d;
        int meteorY = magmaY + 1;
        if (magmaY >= 0 && magmaY < 256) {
            set(world, gx, magmaY, gz, Blocks1_7.magma(world), Blocks1_7.magmaMeta(world));
        }
        if (meteorY >= 0 && meteorY < 256) {
            set(world, gx, meteorY, gz, CosmosContent.METEORITE, 1);
        }
        return new int[] { gx, meteorY, gz };
    }

    private static boolean isMagmaBlock(World world, Block block) {
        return block == Blocks1_7.magma(world) || block == Blocks.netherrack;
    }

    private static boolean isBlackstone(World world, Block block) {
        return block == Blocks1_7.blackstone(world) || block == Blocks.obsidian;
    }

    private static boolean isBasalt(World world, Block block) {
        return block == Blocks1_7.basalt(world) || block == Blocks1_7.smoothBasalt(world);
    }

    private static boolean exposedInside(World world, int x, int y, int z, int gx, int gy, int gz, int radius) {
        int[][] offsets = { { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { 1, 0, 0 }, { -1, 0, 0 } };
        for (int[] offset : offsets) {
            int nx = x + offset[0];
            int ny = y + offset[1];
            int nz = z + offset[2];
            int dx = nx - gx;
            int dz = nz - gz;
            if (Math.sqrt(dx * dx + dz * dz) <= radius + 0.3D && ny <= gy
                && ny >= 0
                && ny < 256
                && world.getBlock(nx, ny, nz) == Blocks.air) {
                return true;
            }
        }
        return false;
    }

    /** Scans 3 above to 3 below for the first solid non-fluid block without a tile entity. */
    private static int[] surface(World world, int x, int gy, int z) {
        int y = gy + 3;
        for (int i = 0; i < 7; i++) {
            if (y < 0 || y > 255) {
                return null;
            }
            Block block = world.getBlock(x, y, z);
            if (!soft(world, x, y, z, block, world.getBlockMetadata(x, y, z)) && !isFluid(block)) {
                return world.getTileEntity(x, y, z) == null ? new int[] { x, y, z } : null;
            }
            y--;
        }
        return null;
    }

    private static void clearAbove(World world, int x, int y, int z) {
        int ay = y + 1;
        if (ay < 256 && world.getBlock(x, ay, z) != Blocks.air && soft(world, x, ay, z)) {
            set(world, x, ay, z, Blocks.air, 0);
        }
    }

    public static void resetReason() {
        lastReason = "";
    }
}
