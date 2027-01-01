/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure item movement rules of the Constructor, Destructor and Item Collector, adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), ConstructorBlockEntity.java and
 * DestructorBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import com.mojang.authlib.GameProfile;

import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.storage.ConductiveNode;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/** Pure, testable item conservation rules of the machines. */
public final class PartMachineLogic {

    public static final String THROWN_TAG = "scc_parts:thrownAt";
    public static final int GRACE_TICKS = 200;
    private static final UUID TOOL_UUID = UUID.fromString("a1d7f4b2-2c58-4f53-9e61-3f2f6c009b27");
    private static final GameProfile TOOL_PROFILE = new GameProfile(TOOL_UUID, "[SCC]");

    private PartMachineLogic() {}

    public interface Use {

        boolean use(ItemStack stack);
    }

    public interface Sink {

        void drop(ItemStack stack);
    }

    /**
     * Takes one item from the store and hands it to {@code use}. When the action fails, the item
     * goes back into the store, or to the sink when the store refuses it; nothing disappears.
     */
    public static boolean takeAndUse(ItemStore store, ItemKey key, Use use, Sink sink) {
        if (store == null || key == null || use == null) {
            return false;
        }
        ItemStack taken = null;
        try {
            taken = store.extract(key, 1, false);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Machine part operation failed",
                ignored);
            taken = null;
        }
        if (taken == null || taken.stackSize <= 0 || taken.getItem() == null) {
            return false;
        }
        taken = taken.copy();
        boolean used = false;
        try {
            used = use.use(taken.copy());
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Machine part operation failed",
                ignored);
            used = false;
        }
        if (!used) {
            returnItem(store, taken, sink);
            return false;
        }
        return true;
    }

    /** Returns an unused stack to the store; whatever the store refuses goes to the sink. */
    public static void returnItem(ItemStore store, ItemStack stack, Sink sink) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return;
        }
        ItemStack remainder = stack.copy();
        if (store != null) {
            try {
                remainder = store.insert(stack.copy(), false);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                    "Machine part operation failed",
                    ignored);
                remainder = stack.copy();
            }
        }
        if (remainder != null && remainder.stackSize > 0 && sink != null) {
            sink.drop(remainder.copy());
        }
    }

    public static boolean canFit(ItemStore store, List<ItemStack> drops) {
        if (drops == null || drops.isEmpty()) {
            return true;
        }
        if (store == null) {
            return false;
        }
        for (ItemStack stack : drops) {
            if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
                continue;
            }
            ItemStack remainder;
            try {
                remainder = store.insert(stack.copy(), true);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                    "Machine part operation failed",
                    ignored);
                return false;
            }
            if (remainder != null && remainder.stackSize > 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * Inserts every drop that fits and sinks the rest. Returns false when some drops could not be
     * stored (the caller may still have already removed the source block, so nothing is lost).
     */
    public static boolean deliverDrops(ItemStore store, List<ItemStack> drops, Sink sink) {
        if (drops == null || drops.isEmpty()) {
            return true;
        }
        boolean allStored = true;
        for (ItemStack stack : drops) {
            if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
                continue;
            }
            ItemStack remainder = stack.copy();
            if (store != null) {
                try {
                    remainder = store.insert(stack.copy(), false);
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                        "Machine part operation failed",
                        ignored);
                    remainder = stack.copy();
                }
            }
            if (remainder != null && remainder.stackSize > 0) {
                allStored = false;
                if (sink != null) {
                    sink.drop(remainder.copy());
                }
            }
        }
        return allStored;
    }

    /** Inserts as much as fits and returns the remaining stack, or null when all fit. */
    public static ItemStack collectIntoStore(ItemStore store, ItemStack stack) {
        if (store == null || stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return stack == null ? null : stack.copy();
        }
        try {
            ItemStack remainder = store.insert(stack.copy(), false);
            return remainder == null || remainder.stackSize <= 0 ? null : remainder;
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Machine part operation failed",
                ignored);
            return stack.copy();
        }
    }

    public static boolean spawnDropped(World world, double x, double y, double z, ItemStack stack,
        boolean machineThrown) {
        if (world == null || world.isRemote || stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return false;
        }
        if (WrenchDrops.record(stack)) {
            return true;
        }
        try {
            EntityItem entity = new EntityItem(world, x, y, z, stack.copy());
            entity.delayBeforeCanPickup = 10;
            if (machineThrown) {
                entity.getEntityData()
                    .setLong(THROWN_TAG, world.getTotalWorldTime());
            }
            return world.spawnEntityInWorld(entity);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Machine part operation failed",
                ignored);
            return false;
        }
    }

    public static boolean isFresh(EntityItem entity, long now) {
        if (entity == null) {
            return false;
        }
        try {
            NBTTagDataView view = new NBTTagDataView(entity);
            if (!view.has()) {
                return false;
            }
            long thrown = view.getLong();
            return now >= thrown && now - thrown < GRACE_TICKS;
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Machine part operation failed",
                ignored);
            return false;
        }
    }

    /** Tiny wrapper so the freshness test is clear and never touches world state. */
    private static final class NBTTagDataView {

        private final EntityItem entity;

        NBTTagDataView(EntityItem entity) {
            this.entity = entity;
        }

        boolean has() {
            return entity.getEntityData()
                .hasKey(THROWN_TAG);
        }

        long getLong() {
            return entity.getEntityData()
                .getLong(THROWN_TAG);
        }
    }

    public static boolean toolSpent(ItemStack tool) {
        if (tool == null || tool.stackSize <= 0 || tool.getItem() == null) {
            return false;
        }
        return tool.isItemStackDamageable() && tool.getMaxDamage() - tool.getItemDamage() <= 1;
    }

    /** Applies one point of wear; returns the resulting stack, or null when it breaks. */
    public static ItemStack damageTool(ItemStack tool) {
        if (tool == null || tool.stackSize <= 0 || tool.getItem() == null) {
            return null;
        }
        if (!tool.isItemStackDamageable()) {
            return tool;
        }
        ItemStack result = tool.copy();
        if (result.getMaxDamage() - result.getItemDamage() <= 1) {
            return result;
        }
        result.setItemDamage(result.getItemDamage() + 1);
        if (result.getItemDamage() >= result.getMaxDamage()) {
            return null;
        }
        return result;
    }

    public static boolean holdsItems(TileEntity tile) {
        if (tile == null) {
            return false;
        }
        try {
            if (tile instanceof net.minecraft.inventory.IInventory) {
                net.minecraft.inventory.IInventory inventory = (net.minecraft.inventory.IInventory) tile;
                for (int i = 0; i < inventory.getSizeInventory(); i++) {
                    ItemStack stack = inventory.getStackInSlot(i);
                    if (stack != null && stack.stackSize > 0 && stack.getItem() != null) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Machine part operation failed",
                ignored);
            return true;
        }
        try {
            if (tile instanceof IFluidHandler) {
                FluidTankInfo[] tanks = ((IFluidHandler) tile).getTankInfo(null);
                if (tanks != null) {
                    for (FluidTankInfo tank : tanks) {
                        FluidStack fluid = tank == null ? null : tank.fluid;
                        if (fluid != null && fluid.amount > 0) {
                            return true;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Machine part operation failed",
                ignored);
            return true;
        }
        return false;
    }

    public static boolean isOwnNetworkBlock(Block block, TileEntity tile) {
        if (!NetworkBlocks.isNetworkBlock(block)) {
            return false;
        }
        if (tile instanceof ConductiveNode) {
            try {
                return ((ConductiveNode) tile).conducts();
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                    "Machine part operation failed",
                    ignored);
                return true;
            }
        }
        return true;
    }

    public static boolean canHarvest(World world, Block block, int metadata, ItemStack tool) {
        if (block == null) {
            return false;
        }
        if (!(world instanceof WorldServer)) {
            return tool == null || tool.stackSize <= 0 || ForgeHooks.canToolHarvestBlock(block, metadata, tool);
        }
        FakePlayer fake = null;
        ItemStack previous = null;
        try {
            fake = FakePlayerFactory.get((WorldServer) world, TOOL_PROFILE);
            previous = fake.inventory.getStackInSlot(0);
            fake.inventory.setInventorySlotContents(
                0,
                tool == null || tool.stackSize <= 0 || tool.getItem() == null ? null : tool.copy());
            fake.inventory.currentItem = 0;
            return ForgeHooks.canHarvestBlock(block, fake, metadata);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Machine part operation failed",
                ignored);
            return true;
        } finally {
            if (fake != null) {
                try {
                    fake.inventory.setInventorySlotContents(0, previous);
                    fake.inventory.currentItem = 0;
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                        "Machine part operation failed",
                        ignored);
                    // Best effort.
                }
            }
        }
    }

    public static List<ItemStack> drops(World world, int x, int y, int z, Block block, int metadata, ItemStack tool) {
        if (world == null || block == null) {
            return new java.util.ArrayList<ItemStack>();
        }
        try {
            int fortune = tool == null || tool.stackSize <= 0 || tool.getItem() == null ? 0
                : EnchantmentHelper.getEnchantmentLevel(net.minecraft.enchantment.Enchantment.fortune.effectId, tool);
            EntityPlayer actor = null;
            if (world instanceof WorldServer) {
                try {
                    actor = FakePlayerFactory.get((WorldServer) world, TOOL_PROFILE);
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                        "Machine part operation failed",
                        ignored);
                    actor = null;
                }
            }
            if (tool != null && tool.stackSize > 0 && tool.getItem() != null && actor != null) {
                ItemStack previous = actor.inventory.getStackInSlot(0);
                try {
                    actor.inventory.setInventorySlotContents(0, tool.copy());
                    actor.inventory.currentItem = 0;
                    int silk = EnchantmentHelper
                        .getEnchantmentLevel(net.minecraft.enchantment.Enchantment.silkTouch.effectId, tool);
                    if (silk > 0 && block.canSilkHarvest(world, actor, x, y, z, metadata)) {
                        java.util.ArrayList<ItemStack> silkDrops = new java.util.ArrayList<ItemStack>();
                        silkDrops.add(new ItemStack(block, 1, block.damageDropped(metadata)));
                        return silkDrops;
                    }
                    return block.getDrops(world, x, y, z, metadata, fortune);
                } finally {
                    actor.inventory.setInventorySlotContents(0, previous);
                    actor.inventory.currentItem = 0;
                }
            }
            return block.getDrops(world, x, y, z, metadata, fortune);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Machine part operation failed",
                ignored);
            return new java.util.ArrayList<ItemStack>();
        }
    }
}
