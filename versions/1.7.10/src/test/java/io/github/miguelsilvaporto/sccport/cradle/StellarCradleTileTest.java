package io.github.miguelsilvaporto.sccport.cradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;

/** Tile wrapper, settings host, inventory automation and NBT without a running world. */
class StellarCradleTileTest {

    private static Item testItem;
    private static Item filterItem;

    @BeforeAll
    static void registerItems() {
        testItem = CradleTestItems.create("cradle_test:item");
        filterItem = CradleTestItems.create("cradle_test:filter");
        TileEntity.addMapping(TileEntityStellarCradle.class, "scc_cradle:test_stellar_cradle");
        TileEntity.addMapping(TileEntityMiniSun.class, "scc_cradle:test_mini_sun");
    }

    @Test
    void tileExposesCoreInventoryAndAutomationRoles() {
        TileEntityStellarCradle tile = new TileEntityStellarCradle(5);
        assertEquals(
            5,
            tile.core()
                .buildSize());
        assertEquals(3, tile.getSizeInventory());
        assertEquals("container.scc_cradle.cradle", tile.getInventoryName());
        assertFalse(tile.hasCustomInventoryName());
        assertEquals(64, tile.getInventoryStackLimit());
        assertTrue(tile.isItemValidForSlot(0, new ItemStack(ForgeMaterials.RED_DWARF_SEED, 1)));
        assertFalse(tile.isItemValidForSlot(0, new ItemStack(ForgeMaterials.SUN_CORE, 1)));
        assertTrue(tile.isItemValidForSlot(1, new ItemStack(ForgeMaterials.NEUTRONIUM, 1)));
        assertFalse(tile.isItemValidForSlot(2, new ItemStack(ForgeMaterials.CHRONON, 1)));
        assertTrue(tile.canInsertItem(0, new ItemStack(ForgeMaterials.BLUE_GIANT_SEED, 1), 0));
        assertFalse(tile.canInsertItem(0, new ItemStack(ForgeMaterials.SUN_CORE, 1), 0));
        assertTrue(tile.canInsertItem(1, new ItemStack(ForgeMaterials.SUN_CORE, 1), 0));
        assertFalse(tile.canExtractItem(0, null, 0));
        assertTrue(tile.canExtractItem(2, null, 0));
        assertEquals(3, tile.getAccessibleSlotsFromSide(0).length);

        tile.setInventorySlotContents(0, new ItemStack(ForgeMaterials.RED_DWARF_SEED, 2));
        tile.setInventorySlotContents(1, new ItemStack(ForgeMaterials.SUN_CORE, 3));
        assertEquals(2, tile.getStackInSlot(0).stackSize);
        assertEquals(2, tile.decrStackSize(1, 2).stackSize);
        assertEquals(1, tile.getStackInSlot(1).stackSize);
        assertEquals(2, tile.getStackInSlotOnClosing(0).stackSize);
        assertNull(tile.getStackInSlot(0));
        assertFalse(tile.isUseableByPlayer(null));
        tile.openInventory();
        tile.closeInventory();
    }

    @Test
    void settingsTravelWithTheBlockItemAndAreDefaultAware() {
        TileEntityStellarCradle source = new TileEntityStellarCradle(3);
        assertNull(source.captureSettings(), "default settings need no item tag");
        NBTTagCompound settings = new NBTTagCompound();
        settings.setBoolean("Feeding", false);
        settings.setBoolean("OrderFood", true);
        settings.setString("KeepSeed", Stage.YELLOW_STAR.name());
        net.minecraft.nbt.NBTTagList list = new net.minecraft.nbt.NBTTagList();
        for (int i = 0; i < CradleCore.FILTER_SLOTS; i++) {
            list.appendTag(new net.minecraft.nbt.NBTTagString(i == 0 ? CradleItems.id(filterItem) : ""));
        }
        settings.setTag("Filter", list);
        source.applySettings(settings);
        assertFalse(
            source.core()
                .feeding());
        assertTrue(
            source.core()
                .orderFood());
        assertEquals(
            Stage.YELLOW_STAR,
            source.core()
                .keepSeed());
        assertEquals(
            filterItem,
            source.core()
                .filter(0));
        assertNull(
            source.core()
                .filter(1));
        NBTTagCompound captured = source.captureSettings();
        assertTrue(captured.hasKey("Filter"));
        assertFalse(captured.getBoolean("Feeding"));
        assertTrue(captured.getBoolean("OrderFood"));
        assertEquals(Stage.YELLOW_STAR.name(), captured.getString("KeepSeed"));

        TileEntityStellarCradle restored = new TileEntityStellarCradle(3);
        restored.applySettings(captured);
        assertFalse(
            restored.core()
                .feeding());
        assertTrue(
            restored.core()
                .orderFood());
        assertEquals(
            Stage.YELLOW_STAR,
            restored.core()
                .keepSeed());
        assertEquals(
            filterItem,
            restored.core()
                .filter(0));
        assertNull(
            restored.core()
                .filter(1));
    }

    @Test
    void nbtRoundTripKeepsStateSlotsSettingsAndSize() {
        TileEntityStellarCradle tile = new TileEntityStellarCradle(7);
        tile.setInventorySlotContents(0, new ItemStack(testItem, 4));
        tile.setInventorySlotContents(1, new ItemStack(testItem, 2));
        tile.setFilter(2, filterItem);
        tile.toggleFeeding();
        tile.cycleKeep();
        tile.toggleOrderFood();
        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);

        TileEntityStellarCradle copy = new TileEntityStellarCradle();
        copy.readFromNBT(tag);
        assertEquals(
            7,
            copy.core()
                .buildSize());
        assertEquals(4, copy.getStackInSlot(0).stackSize);
        assertEquals(2, copy.getStackInSlot(1).stackSize);
        assertEquals(
            testItem,
            copy.getStackInSlot(0)
                .getItem());
        assertEquals(
            filterItem,
            copy.core()
                .filter(2));
        assertFalse(
            copy.core()
                .feeding());
        assertEquals(
            Stage.RED_DWARF,
            copy.core()
                .keepSeed());
        assertTrue(
            copy.core()
                .orderFood());
    }

    @Test
    void drainReturnsSlotsIgnitingSeedAndChrononOnlyOnce() {
        TileEntityStellarCradle tile = new TileEntityStellarCradle(5);
        tile.setInventorySlotContents(1, new ItemStack(testItem, 2));
        tile.setInventorySlotContents(2, new ItemStack(testItem, 3));
        NBTTagCompound tag = new NBTTagCompound();
        tile.core()
            .writeNBT(tag);
        tag.setString("Stage", Stage.IGNITING.name());
        tag.setString("Target", Stage.BLUE_GIANT.name());
        tag.setInteger("ChrononReady", 70);
        tile.core()
            .readNBT(tag);

        List<ItemStack> drops = tile.drain();
        assertEquals(5, drops.size(), "two slot stacks, three ignition seeds and two Chronon stacks");
        int seeds = 0;
        int chronon = 0;
        int items = 0;
        for (ItemStack stack : drops) {
            if (stack.getItem() == ForgeMaterials.BLUE_GIANT_SEED) {
                seeds += stack.stackSize;
            } else if (stack.getItem() == ForgeMaterials.CHRONON) {
                chronon += stack.stackSize;
            } else if (stack.getItem() == testItem) {
                items += stack.stackSize;
            }
        }
        assertEquals(3, seeds, "igniting seed count is the cradle multiplier");
        assertEquals(70, chronon);
        assertEquals(5, items);
        assertTrue(
            tile.drain()
                .isEmpty());
        assertNull(tile.getStackInSlot(0));
        assertNull(tile.getStackInSlot(2));
    }

    @Test
    void miniSunTileEnergyCapToggleOwnerAndNbt() {
        TileEntityMiniSun sun = new TileEntityMiniSun();
        assertEquals(0, sun.energy());
        assertTrue(sun.on());
        assertEquals(1000, sun.receiveEnergy(5000, true));
        assertEquals(0, sun.energy(), "simulation does not store");
        assertEquals(1000, sun.receiveEnergy(5000, false));
        assertEquals(1000, sun.getEnergyStored());
        assertEquals(250000, sun.getMaxEnergyStored());
        assertEquals(1000, sun.receiveEnergy(net.minecraftforge.common.util.ForgeDirection.UP, 5000, true));
        sun.setEnergy(249500);
        assertEquals(500, sun.receiveEnergy(1000, false));
        assertEquals(250000, sun.energy());
        assertEquals(250000, sun.getEnergyStored(null));
        assertTrue(sun.canConnectEnergy(null));
        assertEquals(0, sun.extractEnergy(100, false));

        UUID owner = UUID.randomUUID();
        sun.setOwner(owner);
        assertFalse(sun.toggle());
        assertFalse(sun.on());
        assertTrue(sun.toggle());
        NBTTagCompound tag = new NBTTagCompound();
        sun.writeToNBT(tag);
        TileEntityMiniSun copy = new TileEntityMiniSun();
        copy.readFromNBT(tag);
        assertEquals(250000, copy.energy());
        assertTrue(copy.on());
        assertEquals(owner, copy.owner());
        assertFalse(copy.lit(), "no world means no lit metadata");
        assertNull(copy.getWorldObj());
    }

    @Test
    void miniSunItemKeepsEnergyTooltipRarityAndRejectsNoContext() {
        MiniSunItem item = new MiniSunItem(Cradle.MINI_SUN);
        assertEquals(1, item.getItemStackLimit(new ItemStack(item, 1)));
        assertEquals(net.minecraft.item.EnumRarity.rare, item.getRarity(new ItemStack(item, 1)));
        assertTrue(item.showDurabilityBar(new ItemStack(item, 1)));
        ItemStack stack = new ItemStack(item, 1, 0);
        assertEquals(1.0D, item.getDurabilityForDisplay(stack), 0.0001D);
        io.github.miguelsilvaporto.sccport.gear.StellarGear.setEnergy(stack, 125000);
        assertEquals(0.5D, item.getDurabilityForDisplay(stack), 0.0001D);
        @SuppressWarnings("unchecked")
        java.util.List<String> lines = new java.util.ArrayList<String>();
        item.addInformation(stack, null, lines, false);
        assertTrue(lines.size() >= 5);
        assertTrue(
            lines.get(0)
                .contains("125k"));
        assertEquals(stack, item.onItemRightClick(stack, null, null));
    }
}
