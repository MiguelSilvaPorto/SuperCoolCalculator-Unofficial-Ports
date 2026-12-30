package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import sun.misc.Unsafe;

/** Module install/remove paths must never lose or duplicate an item, even with a full inventory. */
class GearModuleActionsTest {

    private static final Unsafe UNSAFE;
    private static final AtomicInteger NEXT_ID = new AtomicInteger(30000);
    private final List<StellarModule> restored = new ArrayList<StellarModule>();
    private final List<Item> previousItems = new ArrayList<Item>();

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @BeforeEach
    void registerModuleItems() {
        for (StellarModule module : StellarModule.values()) {
            restored.add(module);
            previousItems.add(GearModules.ITEMS.get(module));
            if (GearModules.item(module) == null) {
                GearModules.ITEMS.put(module, new StellarModuleItem(module));
            }
        }
    }

    @AfterEach
    void restoreModuleItems() {
        for (int i = 0; i < restored.size(); i++) {
            StellarModule module = restored.get(i);
            Item previous = previousItems.get(i);
            if (previous == null) {
                GearModules.ITEMS.remove(module);
            } else {
                GearModules.ITEMS.put(module, previous);
            }
        }
    }

    /** EntityPlayer subclass allocated with Unsafe; chat and drops are captured without a network. */
    private static final class TestPlayer extends EntityPlayer {

        int chatMessages;
        int drops;
        boolean sneaking;

        private TestPlayer() {
            super(null, null);
        }

        @Override
        public boolean isSneaking() {
            return sneaking;
        }

        @Override
        public void addChatMessage(IChatComponent component) {
            chatMessages++;
        }

        @Override
        public EntityItem entityDropItem(ItemStack stack, float offset) {
            if (stack != null && stack.stackSize > 0) {
                drops++;
            }
            return null;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates(0, 64, 0);
        }

        @Override
        public boolean canCommandSenderUseCommand(int permissionLevel, String command) {
            return false;
        }
    }

    private static final class FakeWorld extends World {

        private int drops;

        private FakeWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static FakeWorld create() {
            try {
                FakeWorld world = (FakeWorld) UNSAFE.allocateInstance(FakeWorld.class);
                world.isRemote = false;
                world.rand = new java.util.Random(7L);
                Field providerField = World.class.getDeclaredField("provider");
                providerField.setAccessible(true);
                providerField.set(world, new WorldProvider() {

                    @Override
                    public String getDimensionName() {
                        return "GearTest";
                    }
                });
                return world;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        protected net.minecraft.world.chunk.IChunkProvider createChunkProvider() {
            return null;
        }

        @Override
        protected int func_152379_p() {
            return 0;
        }

        @Override
        public net.minecraft.entity.Entity getEntityByID(int id) {
            return null;
        }

        @Override
        public boolean spawnEntityInWorld(Entity entity) {
            if (entity instanceof EntityItem && ((EntityItem) entity).getEntityItem() != null
                && ((EntityItem) entity).getEntityItem().stackSize > 0) {
                drops++;
            }
            return true;
        }
    }

    private static TestPlayer player(World world) {
        try {
            TestPlayer player = (TestPlayer) UNSAFE.allocateInstance(TestPlayer.class);
            player.worldObj = world;
            player.inventory = new InventoryPlayer(player);
            player.capabilities = new PlayerCapabilities();
            return player;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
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

    private static int moduleCount(InventoryPlayer inventory, StellarModule module) {
        return GearInventory.count(inventory.mainInventory, GearModules.item(module));
    }

    @Test
    void serverActionInstallsAndRemovesWithoutLossOrDouble() {
        FakeWorld world = FakeWorld.create();
        TestPlayer player = player(world);
        ItemStack tool = drill(5);
        player.inventory.mainInventory[0] = tool;
        player.inventory.mainInventory[1] = new ItemStack(GearModules.item(StellarModule.EFFICIENCY), 2);
        int where = GearScreens.INVENTORY_BASE;

        assertTrue(
            ModuleActionMessage
                .apply(player, where, ModuleActionMessage.INSTALL, StellarModule.EFFICIENCY.ordinal(), 0));
        assertEquals(1, GearModules.count(tool, StellarModule.EFFICIENCY));
        assertEquals(1, player.inventory.mainInventory[1].stackSize);
        assertTrue(
            ModuleActionMessage
                .apply(player, where, ModuleActionMessage.INSTALL, StellarModule.EFFICIENCY.ordinal(), 0));
        assertEquals(2, GearModules.count(tool, StellarModule.EFFICIENCY));
        assertNull(player.inventory.mainInventory[1]);
        assertFalse(
            ModuleActionMessage
                .apply(player, where, ModuleActionMessage.INSTALL, StellarModule.EFFICIENCY.ordinal(), 0),
            "no item left to install");
        assertEquals(2, GearModules.count(tool, StellarModule.EFFICIENCY));

        assertTrue(
            ModuleActionMessage
                .apply(player, where, ModuleActionMessage.REMOVE, StellarModule.EFFICIENCY.ordinal(), 0));
        assertEquals(1, GearModules.count(tool, StellarModule.EFFICIENCY));
        assertEquals(1, moduleCount(player.inventory, StellarModule.EFFICIENCY));
        assertTrue(
            ModuleActionMessage
                .apply(player, where, ModuleActionMessage.REMOVE, StellarModule.EFFICIENCY.ordinal(), 0));
        assertEquals(0, GearModules.count(tool, StellarModule.EFFICIENCY));
        assertEquals(2, moduleCount(player.inventory, StellarModule.EFFICIENCY));
        assertEquals(0, world.drops);
    }

    @Test
    void fullInventoryDropsRemovedModuleInsteadOfLosingIt() {
        FakeWorld world = FakeWorld.create();
        TestPlayer player = player(world);
        ItemStack tool = blade(5);
        assertTrue(GearModules.install(tool, StellarModule.LOOTING));
        assertTrue(GearModules.install(tool, StellarModule.LOOTING));
        player.inventory.mainInventory[0] = tool;
        for (int i = 1; i < player.inventory.mainInventory.length; i++) {
            player.inventory.mainInventory[i] = new ItemStack(new Item(), 64);
        }
        int where = GearScreens.INVENTORY_BASE;
        assertTrue(
            ModuleActionMessage.apply(player, where, ModuleActionMessage.REMOVE, StellarModule.LOOTING.ordinal(), 0));
        assertTrue(
            ModuleActionMessage.apply(player, where, ModuleActionMessage.REMOVE, StellarModule.LOOTING.ordinal(), 0));
        assertEquals(0, GearModules.count(tool, StellarModule.LOOTING));
        assertEquals(0, moduleCount(player.inventory, StellarModule.LOOTING));
        assertEquals(2, world.drops, "both removed modules were dropped, not deleted");
    }

    @Test
    void removingIntoPartialStackMergesUpToTheItemLimitAndDropsOnlyOverflow() {
        FakeWorld world = FakeWorld.create();
        TestPlayer player = player(world);
        ItemStack tool = blade(5);
        for (int i = 0; i < 3; i++) {
            assertTrue(GearModules.install(tool, StellarModule.LOOTING));
        }
        player.inventory.mainInventory[0] = tool;
        player.inventory.mainInventory[1] = new ItemStack(GearModules.item(StellarModule.LOOTING), 15);
        for (int i = 2; i < player.inventory.mainInventory.length; i++) {
            player.inventory.mainInventory[i] = new ItemStack(new Item(), 64);
        }
        assertTrue(
            ModuleActionMessage.apply(
                player,
                GearScreens.INVENTORY_BASE,
                ModuleActionMessage.REMOVE,
                StellarModule.LOOTING.ordinal(),
                0));
        assertEquals(16, player.inventory.mainInventory[1].stackSize);
        assertEquals(2, GearModules.count(tool, StellarModule.LOOTING));
        assertTrue(
            ModuleActionMessage.apply(
                player,
                GearScreens.INVENTORY_BASE,
                ModuleActionMessage.REMOVE,
                StellarModule.LOOTING.ordinal(),
                0));
        assertEquals(16, player.inventory.mainInventory[1].stackSize);
        assertEquals(1, world.drops);
        assertEquals(1, GearModules.count(tool, StellarModule.LOOTING));
    }

    @Test
    void moduleItemRightClickInstallsAndRemovesOneLevelAtATime() {
        FakeWorld world = FakeWorld.create();
        TestPlayer player = player(world);
        ItemStack tool = new ItemStack(new StellarExoItem(GearEffect.Kind.EXO_LEGS), 1, 5);
        StellarGear.setTier(tool, 5);
        StellarGear.setEnergy(tool, StellarGear.CAPACITY[5]);
        ItemStack modules = new ItemStack(GearModules.item(StellarModule.SPEED), 2);
        player.inventory.mainInventory[0] = tool;
        player.inventory.mainInventory[1] = modules;
        player.inventory.currentItem = 1;
        player.sneaking = true;
        StellarModuleItem item = (StellarModuleItem) GearModules.item(StellarModule.SPEED);

        item.onItemRightClick(modules, world, player);
        assertEquals(1, GearModules.count(tool, StellarModule.SPEED));
        assertEquals(1, modules.stackSize);
        item.onItemRightClick(modules, world, player);
        assertEquals(2, GearModules.count(tool, StellarModule.SPEED));
        assertNull(player.inventory.mainInventory[1], "empty module stack is cleared");
        assertTrue(player.chatMessages >= 2);

        player.sneaking = false;
        ItemStack held = new ItemStack(item, 1);
        player.inventory.mainInventory[1] = held;
        player.inventory.currentItem = 1;
        item.onItemRightClick(held, world, player);
        assertEquals(1, GearModules.count(tool, StellarModule.SPEED));
        assertEquals(2, held.stackSize, "removed level returns to the held module stack");
    }

    @Test
    void moduleActionsRejectWrongSlotItemModuleAndAction() {
        TestPlayer player = player(FakeWorld.create());
        player.inventory.mainInventory[0] = drill(1);
        player.inventory.armorInventory[0] = new ItemStack(GearModules.item(StellarModule.FORTUNE), 1);
        assertFalse(ModuleActionMessage.apply(null, GearScreens.INVENTORY_BASE, ModuleActionMessage.INSTALL, 0, 0));
        assertFalse(ModuleActionMessage.apply(player, 1, ModuleActionMessage.INSTALL, 0, 0));
        assertFalse(ModuleActionMessage.apply(player, 99, ModuleActionMessage.INSTALL, 0, 0));
        assertFalse(
            ModuleActionMessage.apply(
                player,
                GearScreens.INVENTORY_BASE,
                ModuleActionMessage.INSTALL,
                StellarModule.LOOTING.ordinal(),
                0));
        assertFalse(
            ModuleActionMessage.apply(
                player,
                GearScreens.INVENTORY_BASE,
                ModuleActionMessage.INSTALL,
                StellarModule.FORTUNE.ordinal(),
                0),
            "module is in armor slot, not main inventory");
        assertFalse(
            ModuleActionMessage.apply(
                player,
                GearScreens.INVENTORY_BASE,
                ModuleActionMessage.LEVEL,
                StellarModule.FORTUNE.ordinal(),
                1),
            "nothing installed");
        assertFalse(
            ModuleActionMessage.apply(player, GearScreens.INVENTORY_BASE, 99, StellarModule.FORTUNE.ordinal(), 0));
        assertFalse(ModuleActionMessage.apply(player, GearScreens.INVENTORY_BASE, ModuleActionMessage.TOGGLE, -1, 0));
    }

    @Test
    void actionMessageRoundTripsAndKeepsAllFields() {
        ByteBuf buf = Unpooled.buffer();
        new ModuleActionMessage(12, ModuleActionMessage.LEVEL, 7, 3).toBytes(buf);
        ModuleActionMessage read = new ModuleActionMessage();
        read.fromBytes(buf);
        assertEquals(12, read.where());
        assertEquals(ModuleActionMessage.LEVEL, read.action());
        assertEquals(7, read.module());
        assertEquals(3, read.value());
        assertEquals(0, buf.readableBytes());
    }

    @Test
    void moduleStateSurvivesStackCopiesAndRemovalOnCopyDoesNotTouchOriginal() {
        ItemStack tool = drill(5);
        assertTrue(GearModules.install(tool, StellarModule.EFFICIENCY));
        assertTrue(GearModules.install(tool, StellarModule.EFFICIENCY));
        assertTrue(GearModules.setLevel(tool, StellarModule.EFFICIENCY, 1));
        ItemStack copied = tool.copy();
        assertEquals(GearModules.entries(tool), GearModules.entries(copied));
        assertTrue(GearModules.remove(copied, StellarModule.EFFICIENCY));
        assertEquals(2, GearModules.count(tool, StellarModule.EFFICIENCY));
        assertEquals(1, GearModules.count(copied, StellarModule.EFFICIENCY));
    }

    @Test
    void giveToMainMergesFillsAndReturnsOnlyTheOverflow() {
        Item item = GearModules.item(StellarModule.EFFICIENCY);
        ItemStack[] main = new ItemStack[2];
        main[0] = new ItemStack(item, 15);
        main[1] = new ItemStack(new Item(), 64);
        ItemStack stack = new ItemStack(item, 4);
        ItemStack leftover = GearInventory.giveToMain(main, stack);
        assertNotNull(leftover);
        assertEquals(3, leftover.stackSize);
        assertEquals(16, main[0].stackSize);
        assertEquals(3, stack.stackSize, "only the moved one was taken from the source stack");

        ItemStack[] room = new ItemStack[3];
        room[0] = new ItemStack(item, 15);
        room[1] = new ItemStack(new Item(), 64);
        ItemStack all = new ItemStack(item, 4);
        assertNull(GearInventory.giveToMain(room, all));
        assertEquals(16, room[0].stackSize);
        assertEquals(3, room[2].stackSize);
        assertEquals(0, all.stackSize);

        ItemStack[] full = new ItemStack[] { new ItemStack(item, 16), new ItemStack(new Item(), 64) };
        ItemStack overflow = GearInventory.giveToMain(full, new ItemStack(item, 1));
        assertNotNull(overflow);
        assertEquals(1, overflow.stackSize);
        assertEquals(16, full[0].stackSize);
    }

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
            throw new IllegalStateException("could not register test item", e);
        }
    }

    @Test
    void moduleStateSurvivesItemStackNbtSaveAndLoad() {
        ItemStack tool = drill(5);
        registerForTests(tool.getItem(), "scc_module_test:drill_" + NEXT_ID.get());
        assertTrue(GearModules.install(tool, StellarModule.EFFICIENCY));
        assertTrue(GearModules.install(tool, StellarModule.EFFICIENCY));
        assertTrue(GearModules.install(tool, StellarModule.LIGHT));
        assertTrue(GearModules.setLevel(tool, StellarModule.EFFICIENCY, 1));
        assertTrue(GearModules.toggle(tool, StellarModule.LIGHT));
        StellarGear.setEnergy(tool, 123456);
        NBTTagCompound tag = new NBTTagCompound();
        tool.writeToNBT(tag);
        ItemStack loaded = ItemStack.loadItemStackFromNBT(tag);
        assertNotNull(loaded);
        assertEquals(5, StellarGear.tier(loaded));
        assertEquals(123456, StellarGear.energy(loaded));
        assertEquals(GearModules.entries(tool), GearModules.entries(loaded));
        assertEquals(2, GearModules.count(loaded, StellarModule.EFFICIENCY));
        assertEquals(1, GearModules.setting(loaded, StellarModule.EFFICIENCY));
        assertFalse(GearModules.on(loaded, StellarModule.LIGHT));
    }

    @Test
    void armorSlotIdsMapHeadToFeetLikeTheOriginal() {
        TestPlayer player = player(FakeWorld.create());
        ItemStack helmet = new ItemStack(new StellarExoItem(GearEffect.Kind.EXO_HELMET), 1, 0);
        ItemStack chest = new ItemStack(new StellarExoItem(GearEffect.Kind.EXO_CHEST), 1, 0);
        ItemStack legs = new ItemStack(new StellarExoItem(GearEffect.Kind.EXO_LEGS), 1, 0);
        ItemStack boots = new ItemStack(new StellarExoItem(GearEffect.Kind.EXO_BOOTS), 1, 0);
        player.inventory.armorInventory[3] = helmet;
        player.inventory.armorInventory[2] = chest;
        player.inventory.armorInventory[1] = legs;
        player.inventory.armorInventory[0] = boots;
        assertTrue(GearScreens.stack(player, 2) == helmet);
        assertTrue(GearScreens.stack(player, 3) == chest);
        assertTrue(GearScreens.stack(player, 4) == legs);
        assertTrue(GearScreens.stack(player, 5) == boots);
    }

    @Test
    void consumeOneClearsAnEmptySlot() {
        Item item = GearModules.item(StellarModule.EFFICIENCY);
        ItemStack[] main = new ItemStack[] { null, new ItemStack(item, 1) };
        assertTrue(GearInventory.consumeOne(main, item));
        assertNull(main[1]);
        assertFalse(GearInventory.consumeOne(main, item));
    }
}
