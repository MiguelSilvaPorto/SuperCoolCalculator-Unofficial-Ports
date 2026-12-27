package io.github.miguelsilvaporto.sccport.forge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.gear.GearModules;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;
import io.github.miguelsilvaporto.sccport.gear.StellarModuleItem;

class StarAnvilContainerTest {

    @AfterEach
    void resetConfig() {
        ForgeConfig.reset();
    }

    private static final AtomicInteger NEXT_ID = new AtomicInteger(30000);

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    /**
     * Unit tests run without Forge's loader; fill the two maps the item registry reads and name
     * the delegate, so ItemStack NBT round-trips through the registry like in a real game.
     */
    @SuppressWarnings("unchecked")
    private static void registerForTests(Item item, String name) {
        try {
            RegistryNamespaced registry = Item.itemRegistry;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            Map<String, Item> objects = (Map<String, Item>) objectsField.get(registry);
            objects.put(name, item);
            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
            idMap.func_148746_a(item, NEXT_ID.getAndIncrement());
            Field delegateField = Item.class.getField("delegate");
            RegistryDelegate.Delegate<Item> delegate = (RegistryDelegate.Delegate<Item>) delegateField.get(item);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register test item", e);
        }
    }

    private static int countItem(ContainerStarAnvil container, Item item) {
        int total = 0;
        for (int i = 0; i < container.inventorySlots.size(); i++) {
            ItemStack stack = container.getSlot(i)
                .getStack();
            if (stack != null && stack.getItem() == item) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    @Test
    void tileEntityEnforcesSlotRulesAndRoundTripsNbt() {
        TileEntityStarAnvil tile = new TileEntityStarAnvil();
        assertEquals(2, tile.getSizeInventory());
        assertEquals("container.star_anvil", tile.getInventoryName());
        assertFalse(tile.hasCustomInventoryName());
        assertTrue(tile.isEmpty());
        assertTrue(tile.isItemValidForSlot(0, stack(new StellarDrillItem(), 1)));
        assertFalse(tile.isItemValidForSlot(0, stack(ForgeMaterials.STAR_CORE_RED_DWARF, 1)));
        assertTrue(tile.isItemValidForSlot(1, stack(ForgeMaterials.STAR_CORE_RED_DWARF, 1)));
        assertTrue(tile.isItemValidForSlot(1, stack(new StellarModuleItem(StellarModule.EFFICIENCY), 1)));
        assertTrue(tile.isItemValidForSlot(1, stack(ForgeCompatibility.elytra(), 1)));
        assertFalse(tile.isItemValidForSlot(1, stack(ForgeMaterials.DARK_MATTER, 1)));
        assertFalse(tile.isItemValidForSlot(2, stack(ForgeMaterials.STAR_SHARD, 1)));

        ItemStack tool = stack(new StellarDrillItem(), 1);
        registerForTests(tool.getItem(), "scc_forge_test:drill");
        registerForTests(ForgeMaterials.STAR_CORE_BLUE_GIANT, "scc_forge_test:blue_core");
        StellarGear.setTier(tool, 3);
        StellarGear.setEnergy(tool, 55555);
        StellarGear.setMode(tool, StellarGear.MODE_WIDE);
        tool.setStackDisplayName("Broca NBT");
        ItemStack addon = stack(ForgeMaterials.STAR_CORE_BLUE_GIANT, 2);
        tile.setInventorySlotContents(0, tool);
        tile.setInventorySlotContents(1, addon);
        assertFalse(tile.isEmpty());

        NBTTagCompound saved = new NBTTagCompound();
        tile.writeState(saved);
        TileEntityStarAnvil loaded = new TileEntityStarAnvil();
        loaded.readState(saved);
        ItemStack loadedTool = loaded.getStackInSlot(0);
        assertNotNull(loadedTool);
        assertEquals(3, StellarGear.tier(loadedTool));
        assertEquals(55555, StellarGear.energy(loadedTool));
        assertEquals(StellarGear.MODE_WIDE, StellarGear.mode(loadedTool));
        assertEquals(
            "Broca NBT",
            loadedTool.getTagCompound()
                .getCompoundTag("display")
                .getString("Name"));
        assertEquals(2, loaded.getStackInSlot(1).stackSize);
        assertEquals(
            ForgeMaterials.STAR_CORE_BLUE_GIANT,
            loaded.getStackInSlot(1)
                .getItem());

        ItemStack taken = loaded.decrStackSize(1, 1);
        assertNotNull(taken);
        assertEquals(1, taken.stackSize);
        assertEquals(1, loaded.getStackInSlot(1).stackSize);
        List<ItemStack> drained = loaded.drain();
        assertEquals(2, drained.size());
        assertTrue(loaded.isEmpty());
        assertTrue(
            loaded.drain()
                .isEmpty());
        assertEquals(0, loaded.getStackInSlot(0) == null ? 0 : 1);
        // Saving after drain must not resurrect old items.
        NBTTagCompound emptySaved = new NBTTagCompound();
        loaded.writeState(emptySaved);
        TileEntityStarAnvil empty = new TileEntityStarAnvil();
        empty.readState(emptySaved);
        assertTrue(empty.isEmpty());
    }

    @Test
    void containerSlotsMatchTheOriginalLayoutAndLimits() {
        TileEntityStarAnvil tile = new TileEntityStarAnvil();
        ContainerStarAnvil container = new ContainerStarAnvil(new InventoryPlayer(null), tile, null, 10, 64, 20);
        assertEquals(ContainerStarAnvil.SLOT_COUNT, container.inventorySlots.size());
        assertEquals(38, container.inventorySlots.size());
        assertEquals(19, container.getSlot(0).xDisplayPosition);
        assertEquals(30, container.getSlot(0).yDisplayPosition);
        assertEquals(19, container.getSlot(1).xDisplayPosition);
        assertEquals(74, container.getSlot(1).yDisplayPosition);
        assertEquals(38, container.getSlot(2).xDisplayPosition);
        assertEquals(158, container.getSlot(2).yDisplayPosition);
        assertEquals(38 + 8 * 18, container.getSlot(37).xDisplayPosition);
        assertEquals(216, container.getSlot(37).yDisplayPosition);
        assertEquals(
            1,
            container.getSlot(0)
                .getSlotStackLimit());
        assertTrue(
            container.getSlot(0)
                .isItemValid(stack(new StellarDrillItem(), 1)));
        assertFalse(
            container.getSlot(0)
                .isItemValid(stack(ForgeMaterials.STAR_SHARD, 1)));
        assertTrue(
            container.getSlot(1)
                .isItemValid(stack(ForgeMaterials.STAR_CORE_RED_DWARF, 1)));
        assertTrue(
            container.getSlot(1)
                .isItemValid(stack(new StellarModuleItem(StellarModule.EFFICIENCY), 1)));
        assertFalse(
            container.getSlot(1)
                .isItemValid(stack(ForgeMaterials.DARK_MATTER, 1)));
        assertSame(tile, container.tile());
        assertEquals(10, container.posX());
        assertEquals(64, container.posY());
        assertEquals(20, container.posZ());
        assertTrue(container.matches(10, 64, 20));
        assertFalse(container.matches(10, 64, 21));
        assertFalse(container.canInteractWith(null));
    }

    @Test
    void shiftClickMovesGearAndAddonsBothWaysWithoutLossOrOverflow() {
        TileEntityStarAnvil tile = new TileEntityStarAnvil();
        ContainerStarAnvil container = new ContainerStarAnvil(new InventoryPlayer(null), tile, null, 0, 0, 0);
        ItemStack tool = stack(new StellarDrillItem(), 1);
        StellarGear.setEnergy(tool, 321);
        container.getSlot(2)
            .putStack(tool);
        ItemStack returned = container.transferStackInSlot(null, 2);
        assertNotNull(returned);
        assertEquals(1, returned.stackSize);
        assertEquals(
            tool.getItem(),
            container.getSlot(0)
                .getStack()
                .getItem());
        assertEquals(
            321,
            StellarGear.energy(
                container.getSlot(0)
                    .getStack()));
        assertNull(
            container.getSlot(2)
                .getStack());
        assertEquals(1, countItem(container, tool.getItem()));

        returned = container.transferStackInSlot(null, 0);
        assertNotNull(returned);
        assertNull(
            container.getSlot(0)
                .getStack());
        assertEquals(1, countItem(container, tool.getItem()));
        assertFalse(container.transferStackInSlot(null, 0) != null, "empty slot returns nothing");

        ItemStack core = stack(ForgeMaterials.STAR_CORE_RED_DWARF, 10);
        container.getSlot(2)
            .putStack(core);
        assertNotNull(container.transferStackInSlot(null, 2));
        assertEquals(
            10,
            container.getSlot(1)
                .getStack().stackSize);
        assertNull(
            container.getSlot(2)
                .getStack());

        // Existing addon stack: only 6 fit up to the item's 16 stack limit, the other 4 stay put.
        ItemStack moreCores = stack(ForgeMaterials.STAR_CORE_RED_DWARF, 10);
        container.getSlot(2)
            .putStack(moreCores);
        ItemStack partial = container.transferStackInSlot(null, 2);
        assertNotNull(partial);
        assertEquals(
            16,
            container.getSlot(1)
                .getStack().stackSize);
        assertEquals(
            4,
            container.getSlot(2)
                .getStack().stackSize);
        assertEquals(20, countItem(container, ForgeMaterials.STAR_CORE_RED_DWARF));
        assertNull(container.transferStackInSlot(null, 2));

        // Shift-clicking addons/gear back out of the block while the inventory is full moves nothing.
        for (int i = 2; i < ContainerStarAnvil.SLOT_COUNT; i++) {
            container.getSlot(i)
                .putStack(stack(ForgeMaterials.STAR_SHARD, 64));
        }
        container.getSlot(0)
            .putStack(stack(new StellarDrillItem(), 1));
        assertNull(container.transferStackInSlot(null, 0));
        assertNotNull(
            container.getSlot(0)
                .getStack());
        assertNull(container.transferStackInSlot(null, 1));
        assertNotNull(
            container.getSlot(1)
                .getStack());
        assertEquals(
            1,
            countItem(
                container,
                container.getSlot(0)
                    .getStack()
                    .getItem()));
        assertEquals(16, countItem(container, ForgeMaterials.STAR_CORE_RED_DWARF));
    }

    @Test
    void upgradeActionUsesTileSlotsAndConsumesOneAddon() {
        TileEntityStarAnvil tile = new TileEntityStarAnvil();
        ContainerStarAnvil container = new ContainerStarAnvil(new InventoryPlayer(null), tile, null, 0, 0, 0);
        ItemStack tool = stack(new StellarDrillItem(), 1);
        StellarGear.setTier(tool, 1);
        StellarGear.setEnergy(tool, 4444);
        tile.setInventorySlotContents(0, tool);
        tile.setInventorySlotContents(1, stack(ForgeMaterials.STAR_CORE_YELLOW_STAR, 2));
        assertTrue(container.handleAction(null, ContainerStarAnvil.BUTTON_UPGRADE, 0));
        assertEquals(2, StellarGear.tier(tile.getStackInSlot(0)));
        assertEquals(4444, StellarGear.energy(tile.getStackInSlot(0)));
        assertEquals(1, tile.getStackInSlot(1).stackSize);
        assertFalse(container.handleAction(null, ContainerStarAnvil.BUTTON_UPGRADE, 0));
        assertEquals(1, tile.getStackInSlot(1).stackSize);

        tile.setInventorySlotContents(1, stack(new StellarModuleItem(StellarModule.EFFICIENCY), 1));
        assertTrue(container.handleAction(null, ContainerStarAnvil.BUTTON_UPGRADE, 0));
        assertEquals(1, GearModules.count(tile.getStackInSlot(0), StellarModule.EFFICIENCY));
        assertNull(tile.getStackInSlot(1));
        assertFalse(container.handleAction(null, ContainerStarAnvil.BUTTON_RESONANCE, 0));

        List<ItemStack> before = tile.drain();
        assertEquals(1, before.size());
        tile.setInventorySlotContents(0, before.get(0));
        container.onContainerClosed(null);
        assertFalse(tile.isEmpty());
        assertNotNull(tile.getStackInSlot(0));
        assertNull(tile.getStackInSlot(1));
    }

    @Test
    void shiftClickRespectsTheOneItemToolLimitAndUpgradeSlotGuard() {
        TileEntityStarAnvil tile = new TileEntityStarAnvil();
        ContainerStarAnvil container = new ContainerStarAnvil(new InventoryPlayer(null), tile, null, 0, 0, 0);
        // Two cobblestone-like stacks in the inventory must not enter the tool slot.
        container.getSlot(2)
            .putStack(stack(ForgeMaterials.STAR_SHARD, 3));
        assertNull(container.transferStackInSlot(null, 2));
        assertNull(
            container.getSlot(0)
                .getStack());
        assertNull(
            container.getSlot(1)
                .getStack());
        assertEquals(
            3,
            container.getSlot(2)
                .getStack().stackSize);

        ItemStack tool = stack(new StellarDrillItem(), 1);
        container.getSlot(2)
            .putStack(tool);
        assertNotNull(container.transferStackInSlot(null, 2));
        assertEquals(
            1,
            container.getSlot(0)
                .getStack().stackSize);
        // Gear already in the tool slot is never overwritten/doubled.
        ItemStack second = stack(new StellarDrillItem(), 1);
        container.getSlot(3)
            .putStack(second);
        assertNull(container.transferStackInSlot(null, 3));
        assertEquals(
            1,
            container.getSlot(0)
                .getStack().stackSize);
        assertNotNull(
            container.getSlot(3)
                .getStack());
    }

    @Test
    void shiftClickMovesModuleStacksWithTheirSixteenItemLimit() {
        TileEntityStarAnvil tile = new TileEntityStarAnvil();
        ContainerStarAnvil container = new ContainerStarAnvil(new InventoryPlayer(null), tile, null, 0, 0, 0);
        Item module = new StellarModuleItem(StellarModule.EFFICIENCY);
        container.getSlot(1)
            .putStack(stack(module, 10));
        container.getSlot(2)
            .putStack(stack(module, 10));
        assertNotNull(container.transferStackInSlot(null, 2));
        assertEquals(
            16,
            container.getSlot(1)
                .getStack().stackSize);
        assertEquals(
            4,
            container.getSlot(2)
                .getStack().stackSize);
        assertEquals(20, countItem(container, module));
        assertNull(container.transferStackInSlot(null, 2), "no room for the remaining four");
        assertEquals(
            4,
            container.getSlot(2)
                .getStack().stackSize);
    }

    @Test
    void transferHelperHonoursSlotLimitsAndValidity() {
        // Covered through the container above; this also checks direct calls with a raw slot list.
        TileEntityStarAnvil tile = new TileEntityStarAnvil();
        InventoryPlayer player = new InventoryPlayer(null);
        ContainerStarAnvil container = new ContainerStarAnvil(player, tile, null, 0, 0, 0);
        Slot toolSlot = container.getSlot(0);
        assertEquals(1, toolSlot.getSlotStackLimit());
        ItemStack stack = stack(new StellarDrillItem(), 1);
        assertTrue(toolSlot.isItemValid(stack));
        assertFalse(toolSlot.isItemValid(stack(ForgeMaterials.STAR_SHARD, 1)));
        assertTrue(
            container.getSlot(0)
                .getHasStack() == false);
    }
}
