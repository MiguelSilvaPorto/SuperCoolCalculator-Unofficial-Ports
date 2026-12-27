package io.github.miguelsilvaporto.sccport.terminal.fluid;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import io.github.miguelsilvaporto.sccport.storage.InventoryStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/** Shared test fixture: water/lava buckets, a mod cell fluid, an NBT fluid and a bucketless fluid. */
final class FluidFixture {

    final Fluid water = new Fluid("water");
    final Fluid lava = new Fluid("lava");
    final Fluid modFluid = new Fluid("modfluid");
    final Fluid nbtFluid = new Fluid("nbtfluid");
    final Fluid noBucketFluid = new Fluid("nobucketfluid");

    final TerminalFluidKey waterKey = TerminalFluidKey.of(water);
    final TerminalFluidKey lavaKey = TerminalFluidKey.of(lava);
    final TerminalFluidKey modKey = TerminalFluidKey.of(modFluid);
    final TerminalFluidKey nbtKey = TerminalFluidKey.of(nbtFluid, tag(7));
    final TerminalFluidKey noBucketKey = TerminalFluidKey.of(noBucketFluid);

    final Item emptyBucket = item("empty_bucket");
    final Item waterBucket = item("water_bucket");
    final Item lavaBucket = item("lava_bucket");
    final Item emptyCell = item("empty_cell");
    final Item modCell = item("mod_cell");
    final Item tank = item("tank");
    final Item other = item("other");

    final FakeFluidContainers containers = new FakeFluidContainers(
        Arrays.asList(waterKey, lavaKey, modKey, nbtKey, noBucketKey));
    final FakeFluidNetwork fluids = new FakeFluidNetwork();
    final FluidTestInventory storage = new FluidTestInventory(27);
    final FluidTestInventory player = new FluidTestInventory(36);

    FluidFixture() {
        containers.addFixed(waterKey, 1000L, stack(waterBucket, 1), stack(emptyBucket, 1));
        containers.addFixed(lavaKey, 1000L, stack(lavaBucket, 1), stack(emptyBucket, 1));
        containers.addFixed(modKey, 1000L, stack(modCell, 1), stack(emptyCell, 1));
        containers.tank(tank, 2000);
    }

    static NBTTagCompound tag(int value) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("kind", value);
        return tag;
    }

    static Item item(String name) {
        return new Item().setMaxStackSize(64)
            .setUnlocalizedName(name);
    }

    static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }

    ItemStack emptyBucket(int count) {
        return stack(emptyBucket, count);
    }

    ItemStack waterBucket(int count) {
        return stack(waterBucket, count);
    }

    ItemStack lavaBucket(int count) {
        return stack(lavaBucket, count);
    }

    ItemStack emptyCell(int count) {
        return stack(emptyCell, count);
    }

    ItemStack modCell(int count) {
        return stack(modCell, count);
    }

    ItemStack emptyTank(int count) {
        return new ItemStack(tank, count);
    }

    ItemStack other(int count) {
        return stack(other, count);
    }

    ItemStack tankWith(TerminalFluidKey key, int amount, int count) {
        return containers.tankWith(tank, key, amount, count);
    }

    List<IInventory> storages() {
        return Arrays.<IInventory>asList(storage);
    }

    InventoryStore store() {
        return new InventoryStore(storages());
    }

    long networkTotal(TerminalFluidKey key) {
        return fluids.total(key);
    }

    static Map<ItemKey, Long> itemTotals(List<IInventory> storage, IInventory player, ItemStack cursor) {
        List<IInventory> all = new ArrayList<IInventory>(storage);
        if (player != null) {
            all.add(player);
        }
        Map<ItemKey, Long> result = new LinkedHashMap<ItemKey, Long>(StorageLogic.list(all));
        if (cursor != null && cursor.getItem() != null && cursor.stackSize > 0) {
            ItemKey key = ItemKey.of(cursor);
            if (key != null) {
                Long old = result.get(key);
                result.put(key, Long.valueOf((old == null ? 0L : old.longValue()) + cursor.stackSize));
            }
        }
        return result;
    }

    static long totalItems(Map<ItemKey, Long> totals) {
        long count = 0L;
        for (Long value : totals.values()) {
            if (value != null) {
                count += value.longValue();
            }
        }
        return count;
    }

    static long totalFluid(FakeFluidNetwork fluids, FakeFluidContainers containers, TerminalFluidKey key,
        List<IInventory> storage, IInventory player, ItemStack cursor) {
        long total = fluids.total(key);
        List<IInventory> all = new ArrayList<IInventory>(storage);
        if (player != null) {
            all.add(player);
        }
        for (IInventory inventory : all) {
            for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                FluidContainerAccess.ItemFluid content = containers.fluidOf(stack);
                if (content != null && content.getKey()
                    .equals(key)) {
                    total += content.getAmount() * stack.stackSize;
                }
            }
        }
        FluidContainerAccess.ItemFluid inCursor = containers.fluidOf(cursor);
        if (inCursor != null && inCursor.getKey()
            .equals(key)) {
            total += inCursor.getAmount() * cursor.stackSize;
        }
        return total;
    }

    static void assertNoInvalidStacks(List<IInventory> storage, IInventory player, ItemStack cursor) {
        List<IInventory> all = new ArrayList<IInventory>(storage);
        if (player != null) {
            all.add(player);
        }
        for (IInventory inventory : all) {
            for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                if (stack != null) {
                    org.junit.jupiter.api.Assertions.assertNotNull(stack.getItem());
                    org.junit.jupiter.api.Assertions.assertTrue(stack.stackSize > 0);
                    org.junit.jupiter.api.Assertions.assertTrue(stack.stackSize <= stack.getMaxStackSize());
                }
            }
        }
        if (cursor != null) {
            org.junit.jupiter.api.Assertions.assertNotNull(cursor.getItem());
            org.junit.jupiter.api.Assertions.assertTrue(cursor.stackSize > 0);
            org.junit.jupiter.api.Assertions.assertTrue(cursor.stackSize <= cursor.getMaxStackSize());
        }
    }
}
