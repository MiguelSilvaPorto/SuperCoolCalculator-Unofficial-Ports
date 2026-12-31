package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.block.BlockAnvil;
import net.minecraft.block.BlockEnchantmentTable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidHandler;

import org.junit.jupiter.api.Test;

import com.mojang.authlib.GameProfile;

import foreign.test.DistributorTestBlocks;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.distributor.DistributorTestWorld;
import io.github.miguelsilvaporto.sccport.fluid.FluidKey;
import io.github.miguelsilvaporto.sccport.fluid.FluidStackFactory;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Real enchanting table and anvil station runs inside a discovered network world. */
class StationExecutionTest {

    private static final int SOUTH = 3;
    private static final int EAST = 5;
    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final FluidStackFactory TEST_STACKS = new FluidStackFactory() {

        @Override
        public FluidStack create(FluidKey fluid, int amount) {
            FluidStack stack = ProcessingTestSupport.fluidStack(fluid.getFluid(), amount);
            if (fluid.getTag() != null) {
                stack.tag = fluid.getTag();
            }
            return stack;
        }
    };

    private static final class TestAnvil extends BlockAnvil {

        TestAnvil() {
            super();
        }
    }

    private static final class TestEnchantTable extends BlockEnchantmentTable {

        TestEnchantTable() {
            super();
        }
    }

    private static final class EnchantableItem extends Item {

        EnchantableItem() {
            setMaxStackSize(1);
            setMaxDamage(100);
        }

        @Override
        public int getItemEnchantability() {
            return 30;
        }
    }

    private static final class RepairableItem extends Item {

        final Item material;

        RepairableItem(Item material) {
            this.material = material;
            setMaxStackSize(1);
            setMaxDamage(100);
        }

        @Override
        public boolean getIsRepairable(ItemStack left, ItemStack right) {
            return right != null && right.getItem() == material;
        }
    }

    private static final class StationTile extends TileEntityProcessingCalculator {

        final EntityPlayer player;

        StationTile(EntityPlayer player) {
            super(SccTier.BASIC);
            this.player = player;
        }

        @Override
        EntityPlayer stationPlayer() {
            return player;
        }
    }

    private static final class NetworkStorage extends TileEntity implements IInventory, IFluidHandler {

        final ItemStack[] slots = new ItemStack[27];
        Fluid storedFluid;
        int storedAmount;

        void fillFluid(Fluid fluid, int amount) {
            if (fluid == null || amount <= 0) {
                return;
            }
            if (storedFluid != null && !sameFluid(storedFluid, fluid)) {
                return;
            }
            storedFluid = fluid;
            storedAmount += amount;
        }

        int fluidAmount() {
            return storedAmount;
        }

        private static boolean sameFluid(Fluid first, Fluid second) {
            if (first == second) {
                return true;
            }
            return first != null && second != null && first.getName() != null && first.getName()
                .equals(second.getName());
        }

        int count(Item item, int damage) {
            int count = 0;
            for (ItemStack stack : slots) {
                if (stack != null && stack.getItem() == item && stack.getItemDamage() == damage) {
                    count += stack.stackSize;
                }
            }
            return count;
        }

        ItemStack find(Item item, int damage) {
            for (ItemStack stack : slots) {
                if (stack != null && stack.getItem() == item && stack.getItemDamage() == damage) {
                    return stack;
                }
            }
            return null;
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot >= 0 && slot < slots.length ? slots[slot] : null;
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            if (slot < 0 || slot >= slots.length || slots[slot] == null) {
                return null;
            }
            ItemStack stack = slots[slot];
            ItemStack taken;
            if (stack.stackSize <= count) {
                taken = stack;
                slots[slot] = null;
            } else {
                taken = stack.splitStack(count);
            }
            markDirty();
            return taken;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            ItemStack stack = getStackInSlot(slot);
            slots[slot] = null;
            return stack;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            if (slot >= 0 && slot < slots.length) {
                slots[slot] = stack;
            }
        }

        @Override
        public String getInventoryName() {
            return "scc_test_station_storage";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 64;
        }

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return true;
        }

        @Override
        public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
            if (resource == null || resource.getFluid() == null || resource.amount <= 0) {
                return 0;
            }
            if (!doFill) {
                if (storedFluid == null) {
                    return Math.min(100000, resource.amount);
                }
                if (!sameFluid(storedFluid, resource.getFluid())) {
                    return 0;
                }
                return Math.min(100000 - storedAmount, resource.amount);
            }
            int accepted = Math.min(100000 - storedAmount, resource.amount);
            if (accepted > 0) {
                if (storedFluid == null) {
                    storedFluid = resource.getFluid();
                }
                storedAmount += accepted;
            }
            return accepted;
        }

        @Override
        public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
            if (resource == null || storedFluid == null || !sameFluid(storedFluid, resource.getFluid())) {
                return null;
            }
            return drain(from, resource.amount, doDrain);
        }

        @Override
        public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
            if (storedFluid == null || maxDrain <= 0 || storedAmount <= 0) {
                return null;
            }
            int drained = Math.min(maxDrain, storedAmount);
            if (doDrain) {
                storedAmount -= drained;
                if (storedAmount <= 0) {
                    storedAmount = 0;
                    storedFluid = null;
                }
            }
            return ProcessingTestSupport.fluidStack(storedFluid, drained);
        }

        @Override
        public boolean canFill(ForgeDirection from, Fluid fluid) {
            return true;
        }

        @Override
        public boolean canDrain(ForgeDirection from, Fluid fluid) {
            return true;
        }

        @Override
        public net.minecraftforge.fluids.FluidTankInfo[] getTankInfo(ForgeDirection from) {
            FluidStack stack = storedFluid == null || storedAmount <= 0 ? null
                : ProcessingTestSupport.fluidStack(storedFluid, storedAmount);
            return new net.minecraftforge.fluids.FluidTankInfo[] {
                new net.minecraftforge.fluids.FluidTankInfo(stack, 100000) };
        }
    }

    private static DistributorTestWorld worldWithStorage(NetworkStorage storage) {
        DistributorTestWorld world = DistributorTestWorld.create();
        try {
            Field accesses = net.minecraft.world.World.class.getDeclaredField("worldAccesses");
            accesses.setAccessible(true);
            accesses.set(world, new ArrayList<Object>());
            Field providerField = net.minecraft.world.World.class.getDeclaredField("provider");
            providerField.setAccessible(true);
            Object provider = providerField.get(world);
            Field providerWorld = net.minecraft.world.WorldProvider.class.getDeclaredField("worldObj");
            providerWorld.setAccessible(true);
            providerWorld.set(provider, world);
            Field infoField = net.minecraft.world.World.class.getDeclaredField("worldInfo");
            infoField.setAccessible(true);
            Field unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            sun.misc.Unsafe unsafe = (sun.misc.Unsafe) unsafeField.get(null);
            infoField.set(
                world,
                unsafe.allocateInstance(net.minecraft.world.storage.WorldInfo.class));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        world.emptySavedData();
        world.loadChunk(-1, 0);
        world.loadChunk(0, -1);
        world.loadChunk(0, 0);
        world.loadChunk(1, 0);
        world.loadChunk(2, 0);
        world.putTile(0, 64, 2, DistributorTestBlocks.STONE, 0, storage);
        world.putTile(0, 64, 1, new BlockStorageConnector(), SOUTH, new TileEntityStorageConnector(SOUTH));
        world.putBlock(1, 64, 1, new BlockCable(), BlockCable.META_CABLE);
        world.putBlock(2, 64, 1, new BlockCable(), BlockCable.META_CABLE);
        return world;
    }

    private static StationTile placeStation(DistributorTestWorld world, net.minecraft.block.Block front,
        EntityPlayer player) {
        world.putTile(1, 64, 0, front, 0, null);
        StationTile tile = new StationTile(player);
        world.putTile(
            0,
            64,
            0,
            new BlockProcessingCalculator(SccTier.BASIC),
            BlockProcessingCalculator.metadata(EAST, false),
            tile);
        tile.setFluidStackFactory(TEST_STACKS);
        return tile;
    }

    private static final class StationPlayer extends EntityPlayer {

        StationPlayer(net.minecraft.world.World world, GameProfile profile) {
            super(world, profile);
        }

        @Override
        public ItemStack getHeldItem() {
            return inventory.getCurrentItem();
        }

        @Override
        public ItemStack getEquipmentInSlot(int slot) {
            return inventory.getStackInSlot(slot);
        }

        @Override
        public void setCurrentItemOrArmor(int slot, ItemStack stack) {
            inventory.setInventorySlotContents(slot, stack);
        }

        @Override
        public ItemStack[] getLastActiveItems() {
            return inventory.mainInventory;
        }

        @Override
        public net.minecraft.util.ChunkCoordinates getPlayerCoordinates() {
            return new net.minecraft.util.ChunkCoordinates(0, 64, 0);
        }

        @Override
        public boolean canCommandSenderUseCommand(int permissionLevel, String command) {
            return true;
        }

        @Override
        public void addChatMessage(net.minecraft.util.IChatComponent message) {}
    }

    private static EntityPlayer player(DistributorTestWorld world) {
        return new StationPlayer(
            world,
            new GameProfile(UUID.fromString("12345678-1234-5678-9234-123456789abc"), "scc_station_test"));
    }

    private static Fluid experienceFluid() {
        Fluid fluid = new Fluid("xpjuice");
        FluidNames.nameOf(fluid);
        return fluid;
    }

    private static Item dyeItem() {
        Object existing = Item.itemRegistry.getObject("dye");
        if (existing instanceof Item) {
            return (Item) existing;
        }
        Item dye = item("station_dye");
        ProcessingTestSupport.registerItem(dye, "dye");
        return dye;
    }

    private static void tickUntil(StationTile tile, String statusKey, int guard) {
        for (int i = 0; i < guard && !statusKey.equals(tile.station().statusKey()); i++) {
            tile.updateEntity();
        }
    }

    @Test
    void enchantingTableTakesPlainItemLapisAndLiquidXpAndReturnsAnEnchantedItem() {
        NetworkCache.clear();
        NetworkStorage storage = new NetworkStorage();
        DistributorTestWorld world = worldWithStorage(storage);
        Fluid xp = experienceFluid();
        storage.fillFluid(xp, 20000);
        Item dye = dyeItem();
        EnchantableItem base = new EnchantableItem();
        ProcessingTestSupport.registerItem(base, "station_enchant_" + NAMES.incrementAndGet());
        storage.setInventorySlotContents(0, stack(base, 1));
        storage.setInventorySlotContents(1, stack(dye, 4, 4));

        EntityPlayer player = player(world);
        StationTile tile = placeStation(world, new TestEnchantTable(), player);
        tile.setStationItem(0, key(base));
        tickUntil(tile, "scc_processing.station.enchant.ok", 600);
        assertEquals("scc_processing.station.enchant.ok", tile.station().statusKey());
        assertEquals(1, tile.station().statusLevel());
        assertEquals(0, storage.count(base, 0), "the plain item was consumed");
        ItemStack enchanted = null;
        for (ItemStack stack : storage.slots) {
            if (stack != null && stack.getItem() == base && stack.isItemEnchanted()) {
                enchanted = stack;
                break;
            }
        }
        assertNotNull(enchanted, "the enchanted item came back into the network");
        assertEquals(1, enchanted.stackSize);
        assertTrue(storage.fluidAmount() < 20000, "liquid experience was consumed");
        int consumedLapis = 4 - storage.count(dye, 4);
        assertTrue(consumedLapis >= 1 && consumedLapis <= 3, "lapis was consumed: " + consumedLapis);
        NetworkCache.clear();
    }

    @Test
    void enchantingTableWithoutLapisKeepsThePlainItemAndReportsWhy() {
        NetworkCache.clear();
        NetworkStorage storage = new NetworkStorage();
        DistributorTestWorld world = worldWithStorage(storage);
        Fluid xp = experienceFluid();
        storage.fillFluid(xp, 20000);
        EnchantableItem base = new EnchantableItem();
        ProcessingTestSupport.registerItem(base, "station_enchant_nolapis_" + NAMES.incrementAndGet());
        storage.setInventorySlotContents(0, stack(base, 1));

        EntityPlayer player = player(world);
        StationTile tile = placeStation(world, new TestEnchantTable(), player);
        tile.setStationItem(0, key(base));
        tickUntil(tile, "scc_processing.station.enchant.nolapis", 600);
        assertEquals("scc_processing.station.enchant.nolapis", tile.station().statusKey());
        assertEquals(1, storage.count(base, 0), "no item is lost when lapis is missing");
        assertFalse(storage.find(base, 0).isItemEnchanted());
        assertEquals(20000, storage.fluidAmount());
        NetworkCache.clear();
    }

    @Test
    void anvilRepairsADamagedItemWithNetworkMaterialAndXp() {
        NetworkCache.clear();
        NetworkStorage storage = new NetworkStorage();
        DistributorTestWorld world = worldWithStorage(storage);
        Fluid xp = experienceFluid();
        storage.fillFluid(xp, 20000);
        Item material = item("station_repair_material");
        RepairableItem tool = new RepairableItem(material);
        ProcessingTestSupport.registerItem(tool, "station_tool_" + NAMES.incrementAndGet());
        storage.setInventorySlotContents(0, stack(tool, 1, 50));
        storage.setInventorySlotContents(1, stack(material, 8));

        EntityPlayer player = player(world);
        StationTile tile = placeStation(world, new TestAnvil(), player);
        tile.setStationItem(0, key(tool));
        tile.setStationItem(1, key(material));
        tickUntil(tile, "scc_processing.station.anvil.applied", 600);
        assertEquals("scc_processing.station.anvil.applied", tile.station().statusKey());
        assertEquals(1, tile.station().statusLevel());
        assertTrue(tile.station().statusArg() > 0, "anvil cost is reported");
        ItemStack repaired = storage.find(tool, 0);
        assertNotNull(repaired, "the repaired item returned with full durability");
        assertEquals(1, repaired.stackSize);
        assertEquals(0, storage.count(tool, 50), "the damaged item was consumed");
        assertTrue(storage.count(material, 0) < 8, "repair material was used");
        assertTrue(storage.fluidAmount() < 20000, "liquid experience paid the levels");
        NetworkCache.clear();
    }
}
