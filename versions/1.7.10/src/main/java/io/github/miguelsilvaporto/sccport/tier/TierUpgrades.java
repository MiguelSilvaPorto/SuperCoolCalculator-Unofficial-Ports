package io.github.miguelsilvaporto.sccport.tier;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;

/**
 * Rules and placed-block replacement for tier upgrades. Adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), {@code de/scc/calculator/network/TierUpgrades.java} and
 * {@code TierUpgradeItem.java}. The original looks the tier and block family up in
 * {@code SccRegistry}; the 1.7.10 port asks the block through {@link Upgradable} and copies the
 * tile entity NBT so that every setting, filter and pattern survives the swap.
 */
public final class TierUpgrades {

    public enum Result {
        OK,
        WRONG_BLOCK,
        ABOVE,
        ALREADY,
        WRONG_TIER,
        NEED_MORE,
        FAILED
    }

    private TierUpgrades() {}

    /** How the player sees a tier name; the key lives in the language files. */
    public static String tierName(SccTier tier) {
        return tier == null ? "" : StatCollector.translateToLocal("scc.tier." + tier.id());
    }

    public static IChatComponent tierComponent(SccTier tier) {
        return new ChatComponentTranslation("scc.tier." + tier.id());
    }

    /**
     * Item map for raising a block from {@code from} to {@code to}; {@code multiplier} is the
     * number of placed blocks in the multiblock (1 for ordinary blocks, 9/25 for the Big/Huge
     * Calculation Crafter in the original). Basic-to-higher shortcuts replace the chain with one
     * item, exactly as {@code TierUpgrades.stones} does for the original's {@code direct} map.
     */
    public static Map<Item, Integer> stones(SccTier from, SccTier to, int multiplier) {
        if (from == null || to == null || to.ordinal() <= from.ordinal() || multiplier <= 0) {
            return Collections.emptyMap();
        }
        Map<Item, Integer> result = new LinkedHashMap<Item, Integer>();
        Item direct = directStone(from, to);
        if (direct != null) {
            result.put(direct, multiplier);
            return result;
        }
        for (SccTier tier = from; tier.ordinal() < to.ordinal(); tier = tier.next()) {
            Item step = stepStone(tier);
            if (step == null) {
                continue;
            }
            Integer previous = result.get(step);
            result.put(step, (previous == null ? 0 : previous) + multiplier);
        }
        return result;
    }

    public static Item stepStone(SccTier from) {
        if (from == SccTier.BASIC) {
            return TierItems.UPGRADE_BASIC_TO_RED_DWARF;
        }
        if (from == SccTier.RED_DWARF) {
            return TierItems.UPGRADE_RED_DWARF_TO_YELLOW_STAR;
        }
        if (from == SccTier.YELLOW_STAR) {
            return TierItems.UPGRADE_YELLOW_STAR_TO_BLUE_GIANT;
        }
        if (from == SccTier.BLUE_GIANT) {
            return TierItems.UPGRADE_BLUE_GIANT_TO_NEUTRON_STAR;
        }
        if (from == SccTier.NEUTRON_STAR) {
            return TierItems.UPGRADE_NEUTRON_STAR_TO_SINGULARITY;
        }
        return null;
    }

    public static Item directStone(SccTier from, SccTier to) {
        if (from != SccTier.BASIC || to == null) {
            return null;
        }
        switch (to) {
            case YELLOW_STAR:
                return TierItems.UPGRADE_BASIC_TO_YELLOW_STAR;
            case BLUE_GIANT:
                return TierItems.UPGRADE_BASIC_TO_BLUE_GIANT;
            case NEUTRON_STAR:
                return TierItems.UPGRADE_BASIC_TO_NEUTRON_STAR;
            case SINGULARITY:
                return TierItems.UPGRADE_BASIC_TO_SINGULARITY;
            default:
                return null;
        }
    }

    /**
     * Pure rule check, usable without a world. {@code held} is the size of the stack in hand and
     * {@code creative} bypasses the {@link Upgradable#upgradeCost()} check like the original.
     */
    public static Result check(Block clicked, SccTier from, SccTier to, int held, boolean creative) {
        if (!(clicked instanceof Upgradable)) {
            return Result.WRONG_BLOCK;
        }
        Upgradable upgradable = (Upgradable) clicked;
        if (from == null || to == null || upgradable.upgradedBlock(to) == null) {
            return Result.WRONG_BLOCK;
        }
        SccTier actual = upgradable.tier();
        if (actual == null) {
            return Result.ABOVE;
        }
        if (actual == to) {
            return Result.ALREADY;
        }
        if (actual != from) {
            return Result.WRONG_TIER;
        }
        int cost = upgradable.upgradeCost();
        if (cost > 1 && !creative && held < cost) {
            return Result.NEED_MORE;
        }
        return Result.OK;
    }

    /**
     * Right-click handler for a tier stone. Keeps the original's return values: a block of another
     * family returns {@code false} (so the click is not consumed and the block may still use the
     * item), while a refusal on an SCC-family block returns {@code true} to prevent placing or
     * using the item on it.
     */
    public static boolean useOn(TierUpgradeItem item, ItemStack stack, EntityPlayer player, World world, int x, int y,
        int z) {
        if (item == null || stack == null || player == null || world == null) {
            return false;
        }
        Block clicked = world.getBlock(x, y, z);
        boolean creative = player.capabilities.isCreativeMode;
        Result result = check(clicked, item.from(), item.to(), stack.stackSize, creative);
        if (result == Result.WRONG_BLOCK) {
            send(player, "scc.msg.upgrade.wrongblock");
            return false;
        }
        if (result == Result.ABOVE) {
            send(player, "scc.msg.upgrade.above");
            return true;
        }
        if (result == Result.ALREADY) {
            send(player, "scc.msg.upgrade.already");
            return true;
        }
        if (result == Result.WRONG_TIER) {
            SccTier actual = clicked instanceof Upgradable ? ((Upgradable) clicked).tier() : null;
            send(player, "scc.msg.upgrade.wrongtier", tierComponent(item.from()), tierComponent(actual));
            return true;
        }
        if (result == Result.NEED_MORE) {
            send(player, "scc.msg.upgrade.needmany", ((Upgradable) clicked).upgradeCost());
            return true;
        }
        if (world.isRemote) {
            return true;
        }
        if (!SccSecurity.checkNear(player, world, x, y, z, SccSecurity.Right.BUILD)) {
            return true;
        }
        Upgradable upgradable = (Upgradable) clicked;
        Block target = upgradable.upgradedBlock(item.to());
        int cost = upgradable.upgradeCost();
        if (target == null || !swap(world, x, y, z, target)) {
            send(player, "scc.msg.upgrade.failed");
            return true;
        }
        if (!creative) {
            stack.stackSize -= cost;
            PlayerItems.changed(player);
        }
        send(player, "scc.msg.upgrade.done", tierComponent(item.to()));
        io.github.miguelsilvaporto.sccport.achievement.SccAchievements.award(player, "upgrade");
        return true;
    }

    private static void send(EntityPlayer player, String key, Object... args) {
        SccNotices.actionBar(player, key, args);
    }

    /**
     * The small part of {@link World} that the block swap needs. Keeping it behind this interface
     * allows the swap and its rollback to be tested without constructing a running world; the
     * public {@link #swap(World, int, int, int, Block)} overload wires the real world in.
     */
    public interface SwapHost {

        Block block(int x, int y, int z);

        int meta(int x, int y, int z);

        TileEntity tile(int x, int y, int z);

        boolean replace(int x, int y, int z, Block block, int meta);

        void putTile(int x, int y, int z, TileEntity tile);

        TileEntity newTile(Block block, int meta);

        void attach(TileEntity tile, int x, int y, int z);

        void markUpdate(int x, int y, int z);
    }

    private static final class WorldSwapHost implements SwapHost {

        private final World world;

        private WorldSwapHost(World world) {
            this.world = world;
        }

        @Override
        public Block block(int x, int y, int z) {
            return world.getBlock(x, y, z);
        }

        @Override
        public int meta(int x, int y, int z) {
            return world.getBlockMetadata(x, y, z);
        }

        @Override
        public TileEntity tile(int x, int y, int z) {
            return world.getTileEntity(x, y, z);
        }

        @Override
        public boolean replace(int x, int y, int z, Block block, int meta) {
            return world.setBlock(x, y, z, block, meta, 3);
        }

        @Override
        public void putTile(int x, int y, int z, TileEntity tile) {
            world.setTileEntity(x, y, z, tile);
        }

        @Override
        public TileEntity newTile(Block block, int meta) {
            return block instanceof ITileEntityProvider ? ((ITileEntityProvider) block).createNewTileEntity(world, meta)
                : null;
        }

        @Override
        public void attach(TileEntity tile, int x, int y, int z) {
            tile.setWorldObj(world);
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
        }

        @Override
        public void markUpdate(int x, int y, int z) {
            world.markBlockForUpdate(x, y, z);
        }
    }

    /**
     * Replaces the block at the coordinates and moves the tile entity data across. If the new
     * block cannot hold the same tile entity class, or a key written by the old tile entity is
     * missing afterwards, the old block and data are restored and {@code false} is returned.
     */
    public static boolean swap(World world, int x, int y, int z, Block target) {
        if (world == null || target == null) {
            return false;
        }
        Block oldBlock = world.getBlock(x, y, z);
        boolean changed = swap(new WorldSwapHost(world), x, y, z, target);
        if (changed && oldBlock instanceof Upgradable && target instanceof Upgradable) {
            SccTier from = ((Upgradable) oldBlock).tier();
            SccTier to = ((Upgradable) target).tier();
            if (from != null && to != null) {
                UpgradeEffect.play(world, x, y, z, from.color(), to.color(), to.step());
            }
        }
        return changed;
    }

    private static boolean swapping;

    /**
     * True while a block changes its tier. The game tells the old block that it was broken, but all it holds goes on to
     * the new one: whoever drops or returns something then would double it.
     */
    public static boolean swapping() {
        return swapping;
    }

    static boolean swap(SwapHost host, int x, int y, int z, Block target) {
        boolean outer = swapping;
        swapping = true;
        try {
            return exchange(host, x, y, z, target);
        } finally {
            swapping = outer;
        }
    }

    private static boolean exchange(SwapHost host, int x, int y, int z, Block target) {
        if (host == null || target == null) {
            return false;
        }
        Block oldBlock = host.block(x, y, z);
        int meta = host.meta(x, y, z);
        if (oldBlock == null) {
            return false;
        }
        TileEntity oldTile = host.tile(x, y, z);
        NBTTagCompound oldData = null;
        if (oldTile != null) {
            oldData = new NBTTagCompound();
            oldTile.writeToNBT(oldData);
        }
        if (!host.replace(x, y, z, target, meta)) {
            return false;
        }
        if (oldTile == null) {
            host.markUpdate(x, y, z);
            return true;
        }
        TileEntity newTile = host.tile(x, y, z);
        if (newTile == null) {
            newTile = host.newTile(target, meta);
            if (newTile != null) {
                host.attach(newTile, x, y, z);
                host.putTile(x, y, z, newTile);
            }
        }
        boolean moved = newTile != null && copyTileData(oldTile, newTile, oldData);
        if (!moved) {
            host.replace(x, y, z, oldBlock, meta);
            TileEntity restored = host.tile(x, y, z);
            if (restored == null) {
                restored = host.newTile(oldBlock, meta);
                if (restored != null) {
                    host.attach(restored, x, y, z);
                    host.putTile(x, y, z, restored);
                }
            }
            if (restored != null && oldData != null) {
                restored.readFromNBT((NBTTagCompound) oldData.copy());
                restored.markDirty();
            }
            host.markUpdate(x, y, z);
            return false;
        }
        newTile.markDirty();
        host.markUpdate(x, y, z);
        return true;
    }

    /** Copy overload for callers that already saved the source tag. */
    public static boolean copyTileData(TileEntity source, TileEntity target, NBTTagCompound saved) {
        if (source == null) {
            return true;
        }
        if (target == null || source.getClass() != target.getClass()) {
            return false;
        }
        NBTTagCompound data = saved == null ? new NBTTagCompound() : saved;
        if (saved == null) {
            source.writeToNBT(data);
        }
        target.readFromNBT((NBTTagCompound) data.copy());
        target.markDirty();
        return contentSurvived(data, target);
    }

    /**
     * Convenience overload used by tests and by callers that hold the two tile entities. It writes
     * the source tag itself, copies it into the target and verifies every top-level old key is
     * present afterwards.
     */
    public static boolean copyTileData(TileEntity source, TileEntity target) {
        if (source == null) {
            return true;
        }
        if (target == null || source.getClass() != target.getClass()) {
            return false;
        }
        NBTTagCompound data = new NBTTagCompound();
        source.writeToNBT(data);
        return copyTileData(source, target, data);
    }

    /**
     * True when every top-level key the source wrote still has a key in the target after
     * {@code readFromNBT}. This mirrors the original's {@code contentSurvived}: it does not demand
     * equal values, because a new tier intentionally changes its own balance fields, but no
     * settings, inventory, filter or pattern may silently disappear.
     */
    public static boolean contentSurvived(NBTTagCompound source, TileEntity target) {
        if (source == null || source.hasNoTags()) {
            return true;
        }
        if (target == null) {
            return false;
        }
        NBTTagCompound written = new NBTTagCompound();
        target.writeToNBT(written);
        @SuppressWarnings("unchecked")
        Set<String> keys = source.func_150296_c();
        for (String key : keys) {
            if (!written.hasKey(key)) {
                return false;
            }
        }
        return true;
    }
}
