/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Every menu, every slot click mode, on the server and on the client, keeps the same items.
 */
package io.github.miguelsilvaporto.sccport.container;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;

import org.junit.jupiter.api.Test;

import cofh.api.energy.IEnergyContainerItem;
import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.ContainerConnector;
import io.github.miguelsilvaporto.sccport.breaking.BreakingCalculatorMenu;
import io.github.miguelsilvaporto.sccport.breaking.TileEntityBreakingCalculator;
import io.github.miguelsilvaporto.sccport.crafter.ContainerGreatCrafter;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityGreatCrafter;
import io.github.miguelsilvaporto.sccport.distributor.DistributorContainer;
import io.github.miguelsilvaporto.sccport.distributor.DistributorItems;
import io.github.miguelsilvaporto.sccport.distributor.TileEntityStellarDistributor;
import io.github.miguelsilvaporto.sccport.forge.ContainerStarAnvil;
import io.github.miguelsilvaporto.sccport.forge.ContainerStarForge;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.forge.StarCoreItem;
import io.github.miguelsilvaporto.sccport.forge.TileEntityStarAnvil;
import io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.parts.ConstructorMenu;
import io.github.miguelsilvaporto.sccport.parts.DestructorMenu;
import io.github.miguelsilvaporto.sccport.parts.EmitterMenu;
import io.github.miguelsilvaporto.sccport.parts.InterfaceMenu;
import io.github.miguelsilvaporto.sccport.parts.ItemCollectorMenu;
import io.github.miguelsilvaporto.sccport.parts.NetworkToolMenu;
import io.github.miguelsilvaporto.sccport.parts.RequesterMenu;
import io.github.miguelsilvaporto.sccport.parts.TileEntityDestructor;
import io.github.miguelsilvaporto.sccport.parts.TileEntityInterface;
import io.github.miguelsilvaporto.sccport.processing.CustomRecipeMenu;
import io.github.miguelsilvaporto.sccport.processing.ProcessingCalculatorMenu;
import io.github.miguelsilvaporto.sccport.sky.ContainerSkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.ContainerStarQuarry;
import io.github.miguelsilvaporto.sccport.sky.LensItem;
import io.github.miguelsilvaporto.sccport.sky.QuarryCardItem;
import io.github.miguelsilvaporto.sccport.sky.QuarrySurveyItem;
import io.github.miguelsilvaporto.sccport.sky.TileEntitySkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry;
import io.github.miguelsilvaporto.sccport.terminal.ContainerCalculatorMonitor;
import io.github.miguelsilvaporto.sccport.terminal.ContainerCraftingTerminal;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.github.miguelsilvaporto.sccport.terminal.ContainerWallTerminal;
import io.github.miguelsilvaporto.sccport.terminal.ContainerWirelessTerminal;
import io.github.miguelsilvaporto.sccport.terminal.CraftingGridAccess;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierItems;
import io.github.miguelsilvaporto.sccport.tools.ContainerEnergizingSocket;
import io.github.miguelsilvaporto.sccport.tools.ContainerPocket;
import io.github.miguelsilvaporto.sccport.tools.ItemStellarPocket;
import io.github.miguelsilvaporto.sccport.tools.StellarPocket;
import io.github.miguelsilvaporto.sccport.tools.TileEntityEnergizingSocket;
import io.github.miguelsilvaporto.sccport.tools.ToolsMenu;
import io.github.miguelsilvaporto.sccport.transfer.TransferCalculatorMenu;
import sun.misc.Unsafe;

class ContainerSlotConservationTest {

    private static final Unsafe UNSAFE;
    private static int nextId = 28100;

    private static final Item ANY64 = register(new Item().setMaxStackSize(64), "scc_click_test:any64");
    private static final Item ANY16 = register(new Item().setMaxStackSize(16), "scc_click_test:any16");
    private static final Item ANY1 = register(new Item().setMaxStackSize(1), "scc_click_test:any1");
    private static final Item ROD = register(new TestRod(), "scc_click_test:rod");
    private static final Item GEAR = register(new StellarDrillItem(), "scc_click_test:gear");
    private static final Item CORE = register(new StarCoreItem(SccTier.RED_DWARF), "scc_click_test:core");
    private static final Item LENS = register(new LensItem(SccTier.BASIC), "scc_click_test:lens");
    private static final Item CARD = register(new QuarryCardItem(QuarryCardItem.Kind.VOID), "scc_click_test:card");
    private static final Item SURVEY = register(new QuarrySurveyItem(), "scc_click_test:survey");
    private static final Item POCKET = register(new ItemStellarPocket(), "scc_click_test:pocket");
    private static final class FillBlock extends Block {

        FillBlock() {
            super(Material.rock);
        }
    }

    private static final Block FILL_BLOCK = new FillBlock();
    private static final Item FILL_ITEM = registerBlockItem(FILL_BLOCK, "scc_click_test:fill");

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static final class TestRod extends Item implements IEnergyContainerItem {

        TestRod() {
            setMaxStackSize(64);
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
            return 50000;
        }
    }

    @SuppressWarnings("unchecked")
    private static synchronized Item register(Item item, String name) {
        return register(item, name, nextId++);
    }

    @SuppressWarnings("unchecked")
    private static synchronized Item register(Item item, String name, int id) {
        try {
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            ((Map<String, Item>) objectsField.get(Item.itemRegistry)).put(name, item);
            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ((ObjectIntIdentityMap) idMapField.get(Item.itemRegistry)).func_148746_a(item, id);
            setDelegate(item, name);
            return item;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(name, e);
        }
    }

    @SuppressWarnings("unchecked")
    private static synchronized Item registerBlockItem(Block block, String name) {
        try {
            int id = nextId++;
            block.setBlockName(name);
            Field blockObjects = RegistrySimple.class.getDeclaredField("registryObjects");
            blockObjects.setAccessible(true);
            ((Map<String, Block>) blockObjects.get(Block.blockRegistry)).put(name, block);
            Field blockIds = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            blockIds.setAccessible(true);
            ((ObjectIntIdentityMap) blockIds.get(Block.blockRegistry)).func_148746_a(block, id);
            setDelegate(block, name);
            return register(new ItemBlock(block), name, id);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(name, e);
        }
    }

    private static void setDelegate(Object object, String name) throws ReflectiveOperationException {
        Field delegateField = object instanceof Item ? Item.class.getField("delegate")
            : Block.class.getField("delegate");
        RegistryDelegate.Delegate<?> delegate = (RegistryDelegate.Delegate<?>) delegateField.get(object);
        Field nameField = delegate.getClass()
            .getDeclaredField("name");
        nameField.setAccessible(true);
        nameField.set(delegate, name);
    }

    private static final class Probe {

        final Item item;
        final int count;

        Probe(Item item, int count) {
            this.item = item;
            this.count = count;
        }
    }

    private interface MenuBuilder {

        Container build(TestPlayer player, TestWorld world, boolean client);
    }

    private static final class MenuCase {

        final String name;
        final MenuBuilder builder;
        final Probe[] probes;
        final int lockedIndex;

        MenuCase(String name, MenuBuilder builder, int lockedIndex, Probe... probes) {
            this.name = name;
            this.builder = builder;
            this.probes = probes;
            this.lockedIndex = lockedIndex;
        }
    }

    private static final class TestWorld extends World {

        Map<String, TileEntity> tiles;
        boolean remote;
        int updates;

        private TestWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static TestWorld create(boolean remote) {
            try {
                TestWorld world = (TestWorld) UNSAFE.allocateInstance(TestWorld.class);
                world.tiles = new HashMap<String, TileEntity>();
                world.isRemote = remote;
                world.remote = remote;
                world.rand = new Random(7L);
                Field providerField = World.class.getDeclaredField("provider");
                providerField.setAccessible(true);
                providerField.set(
                    world,
                    new WorldProvider() {

                        @Override
                        public String getDimensionName() {
                            return "ClickTest";
                        }
                    });
                return world;
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }

        void putTile(int x, int y, int z, TileEntity tile) {
            tiles.put(key(x, y, z), tile);
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
            tile.setWorldObj(this);
        }

        private static String key(int x, int y, int z) {
            return x + "," + y + "," + z;
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            return true;
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return tiles.get(key(x, y, z));
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            return null;
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            return 0;
        }

        @Override
        public long getTotalWorldTime() {
            return 0L;
        }

        @Override
        public long getWorldTime() {
            return 0L;
        }

        @Override
        public int getHeight() {
            return 256;
        }

        @Override
        public boolean spawnEntityInWorld(net.minecraft.entity.Entity entity) {
            return true;
        }

        @Override
        public void playSoundEffect(double x, double y, double z, String name, float volume, float pitch) {}

        @Override
        public void markBlockForUpdate(int x, int y, int z) {
            updates++;
        }

        @Override
        public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {}

        @Override
        public boolean canMineBlock(EntityPlayer player, int x, int y, int z) {
            return true;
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
    }

    private static final class TestPlayer extends EntityPlayer {

        List<String> messages;
        List<ItemStack> dropped;
        boolean alive;

        private TestPlayer() {
            super(null, null);
        }

        @Override
        public boolean isEntityAlive() {
            return alive;
        }

        @Override
        public void addChatMessage(IChatComponent component) {
            messages.add(component == null ? "" : component.getUnformattedText());
        }

        @Override
        public net.minecraft.entity.item.EntityItem dropPlayerItemWithRandomChoice(ItemStack stack, boolean trace) {
            if (stack != null) {
                dropped.add(stack);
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

    private static TestPlayer player(TestWorld world) {
        try {
            TestPlayer player = (TestPlayer) UNSAFE.allocateInstance(TestPlayer.class);
            player.worldObj = world;
            player.inventory = new InventoryPlayer(player);
            player.capabilities = new PlayerCapabilities();
            player.capabilities.isCreativeMode = false;
            player.messages = new ArrayList<String>();
            player.dropped = new ArrayList<ItemStack>();
            player.alive = true;
            return player;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ItemStack stack(Probe probe) {
        return stack(probe.item, probe.count);
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    private static long total(Container container, TestPlayer player) {
        long sum = 0L;
        boolean interfaceServer = false;
        if (container instanceof InterfaceMenu) {
            InterfaceMenu menu = (InterfaceMenu) container;
            if (menu.tile() != null) {
                interfaceServer = true;
                for (ItemStack stack : menu.bufferStacks()) {
                    sum += stack == null ? 0 : stack.stackSize;
                }
            }
        }
        int first = interfaceServer ? InterfaceMenu.SLOTS : 0;
        for (int i = first; i < container.inventorySlots.size(); i++) {
            Slot slot = container.getSlot(i);
            ItemStack stack = slot == null ? null : slot.getStack();
            if (stack != null) {
                sum += stack.stackSize;
            }
        }
        ItemStack cursor = player.inventory.getItemStack();
        if (cursor != null) {
            sum += cursor.stackSize;
        }
        for (ItemStack dropped : player.dropped) {
            if (dropped != null) {
                sum += dropped.stackSize;
            }
        }
        return sum;
    }

    private static void seed(TestPlayer player, MenuCase menu) {
        int skip = menu.lockedIndex;
        if (skip >= 0) {
            ItemStack pocket = new ItemStack(POCKET, 1, 0);
            StellarPocket.setSlots(pocket, 9);
            player.inventory.mainInventory[skip] = pocket;
        }
        for (int i = 0; i < 9; i++) {
            if (i == skip) {
                continue;
            }
            Probe probe = menu.probes[i % menu.probes.length];
            player.inventory.mainInventory[i] = stack(probe);
        }
        for (int i = 9; i < 36; i++) {
            if (i == skip) {
                continue;
            }
            if (i >= 9 && i < 21) {
                Probe probe = menu.probes[i % menu.probes.length];
                int count = probe.count == 1 ? 1 : Math.min(probe.count, 64);
                player.inventory.mainInventory[i] = stack(probe.item, count);
            }
        }
    }

    private static ItemStack acceptedStack(Slot slot, MenuCase menu, int preferred) {
        if (preferred >= 0 && preferred < menu.probes.length) {
            Probe probe = menu.probes[preferred];
            ItemStack candidate = stack(probe);
            if (slot.isItemValid(candidate)) {
                return candidate;
            }
        }
        for (Probe probe : menu.probes) {
            ItemStack candidate = stack(probe);
            if (slot.isItemValid(candidate)) {
                return candidate;
            }
            ItemStack one = stack(probe.item, 1);
            if (slot.isItemValid(one)) {
                return one;
            }
        }
        return stack(menu.probes[0]);
    }

    private static ItemStack differentProbe(Slot slot, MenuCase menu, ItemStack notThis) {
        for (Probe probe : menu.probes) {
            if (notThis != null && probe.item == notThis.getItem()) {
                continue;
            }
            ItemStack candidate = stack(probe);
            if (slot.isItemValid(candidate)) {
                return candidate;
            }
            ItemStack one = stack(probe.item, 1);
            if (slot.isItemValid(one)) {
                return one;
            }
        }
        return null;
    }

    private static void click(Container container, TestPlayer player, String where, int slotId, int button, int mode) {
        long before = total(container, player);
        container.slotClick(slotId, button, mode, player);
        long after = total(container, player);
        assertEquals(before, after, where + " slot " + slotId + " button " + button + " mode " + mode);
    }

    private static TestPlayer build(Container[] out, MenuCase menu, boolean client) {
        TestWorld world = TestWorld.create(client);
        TestPlayer player = player(world);
        seed(player, menu);
        out[0] = menu.builder.build(player, world, client);
        return player;
    }

    private static List<MenuCase> menus() {
        List<MenuCase> list = new ArrayList<MenuCase>();
        Probe any64 = new Probe(ANY64, 64);
        Probe any16 = new Probe(ANY16, 16);
        Probe any1 = new Probe(ANY1, 1);
        Probe gear = new Probe(GEAR, 64);
        Probe gearOne = new Probe(GEAR, 1);
        Probe core = new Probe(CORE, 16);
        Probe core64 = new Probe(CORE, 64);
        Probe rod = new Probe(ROD, 64);
        Probe lens = new Probe(LENS, 64);
        Probe card = new Probe(CARD, 1);
        Probe survey = new Probe(SURVEY, 1);
        Probe fill = new Probe(FILL_ITEM, 1);
        Probe work = new Probe(ForgeMaterials.PROTOSTAR_SHELL, 64);
        Probe matter = new Probe(ForgeMaterials.RED_DWARF_EMBER, 64);
        Probe overclock = new Probe(ForgeMaterials.FORGE_OVERCLOCK, 64);
        Probe regulator = new Probe(ForgeMaterials.FORGE_REGULATOR, 64);
        Probe range = new Probe(TierItems.RANGE_UPGRADE, 64);
        Probe fe = new Probe(DistributorItems.FE_MODULE, 64);
        Probe source = new Probe(DistributorItems.SOURCE_MODULE, 64);
        Probe charging = new Probe(DistributorItems.CHARGING_MODULE, 64);

        list.add(
            new MenuCase(
                "Destructor",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        if (!client) {
                            world.putTile(0, 0, 0, new TileEntityDestructor());
                        }
                        return new DestructorMenu(player, world, 0, 0, 0);
                    }
                },
                -1,
                any64,
                gear));
        list.add(
            new MenuCase(
                "BreakingCalculator",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        if (!client) {
                            world.putTile(0, 0, 0, new TileEntityBreakingCalculator());
                        }
                        return new BreakingCalculatorMenu(player, world, 0, 0, 0);
                    }
                },
                -1,
                any64,
                gear));
        list.add(
            new MenuCase(
                "EnergizingSocket",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new ContainerEnergizingSocket(
                            player.inventory,
                            new TileEntityEnergizingSocket(),
                            world,
                            0,
                            0,
                            0);
                    }
                },
                -1,
                rod));
        list.add(
            new MenuCase(
                "StarAnvil",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new ContainerStarAnvil(
                            player.inventory,
                            new TileEntityStarAnvil(),
                            world,
                            0,
                            0,
                            0);
                    }
                },
                -1,
                gear,
                core64));
        list.add(
            new MenuCase(
                "StarForge",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new ContainerStarForge(
                            player.inventory,
                            new TileEntityStarForge(),
                            world,
                            0,
                            0,
                            0);
                    }
                },
                -1,
                work,
                matter,
                overclock,
                regulator));
        list.add(
            new MenuCase(
                "Distributor",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new DistributorContainer(player.inventory, new TileEntityStellarDistributor());
                    }
                },
                -1,
                range,
                fe,
                source,
                charging));
        list.add(
            new MenuCase(
                "SkyHarvester",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new ContainerSkyHarvester(player.inventory, new TileEntitySkyHarvester());
                    }
                },
                -1,
                lens));
        list.add(
            new MenuCase(
                "StarQuarry",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new ContainerStarQuarry(player.inventory, new TileEntityStarQuarry());
                    }
                },
                -1,
                card,
                fill,
                survey));
        list.add(
            new MenuCase(
                "Pocket",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        int locked = 35;
                        if (client) {
                            return new ContainerPocket(player.inventory, 9, locked);
                        }
                        return new ContainerPocket(player.inventory, player.inventory.mainInventory[locked], locked);
                    }
                },
                35,
                any64,
                any16,
                gearOne));
        list.add(
            new MenuCase(
                "Interface",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        if (!client) {
                            world.putTile(0, 0, 0, new TileEntityInterface());
                        }
                        return new InterfaceMenu(player, world, 0, 0, 0);
                    }
                },
                -1,
                any64,
                any16,
                any1));
        list.add(
            new MenuCase(
                "Connector",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new ContainerConnector(player.inventory, world, 0, 0, 0, 0);
                    }
                },
                -1,
                any64));
        list.add(
            new MenuCase(
                "Constructor",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new ConstructorMenu(player, world, 0, 0, 0);
                    }
                },
                -1,
                any64));
        list.add(
            new MenuCase(
                "Emitter",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new EmitterMenu(player, world, 0, 0, 0);
                    }
                },
                -1,
                any64));
        list.add(
            new MenuCase(
                "ItemCollector",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new ItemCollectorMenu(player, world, 0, 0, 0);
                    }
                },
                -1,
                any64));
        list.add(
            new MenuCase(
                "Requester",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new RequesterMenu(player, world, 0, 0, 0);
                    }
                },
                -1,
                any64));
        list.add(
            new MenuCase(
                "NetworkTool",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new NetworkToolMenu();
                    }
                },
                -1,
                any64));
        list.add(
            new MenuCase(
                "ToolsMenu",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new ToolsMenu();
                    }
                },
                -1,
                any64));
        list.add(
            new MenuCase(
                "GreatCrafter",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new ContainerGreatCrafter(
                            player,
                            new TileEntityGreatCrafter(),
                            world,
                            0,
                            0,
                            0);
                    }
                },
                -1,
                any64));
        list.add(
            new MenuCase(
                "CustomRecipe",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new CustomRecipeMenu(player, world, 0, 0, 0);
                    }
                },
                -1,
                any64));
        list.add(
            new MenuCase(
                "ProcessingCalculator",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new ProcessingCalculatorMenu(player, world, 0, 0, 0);
                    }
                },
                -1,
                any64));
        list.add(
            new MenuCase(
                "TransferCalculator",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new TransferCalculatorMenu(player, world, 0, 0, 0);
                    }
                },
                -1,
                any64));
        list.add(
            new MenuCase(
                "CalculatorMonitor",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new ContainerCalculatorMonitor(player, world, 0, 0, 0, -1);
                    }
                },
                -1,
                any64));
        list.add(
            new MenuCase(
                "Terminal",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new ContainerTerminal(player, world, 0, 0, 0, !client);
                    }
                },
                -1,
                any64));
        list.add(
            new MenuCase(
                "CraftingTerminal",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new ContainerCraftingTerminal(
                            player,
                            world,
                            0,
                            0,
                            0,
                            (CraftingGridAccess) null,
                            !client);
                    }
                },
                -1,
                any64));
        list.add(
            new MenuCase(
                "WallTerminal",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new ContainerWallTerminal(player, world, 0, 0, 0, -1, !client);
                    }
                },
                -1,
                any64));
        list.add(
            new MenuCase(
                "WirelessTerminal",
                new MenuBuilder() {

                    @Override
                    public Container build(TestPlayer player, TestWorld world, boolean client) {
                        return new ContainerWirelessTerminal(player, world, 0, 0, 0, false, !client);
                    }
                },
                -1,
                any64));
        return list;
    }

    @Test
    void everyMenuKeepsEveryItemOnEveryClickOnServerAndClient() {
        List<MenuCase> menus = menus();
        for (MenuCase menu : menus) {
            for (int side = 0; side < 2; side++) {
                boolean client = side == 1;
                String sideName = client ? "client" : "server";
                String prefix = menu.name + " " + sideName;
                Container[] box = new Container[1];

                // Mode 0: placing, merging and swapping with a cursor over every slot.
                TestPlayer player = build(box, menu, client);
                Container container = box[0];
                for (int slotId = 0; slotId < container.inventorySlots.size(); slotId++) {
                    Slot slot = container.getSlot(slotId);
                    ItemStack cursor = acceptedStack(slot, menu, slotId % menu.probes.length);
                    boolean wasEmpty = !slot.getHasStack();
                    for (int button = 0; button <= 1; button++) {
                        player.inventory.setItemStack(cursor.copy());
                        click(container, player, prefix, slotId, button, 0);
                        if (wasEmpty && button == 0 && slot.getHasStack() && slot.getStack().getItem() == cursor.getItem()) {
                            int cap = Math.min(slot.getSlotStackLimit(), cursor.getMaxStackSize());
                            assertTrue(
                                slot.getStack().stackSize <= cap,
                                prefix + " mode 0 overfilled slot " + slotId + " to " + slot.getStack().stackSize
                                    + " cap " + cap);
                        }
                    }
                }

                // Mode 1: shift-click transfer.
                player = build(box, menu, client);
                container = box[0];
                for (int slotId = 0; slotId < container.inventorySlots.size(); slotId++) {
                    for (int button = 0; button <= 1; button++) {
                        click(container, player, prefix, slotId, button, 1);
                    }
                }

                // Mode 2: number keys against every slot and hotbar button.
                player = build(box, menu, client);
                container = box[0];
                for (int slotId = 0; slotId < container.inventorySlots.size(); slotId++) {
                    Slot slot = container.getSlot(slotId);
                    for (int button = 0; button < 9; button++) {
                        ItemStack before = slot.getStack();
                        boolean wasEmpty = before == null;
                        ItemStack hotbar = player.inventory.mainInventory[button];
                        if (wasEmpty && hotbar != null && slot.isItemValid(hotbar)) {
                            click(container, player, prefix, slotId, button, 2);
                            if (slot.getHasStack()) {
                                int cap = Math.min(slot.getSlotStackLimit(), hotbar.getMaxStackSize());
                                assertTrue(
                                    slot.getStack().stackSize <= cap,
                                    prefix + " mode 2 overfilled slot " + slotId + " to " + slot.getStack().stackSize
                                        + " cap " + cap);
                            }
                        } else {
                            click(container, player, prefix, slotId, button, 2);
                        }
                    }
                }

                // Mode 3: creative pick (survival player: nothing changes).
                player = build(box, menu, client);
                container = box[0];
                for (int slotId = 0; slotId < container.inventorySlots.size(); slotId++) {
                    click(container, player, prefix, slotId, 0, 3);
                }

                // Mode 4: drop key.
                player = build(box, menu, client);
                container = box[0];
                for (int slotId = 0; slotId < container.inventorySlots.size(); slotId++) {
                    click(container, player, prefix, slotId, 0, 4);
                    click(container, player, prefix, slotId, 1, 4);
                }

                // Mode 5: drag start, add and release.
                for (int startButton : new int[] { 0, 4 }) {
                    player = build(box, menu, client);
                    container = box[0];
                    player.inventory.setItemStack(stack(menu.probes[0]));
                    click(container, player, prefix, 0, startButton, 5);
                    for (int slotId = 0; slotId < container.inventorySlots.size(); slotId++) {
                        click(container, player, prefix, slotId, 1, 5);
                    }
                    click(container, player, prefix, 0, 2, 5);
                }

                // Mode 6: double click collects matching stacks into the cursor.
                player = build(box, menu, client);
                container = box[0];
                for (int slotId = 0; slotId < container.inventorySlots.size(); slotId++) {
                    Slot slot = container.getSlot(slotId);
                    ItemStack cursor = slot.getHasStack() ? stack(slot.getStack().getItem(), 1)
                        : stack(menu.probes[slotId % menu.probes.length]);
                    player.inventory.setItemStack(cursor);
                    click(container, player, prefix, slotId, 0, 6);
                    player.inventory.setItemStack(cursor.copy());
                    click(container, player, prefix, slotId, 1, 6);
                }
                int emptySlot = -1;
                int filledSlot = -1;
                for (int slotId = 0; slotId < container.inventorySlots.size(); slotId++) {
                    Slot slot = container.getSlot(slotId);
                    if (!slot.getHasStack() && emptySlot < 0) {
                        emptySlot = slotId;
                    }
                    if (slot.canTakeStack(player) && slot.getHasStack() && filledSlot < 0) {
                        filledSlot = slotId;
                    }
                }
                if (emptySlot >= 0 && filledSlot >= 0) {
                    ItemStack sample = container.getSlot(filledSlot)
                        .getStack();
                    player.inventory.setItemStack(stack(sample.getItem(), 1));
                    click(container, player, prefix + " double", emptySlot, 0, 6);
                }

                // Swapping with occupied slots and a full sweep of all modes on a prefilled menu.
                for (int slotId = 0; slotId < container.inventorySlots.size(); slotId++) {
                    player = build(box, menu, client);
                    container = box[0];
                    Slot slot = container.getSlot(slotId);
                    if (slot.inventory == player.inventory) {
                        continue;
                    }
                    ItemStack one = acceptedStack(slot, menu, slotId % menu.probes.length);
                    one.stackSize = 1;
                    if (!slot.isItemValid(one)) {
                        continue;
                    }
                    slot.putStack(one.copy());
                    ItemStack other = differentProbe(slot, menu, one);
                    if (other != null) {
                        player.inventory.setItemStack(other.copy());
                        click(container, player, prefix + " swap", slotId, 0, 0);
                        player.inventory.setItemStack(other.copy());
                        click(container, player, prefix + " swapRight", slotId, 1, 0);
                    }
                    for (int button = 0; button < 9; button++) {
                        if (slot.getStack() == null) {
                            slot.putStack(one.copy());
                        }
                        click(container, player, prefix + " occupied key", slotId, button, 2);
                    }
                    if (slot.getStack() == null) {
                        slot.putStack(one.copy());
                    }
                    player.inventory.setItemStack(one.copy());
                    click(container, player, prefix + " collect", slotId, 0, 6);
                }
            }
        }
    }
}
