/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Runs the real 1.7.10 block harvest path on a single-block fake world to collect drops.
 */
package io.github.miguelsilvaporto.sccport.breaking;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Safe single-block drop simulation for the Breaking Calculator. */
public final class BreakingDropSimulator {

    private static final ThreadLocal<BreakingDropWorld> WORLD = new ThreadLocal<BreakingDropWorld>();
    private static final ThreadLocal<BreakingHarvester> HARVESTER = new ThreadLocal<BreakingHarvester>();

    private BreakingDropSimulator() {}

    public static final class Result {

        private final List<ItemStack> drops;
        private final boolean refused;
        private final String reason;
        private final String detail;
        private final float hardness;
        private final BreakingHarvester player;

        private Result(List<ItemStack> drops, boolean refused, String reason, String detail, float hardness,
            BreakingHarvester player) {
            this.drops = drops == null ? Collections.<ItemStack>emptyList() : drops;
            this.refused = refused;
            this.reason = reason == null ? "" : reason;
            this.detail = detail;
            this.hardness = hardness;
            this.player = player;
        }

        public List<ItemStack> drops() {
            return drops;
        }

        public boolean refused() {
            return refused;
        }

        /** Exact refusal key: tile_entity, item_nbt, world_query, exception, nodrops, noblock. */
        public String reason() {
            return reason;
        }

        public String detail() {
            return detail;
        }

        public float hardness() {
            return hardness;
        }

        public BreakingHarvester player() {
            return player;
        }
    }

    /** The harvest world of the last call on this thread, used by IC2/Stellar tool wear. */
    public static World currentWorld() {
        return WORLD.get();
    }

    public static Result simulate(World realWorld, ItemKey key, ItemStack tool) {
        if (key == null || key.getItem() == null) {
            return refused("noblock", null, tool);
        }
        NBTTagCompound tag = key.getTag();
        if (tag != null && !tag.hasNoTags()) {
            return refused("item_nbt", null, tool);
        }
        Block block;
        try {
            block = Block.getBlockFromItem(key.getItem());
        } catch (Throwable error) {
            block = null;
        }
        if (block == null || block == Blocks.air) {
            return refused("noblock", null, tool);
        }
        return simulate(realWorld, block, key.getDamage(), tool);
    }

    public static Result simulate(World realWorld, Block block, int metadata, ItemStack tool) {
        if (block == null || block == Blocks.air) {
            return refused("noblock", null, tool);
        }
        if (block.hasTileEntity(metadata) || block instanceof ITileEntityProvider) {
            return refused("tile_entity", null, tool);
        }
        BreakingDropWorld world = WORLD.get();
        if (world == null) {
            try {
                world = new BreakingDropWorld(realWorld);
            } catch (Throwable error) {
                return refused("exception", describe(error), tool);
            }
            WORLD.set(world);
        }
        BreakingHarvester player = HARVESTER.get();
        if (player == null || player.worldObj != world) {
            try {
                player = BreakingHarvester.create(world);
            } catch (Throwable error) {
                return refused("exception", describe(error), tool);
            }
            HARVESTER.set(player);
        }
        try {
            world.prepare(realWorld, block, metadata);
            player.setSimulationTool(tool);
            player.setPosition(0.5D, BreakingDropWorld.ORIGIN_Y + 1.0D, 0.5D);
            float hardness = block.getBlockHardness(world, 0, BreakingDropWorld.ORIGIN_Y, 0);
            if (world.unsafe()) {
                return finishRefused(world, player, tool, hardness);
            }
            if (hardness < 0.0F) {
                world.finish();
                return new Result(Collections.<ItemStack>emptyList(), true, "nodrops", null, hardness, player);
            }
            boolean harvest;
            try {
                harvest = block.canHarvestBlock(player, metadata);
            } catch (Throwable error) {
                if (!isForgeHooksInitializationFailure(error)) {
                    throw error;
                }
                harvest = fallbackCanHarvest(block, metadata, player.inventory.getCurrentItem());
            }
            if (world.unsafe()) {
                return finishRefused(world, player, tool, hardness);
            }
            if (!harvest) {
                world.finish();
                return new Result(Collections.<ItemStack>emptyList(), true, "nodrops", null, hardness, player);
            }
            block.harvestBlock(world, player, 0, BreakingDropWorld.ORIGIN_Y, 0, metadata);
            if (world.unsafe()) {
                return finishRefused(world, player, tool, hardness);
            }
            List<ItemStack> drops = normalize(world.captured());
            world.finish();
            return new Result(drops, false, "", null, hardness, player);
        } catch (Throwable error) {
            if (world.unsafe()) {
                return finishRefused(world, player, tool, -1.0F);
            }
            world.finish();
            return new Result(Collections.<ItemStack>emptyList(), true, "exception", describe(error), -1.0F, player);
        }
    }

    private static Result finishRefused(BreakingDropWorld world, BreakingHarvester player, ItemStack tool,
        float hardness) {
        String reason = world.unsafeReason();
        String detail = world.unsafeDetail();
        world.finish();
        return new Result(Collections.<ItemStack>emptyList(), true, reason, detail, hardness, player);
    }

    /**
     * Headless unit-test JVMs cannot initialize ForgeHooks (its static block rewrites vanilla
     * harvest levels using Blocks/Items that require Minecraft Bootstrap). In a real game the
     * normal hook is always used; the fallback mirrors ForgeHooks.canHarvestBlock exactly.
     */
    private static boolean isForgeHooksInitializationFailure(Throwable error) {
        if (!(error instanceof ExceptionInInitializerError || error instanceof NoClassDefFoundError)) {
            return false;
        }
        Throwable current = error;
        while (current != null) {
            if (String.valueOf(current.getMessage())
                .contains("net.minecraftforge.common.ForgeHooks")) {
                return true;
            }
            StackTraceElement[] trace = current.getStackTrace();
            for (int i = 0; i < trace.length; i++) {
                if ("net.minecraftforge.common.ForgeHooks".equals(trace[i].getClassName())) {
                    return true;
                }
            }
            if (current.getCause() == current) {
                break;
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean fallbackCanHarvest(Block block, int metadata, ItemStack tool) {
        if (block.getMaterial()
            .isToolNotRequired()) {
            return true;
        }
        String harvestTool = block.getHarvestTool(metadata);
        if (tool == null || tool.getItem() == null || harvestTool == null) {
            return tool != null && tool.getItem() != null
                && tool.getItem()
                    .canHarvestBlock(block, tool);
        }
        int level = tool.getItem()
            .getHarvestLevel(tool, harvestTool);
        if (level < 0) {
            return tool.getItem()
                .canHarvestBlock(block, tool);
        }
        return level >= block.getHarvestLevel(metadata);
    }

    private static String describe(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        StackTraceElement[] trace = root.getStackTrace();
        return error.getClass()
            .getSimpleName()
            + (root == error ? ""
                : " <- " + root.getClass()
                    .getSimpleName())
            + (trace.length == 0 ? "" : " @ " + trace[0].getClassName() + "." + trace[0].getMethodName());
    }

    private static Result refused(String reason, String detail, ItemStack tool) {
        return new Result(Collections.<ItemStack>emptyList(), true, reason, detail, -1.0F, null);
    }

    private static List<ItemStack> normalize(List<ItemStack> captured) {
        if (captured == null || captured.isEmpty()) {
            return Collections.emptyList();
        }
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (ItemStack stack : captured) {
            if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                continue;
            }
            int max = stack.getMaxStackSize();
            if (max <= 0) {
                max = 64;
            }
            int remaining = stack.stackSize;
            while (remaining > 0) {
                ItemStack part = stack.copy();
                part.stackSize = Math.min(max, remaining);
                out.add(part);
                remaining -= part.stackSize;
            }
        }
        return out;
    }
}
