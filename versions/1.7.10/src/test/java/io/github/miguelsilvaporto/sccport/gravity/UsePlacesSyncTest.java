package io.github.miguelsilvaporto.sccport.gravity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cofh.api.energy.IEnergyContainerItem;
import io.github.miguelsilvaporto.sccport.gear.GearActionMessage;
import io.github.miguelsilvaporto.sccport.gear.GearDesign;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.GearLink;
import io.github.miguelsilvaporto.sccport.gear.GearModules;
import io.github.miguelsilvaporto.sccport.gear.GearScreens;
import io.github.miguelsilvaporto.sccport.gear.ModuleActionMessage;
import io.github.miguelsilvaporto.sccport.gear.StellarBladeItem;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.gear.StellarExoItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;
import io.github.miguelsilvaporto.sccport.gear.StellarModuleItem;
import io.github.miguelsilvaporto.sccport.parts.ItemNetworkTool;
import io.github.miguelsilvaporto.sccport.parts.ItemSettingsCard;
import io.github.miguelsilvaporto.sccport.processing.ProcessingModules;
import io.github.miguelsilvaporto.sccport.terminal.BlockNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.terminal.TerminalMod;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierItems;
import io.github.miguelsilvaporto.sccport.tier.TierUpgrades;
import io.github.miguelsilvaporto.sccport.tier.Upgradable;
import io.github.miguelsilvaporto.sccport.tools.BlockEnergizingSocket;
import io.github.miguelsilvaporto.sccport.tools.BrushDesignHandler;
import io.github.miguelsilvaporto.sccport.tools.BrushPaintHandler;
import io.github.miguelsilvaporto.sccport.tools.BrushPaintMessage;
import io.github.miguelsilvaporto.sccport.tools.DesignBrushItem;
import io.github.miguelsilvaporto.sccport.tools.ItemStellarPocket;
import io.github.miguelsilvaporto.sccport.tools.StellarPocket;
import io.github.miguelsilvaporto.sccport.tools.TileEntityEnergizingSocket;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;

/**
 * Every listed use or key message that can change a player slot in a bare test setup must tell the open window
 * before the game's own comparison. Fake world and fake MP player; no running game or server.
 */
class UsePlacesSyncTest {

    private static final class Watched extends Container {

        private final EntityPlayer owner;
        private final List<ItemStack> sent = new ArrayList<ItemStack>();
        private int calls;

        private Watched(EntityPlayer owner) {
            this.owner = owner;
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }

        @Override
        public void detectAndSendChanges() {
            calls++;
            for (ItemStack stack : owner.inventory.mainInventory) {
                sent.add(ItemStack.copyItemStack(stack));
            }
            for (ItemStack stack : owner.inventory.armorInventory) {
                sent.add(ItemStack.copyItemStack(stack));
            }
        }

        private void clear() {
            calls = 0;
            sent.clear();
        }
    }

    private static final class InventoryWindow extends Container {

        private boolean notified;

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }

        @Override
        public void detectAndSendChanges() {
            notified = true;
        }
    }

    private static final class Rod extends Item implements IEnergyContainerItem {

        private final int capacity;

        private Rod(int capacity) {
            this.capacity = capacity;
        }

        @Override
        public int receiveEnergy(ItemStack container, int maxReceive, boolean simulate) {
            return 0;
        }

        @Override
        public int extractEnergy(ItemStack container, int maxExtract, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored(ItemStack container) {
            return 0;
        }

        @Override
        public int getMaxEnergyStored(ItemStack container) {
            return capacity;
        }
    }

    private static final class Scenario {

        final String name;
        final Runnable action;

        Scenario(String name, Runnable action) {
            this.name = name;
            this.action = action;
        }
    }

    private static final Item ROD = new Rod(50000);
    private static final Block TARGET = new Block(Material.rock) {};

    private static final class UpgradeBase extends Block implements Upgradable {

        private UpgradeBase() {
            super(Material.rock);
        }

        @Override
        public SccTier tier() {
            return SccTier.BASIC;
        }

        @Override
        public Block upgradedBlock(SccTier target) {
            return target == SccTier.RED_DWARF ? TARGET : null;
        }
    }

    private static final Block BASE = new UpgradeBase();

    private GravityTestWorld world;
    private GravityTestWorld.PlayerMP player;
    private Watched watched;
    private InventoryWindow inventory;

    @BeforeEach
    void setUp() {
        Gauntlet.clear();
        Gadgets.clear();
        GravityProtection.guard = GravityProtection.FORGE;
        world = GravityTestWorld.create();
        world.floor(63, 14);
        player = world.playerMP("Sync", 0.5D, 64.0D, 0.5D);
        watched = new Watched(player);
        inventory = new InventoryWindow();
        player.inventoryContainer = inventory;
        player.openContainer = watched;
    }

    @AfterEach
    void tearDown() {
        Gauntlet.clear();
        Gadgets.clear();
        GravityProtection.guard = GravityProtection.FORGE;
    }

    private void reset() {
        Gauntlet.clear();
        Gadgets.clear();
        Arrays.fill(player.inventory.mainInventory, null);
        Arrays.fill(player.inventory.armorInventory, null);
        player.inventory.setItemStack(null);
        player.inventory.currentItem = 0;
        player.sneaking = false;
        player.capabilities = new net.minecraft.entity.player.PlayerCapabilities();
        watched.clear();
        inventory.notified = false;
        List<Entity> remove = new ArrayList<Entity>();
        for (Entity entity : world.entities) {
            if (!(entity instanceof EntityPlayer)) {
                remove.add(entity);
            }
        }
        world.entities.removeAll(remove);
    }

    private static ItemStack drill(int tier) {
        ItemStack stack = new ItemStack(new StellarDrillItem(), 1, tier);
        StellarGear.setTier(stack, tier);
        StellarGear.setEnergy(stack, StellarGear.CAPACITY[tier]);
        return stack;
    }

    private static ItemStack blade(int tier) {
        ItemStack stack = new ItemStack(new StellarBladeItem(), 1, tier);
        StellarGear.setTier(stack, tier);
        StellarGear.setEnergy(stack, StellarGear.CAPACITY[tier]);
        return stack;
    }

    private GravityTestWorld.Cow cow() {
        GravityTestWorld.Cow cow = new GravityTestWorld.Cow(world);
        cow.setPosition(2.5D, 64.0D, 2.5D);
        world.entities.add(cow);
        return cow;
    }

    private ItemStack caughtBubble() {
        reset();
        ItemStack lasso = GravityTestWorld.full(GravityTestWorld.LASSO);
        player.inventory.mainInventory[0] = lasso;
        player.inventory.mainInventory[1] = new ItemStack(GravityTestWorld.BUBBLE, 1);
        GravityTestWorld.Cow cow = cow();
        Gauntlet.click(player, cow);
        lasso.getItem()
            .onItemRightClick(lasso, world, player);
        ItemStack filled = player.inventory.mainInventory[1];
        assertNotNull(filled);
        assertTrue(StarBubbleItem.filled(filled));
        return filled.copy();
    }

    private List<Scenario> scenarios() {
        List<Scenario> list = new ArrayList<Scenario>();
        list.add(new Scenario("StarLassoItem", () -> { caughtBubble(); }));
        list.add(new Scenario("StarBubbleItem.release", () -> {
            ItemStack filled = caughtBubble();
            reset();
            filled.stackSize = 2;
            player.inventory.mainInventory[0] = filled;
            assertTrue(StarBubbleItem.release(filled, player, world, 4, 63, 4, 1));
            assertTrue(filled.stackSize == 1);
        }));
        list.add(new Scenario("GravityGauntletItem", () -> {
            reset();
            ItemStack glove = new ItemStack(GravityTestWorld.GAUNTLET);
            ItemStack chest = new ItemStack(new StellarExoItem(GearEffect.Kind.EXO_CHEST), 1, 0);
            StellarGear.setEnergy(chest, 1000);
            player.inventory.mainInventory[0] = glove;
            player.inventory.armorInventory[2] = chest;
            GravityTestWorld.Cow cow = cow();
            Gauntlet.click(player, cow);
            glove.getItem()
                .onItemRightClick(glove, world, player);
            assertTrue(Gauntlet.holding(player));
            assertTrue(StellarGear.energy(chest) < 1000);
        }));
        list.add(new Scenario("GravityGrenadeItem", () -> {
            reset();
            ItemStack stack = new ItemStack(GravityTestWorld.GRENADE, 2);
            player.inventory.mainInventory[0] = stack;
            stack.getItem()
                .onItemRightClick(stack, world, player);
            assertTrue(stack.stackSize == 1);
            assertFalse(
                world.all(GravityGrenadeEntity.class)
                    .isEmpty());
        }));
        list.add(new Scenario("LittleStarItem", () -> {
            reset();
            ItemStack stack = new ItemStack(GravityTestWorld.STAR, 2);
            player.inventory.mainInventory[0] = stack;
            assertTrue(GravityTestWorld.STAR.onItemUse(stack, player, world, 0, 63, 0, 1, 0.5F, 0.5F, 0.5F));
            assertTrue(stack.stackSize == 1);
            assertFalse(
                world.all(LittleStarEntity.class)
                    .isEmpty());
        }));
        list.add(new Scenario("GearActionMessage", () -> {
            reset();
            ItemStack piece = drill(5);
            player.inventory.armorInventory[2] = piece;
            assertTrue(GearActionMessage.apply(player, GearScreens.ARMOR_BASE + 1, StellarGear.ACT_SIZE));
        }));
        list.add(new Scenario("ModuleActionMessage", () -> {
            reset();
            StellarModule module = StellarModule.EFFICIENCY;
            Item previous = GearModules.ITEMS.get(module);
            GearModules.ITEMS.put(module, new StellarModuleItem(module));
            try {
                ItemStack tool = drill(5);
                player.inventory.mainInventory[0] = tool;
                player.inventory.mainInventory[1] = new ItemStack(GearModules.item(module), 1);
                assertTrue(
                    ModuleActionMessage
                        .apply(player, GearScreens.INVENTORY_BASE, ModuleActionMessage.INSTALL, module.ordinal(), 0));
                assertTrue(GearModules.count(tool, module) == 1);
                assertNull(player.inventory.mainInventory[1]);
                int before = watched.calls;
                assertTrue(
                    ModuleActionMessage
                        .apply(player, GearScreens.INVENTORY_BASE, ModuleActionMessage.REMOVE, module.ordinal(), 0));
                assertTrue(GearModules.count(tool, module) == 0);
                assertTrue(watched.calls > before);
            } finally {
                if (previous == null) {
                    GearModules.ITEMS.remove(module);
                } else {
                    GearModules.ITEMS.put(module, previous);
                }
            }
        }));
        list.add(new Scenario("StellarModuleItem", () -> {
            reset();
            StellarModule module = StellarModule.EFFICIENCY;
            Item previous = GearModules.ITEMS.get(module);
            StellarModuleItem item = new StellarModuleItem(module);
            GearModules.ITEMS.put(module, item);
            try {
                ItemStack tool = drill(5);
                ItemStack modules = new ItemStack(item, 1);
                player.inventory.mainInventory[0] = tool;
                player.inventory.mainInventory[1] = modules;
                player.inventory.currentItem = 1;
                player.sneaking = true;
                item.onItemRightClick(modules, world, player);
                assertTrue(GearModules.count(tool, module) == 1);
                player.sneaking = false;
                player.inventory.mainInventory[1] = new ItemStack(item, 1);
                item.onItemRightClick(player.inventory.mainInventory[1], world, player);
                assertTrue(GearModules.count(tool, module) == 0);
            } finally {
                if (previous == null) {
                    GearModules.ITEMS.remove(module);
                } else {
                    GearModules.ITEMS.put(module, previous);
                }
            }
        }));
        list.add(new Scenario("StellarExoItem", () -> {
            reset();
            ItemStack chest = new ItemStack(new StellarExoItem(GearEffect.Kind.EXO_CHEST), 1, 0);
            player.inventory.mainInventory[0] = chest;
            ItemStack result = chest.getItem()
                .onItemRightClick(chest, world, player);
            assertTrue(result != null && result.stackSize <= 0);
            assertNotNull(player.inventory.armorInventory[2]);
        }));
        list.add(new Scenario("StellarDrillItem.onItemUseFirst", () -> {
            reset();
            world.put(2, 64, 2, new io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal(), null);
            ItemStack tool = drill(3);
            player.inventory.mainInventory[0] = tool;
            assertTrue(
                tool.getItem()
                    .onItemUseFirst(tool, player, world, 2, 64, 2, 1, 0.5F, 0.5F, 0.5F));
            assertTrue(GearLink.linked(tool));
        }));
        list.add(new Scenario("StellarBladeItem.onItemUseFirst", () -> {
            reset();
            world.put(2, 64, 2, new io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal(), null);
            ItemStack tool = blade(3);
            player.inventory.mainInventory[0] = tool;
            assertTrue(
                tool.getItem()
                    .onItemUseFirst(tool, player, world, 2, 64, 2, 1, 0.5F, 0.5F, 0.5F));
            assertTrue(GearLink.linked(tool));
        }));
        list.add(new Scenario("StellarBladeItem.onItemRightClick", () -> {
            reset();
            ItemStack tool = blade(3);
            int before = StellarGear.energy(tool);
            player.inventory.mainInventory[0] = tool;
            tool.getItem()
                .onItemRightClick(tool, world, player);
            assertTrue(StellarGear.energy(tool) < before);
        }));
        list.add(new Scenario("BrushPaintHandler", () -> {
            reset();
            ItemStack brush = new ItemStack(new DesignBrushItem());
            DesignBrushItem.setDesign(brush, "porcelain");
            ItemStack tool = drill(3);
            player.inventory.mainInventory[0] = brush;
            player.inventory.mainInventory[1] = tool;
            assertTrue(BrushPaintHandler.handle(player, BrushPaintMessage.ARMOR_SLOTS + 1));
            assertTrue("porcelain".equals(GearDesign.design(tool)));
        }));
        list.add(new Scenario("BrushDesignHandler", () -> {
            reset();
            ItemStack brush = new ItemStack(new DesignBrushItem());
            player.inventory.mainInventory[0] = brush;
            assertTrue(BrushDesignHandler.handle(player, "rose"));
            assertTrue("rose".equals(DesignBrushItem.design(brush)));
        }));
        list.add(new Scenario("StellarPocket.take", () -> {
            reset();
            ItemStack pocket = new ItemStack(new ItemStellarPocket(), 1, 0);
            ItemStack[] contents = new ItemStack[9];
            contents[0] = new ItemStack(GravityTestWorld.STONE_ITEM, 1);
            StellarPocket.setContents(pocket, contents);
            player.inventory.mainInventory[1] = pocket;
            assertTrue(StellarPocket.take(player, pocket, 0));
            assertNotNull(player.inventory.mainInventory[0]);
            assertNull(StellarPocket.contents(pocket)[0]);
        }));
        list.add(new Scenario("StellarPocket.putAway", () -> {
            reset();
            ItemStack pocket = new ItemStack(new ItemStellarPocket(), 1, 0);
            ItemStack hand = new ItemStack(GravityTestWorld.STONE_ITEM, 1);
            player.inventory.mainInventory[0] = hand;
            player.inventory.mainInventory[1] = pocket;
            assertTrue(StellarPocket.putAway(player, pocket));
            assertNull(player.inventory.mainInventory[0]);
            assertTrue(StellarPocket.used(pocket) == 1);
        }));
        list.add(new Scenario("BlockEnergizingSocket", () -> {
            reset();
            TileEntityEnergizingSocket socket = new TileEntityEnergizingSocket();
            BlockEnergizingSocket block = new BlockEnergizingSocket();
            world.put(3, 64, 3, block, socket);
            ItemStack rod = new ItemStack(ROD, 2);
            player.inventory.mainInventory[0] = rod;
            assertTrue(block.onBlockActivated(world, 3, 64, 3, player, 1, 0.5F, 0.5F, 0.5F));
            assertTrue(rod.stackSize == 1);
            assertTrue(socket.rodCount() == 1);
        }));
        list.add(new Scenario("ItemNetworkTool", () -> {
            reset();
            ItemNetworkTool tool = new ItemNetworkTool();
            ItemStack stack = new ItemStack(tool, 1, 0);
            ItemNetworkTool.bind(stack, 0, 2, 64, 2);
            player.inventory.mainInventory[0] = stack;
            player.sneaking = true;
            tool.onItemRightClick(stack, world, player);
            assertNull(tool.boundPos(stack));
        }));
        list.add(new Scenario("ItemSettingsCard", () -> {
            reset();
            ItemStack card = new ItemStack(new ItemSettingsCard(), 1, 0);
            NBTTagCompound container = new NBTTagCompound();
            container.setTag("scc_parts:card", new NBTTagCompound());
            card.setTagCompound(container);
            player.inventory.mainInventory[0] = card;
            player.sneaking = true;
            card.getItem()
                .onItemRightClick(card, world, player);
            assertNull(card.getTagCompound());
        }));
        list.add(new Scenario("ProcessingModules.takeFromPlayer", () -> {
            reset();
            boolean[] bits;
            try {
                Field field = ProcessingModules.class.getDeclaredField("REGISTERED_BITS");
                field.setAccessible(true);
                bits = (boolean[]) field.get(null);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            boolean previous = bits[ProcessingModules.ROUTING];
            bits[ProcessingModules.ROUTING] = true;
            try {
                ItemStack modules = new ItemStack(ProcessingModules.item(ProcessingModules.ROUTING), 2);
                player.inventory.mainInventory[0] = modules;
                assertTrue(ProcessingModules.takeFromPlayer(player, ProcessingModules.ROUTING));
                assertTrue(modules.stackSize == 1);
            } finally {
                bits[ProcessingModules.ROUTING] = previous;
            }
        }));
        list.add(new Scenario("ProcessingModules.giveToPlayer", () -> {
            reset();
            ProcessingModules.giveToPlayer(player, ProcessingModules.ROUTING);
            assertNotNull(ProcessingModules.item(ProcessingModules.ROUTING));
            assertTrue(watched.sent.size() > 0);
        }));
        list.add(new Scenario("TierUpgrades", () -> {
            reset();
            world.put(1, 64, 0, BASE, null);
            ItemStack stack = new ItemStack(TierItems.UPGRADE_BASIC_TO_RED_DWARF, 2);
            player.inventory.mainInventory[0] = stack;
            assertTrue(
                TierUpgrades.useOn(
                    (io.github.miguelsilvaporto.sccport.tier.TierUpgradeItem) TierItems.UPGRADE_BASIC_TO_RED_DWARF,
                    stack,
                    player,
                    world,
                    1,
                    64,
                    0));
            assertTrue(stack.stackSize == 1);
            assertTrue(world.getBlock(1, 64, 0) == TARGET);
        }));
        list.add(new Scenario("BlockNetworkAntenna.link", () -> {
            reset();
            BlockNetworkAntenna block = new BlockNetworkAntenna();
            world.put(2, 64, 2, block, new TileEntityNetworkAntenna());
            ItemStack terminal = new ItemStack(
                new io.github.miguelsilvaporto.sccport.wireless.WirelessTerminalItem(false),
                1);
            player.inventory.mainInventory[0] = terminal;
            assertTrue(block.onBlockActivated(world, 2, 64, 2, player, 1, 0.5F, 0.5F, 0.5F));
            assertNotNull(WirelessLink.read(terminal));
        }));
        list.add(new Scenario("BlockNetworkAntenna.upgrade", () -> {
            reset();
            BlockNetworkAntenna block = new BlockNetworkAntenna();
            TileEntityNetworkAntenna antenna = new TileEntityNetworkAntenna();
            world.put(2, 64, 2, block, antenna);
            ItemStack upgrade = new ItemStack(TierItems.RANGE_UPGRADE, 1);
            player.inventory.mainInventory[0] = upgrade;
            assertTrue(block.onBlockActivated(world, 2, 64, 2, player, 1, 0.5F, 0.5F, 0.5F));
            assertTrue(antenna.range() > 32);
            assertNull(player.inventory.mainInventory[0]);
        }));
        list.add(new Scenario("BlockWirelessTransmitter.upgrade", () -> {
            reset();
            BlockWirelessTransmitter block = new BlockWirelessTransmitter();
            TileEntityWirelessTransmitter transmitter = new TileEntityWirelessTransmitter();
            world.put(2, 64, 2, block, transmitter);
            BlockWirelessReceiver previousReceiver = TerminalMod.wirelessReceiver;
            TerminalMod.wirelessReceiver = new BlockWirelessReceiver();
            try {
                ItemStack upgrade = new ItemStack(TierItems.DIMENSIONAL_UPGRADE, 1);
                player.inventory.mainInventory[0] = upgrade;
                assertTrue(block.onBlockActivated(world, 2, 64, 2, player, 1, 0.5F, 0.5F, 0.5F));
                assertTrue(transmitter.dimensional());
                assertNull(player.inventory.mainInventory[0]);
            } finally {
                TerminalMod.wirelessReceiver = previousReceiver;
            }
        }));
        return list;
    }

    @Test
    void everyListedPlaceThatChangesInventoryTellsTheOpenWindow() {
        for (Scenario scenario : scenarios()) {
            reset();
            int before = watched.calls;
            try {
                scenario.action.run();
                assertTrue(watched.calls > before, scenario.name + " did not tell the open window");
                assertFalse(inventory.notified, scenario.name + " told the inventory window instead of the open one");
            } catch (AssertionError error) {
                throw new AssertionError(scenario.name + ": " + error.getMessage(), error);
            }
        }
    }
}
