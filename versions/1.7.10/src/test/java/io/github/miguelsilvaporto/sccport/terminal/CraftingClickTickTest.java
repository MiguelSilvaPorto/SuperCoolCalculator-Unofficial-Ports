package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.load.WorkLoad;
import io.github.miguelsilvaporto.sccport.order.AvailableServer;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingActionMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingGridSyncMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingTerminalNetwork;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalDeltaMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListMessage;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.vault.TileEntityItemVault;
import io.github.miguelsilvaporto.sccport.vault.VaultKind;
import io.github.miguelsilvaporto.sccport.vault.VaultStorage;
import sun.misc.Unsafe;

/** The list, the grid and the player's inventory change in the same server tick. */
class CraftingClickTickTest {

    private static final Unsafe UNSAFE;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static final class CaptureNetwork extends SimpleNetworkWrapper {

        static final List<IMessage> SENT = new ArrayList<IMessage>();

        CaptureNetwork() {
            super("scc_crafting_click_tick_test");
        }

        @Override
        public void sendTo(IMessage message, EntityPlayerMP player) {
            SENT.add(message);
        }

        @Override
        public void sendToAll(IMessage message) {}
    }

    private static final class FakeWorld extends World {

        private Map<Long, Block> blocks;
        private Map<Long, Integer> metadata;
        private Map<Long, TileEntity> tiles;
        long time;

        private FakeWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static FakeWorld create() {
            try {
                FakeWorld world = (FakeWorld) UNSAFE.allocateInstance(FakeWorld.class);
                world.blocks = new HashMap<Long, Block>();
                world.metadata = new HashMap<Long, Integer>();
                world.tiles = new HashMap<Long, TileEntity>();
                world.isRemote = false;
                return world;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        private static long key(int x, int y, int z) {
            return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
        }

        void put(int x, int y, int z, Block block, int meta, TileEntity tile) {
            long key = key(x, y, z);
            blocks.put(Long.valueOf(key), block);
            metadata.put(Long.valueOf(key), Integer.valueOf(meta));
            if (tile != null) {
                tile.xCoord = x;
                tile.yCoord = y;
                tile.zCoord = z;
                tile.blockType = block;
                tile.setWorldObj(this);
                tiles.put(Long.valueOf(key), tile);
            }
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            return blocks.containsKey(Long.valueOf(key(x, y, z)));
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            Block block = blocks.get(Long.valueOf(key(x, y, z)));
            return block == null ? Blocks.air : block;
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            Integer meta = metadata.get(Long.valueOf(key(x, y, z)));
            return meta == null ? 0 : meta.intValue();
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return tiles.get(Long.valueOf(key(x, y, z)));
        }

        @Override
        public long getTotalWorldTime() {
            return time;
        }

        @Override
        public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {}

        @Override
        protected IChunkProvider createChunkProvider() {
            return null;
        }

        @Override
        protected int func_152379_p() {
            return 0;
        }

        @Override
        public Entity getEntityByID(int id) {
            return null;
        }
    }

    private static final class Fixture {

        final FakeWorld world = FakeWorld.create();
        final TileEntityCraftingTerminal tile = new TileEntityCraftingTerminal();
        final TileEntityChest chest = new TileEntityChest();
        final Item log = TerminalTestSupport.registeredItem(64);
        final Item planks = TerminalTestSupport.registeredItem(64);
        final EntityPlayerMP player;
        final ContainerCraftingTerminal container;
        final boolean slow;

        Fixture(boolean slow) {
            this.slow = slow;
            world.put(0, 0, 0, new BlockCraftingTerminal(), 0, tile);
            world.put(
                1,
                0,
                0,
                new BlockStorageConnector(),
                ForgeDirection.EAST.ordinal(),
                new TileEntityStorageConnector(ForgeDirection.EAST.ordinal()));
            world.put(2, 0, 0, Blocks.air, 0, chest);
            try {
                player = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
            player.worldObj = world;
            player.inventory = new InventoryPlayer(null);
            ItemStack[] main = player.inventory.mainInventory;
            if (!slow) {
                for (int slot = 0; slot < 35; slot++) {
                    main[slot] = new ItemStack(new Item().setMaxStackSize(64), 64);
                }
                main[35] = new ItemStack(planks, 52);
            }
            if (slow) {
                for (int slot = 0; slot < 9; slot++) {
                    chest.setInventorySlotContents(slot, new ItemStack(log, 64));
                }
            } else {
                chest.setInventorySlotContents(0, new ItemStack(log, 10));
            }
            tile.gridState()
                .setStackAndPattern(4, new ItemStack(log, 1));
            CraftingGridLogic.RecipeFinder finder = new CraftingGridLogic.RecipeFinder() {

                @Override
                public ItemStack result(ItemStack[] grid) {
                    return hasLog(grid) ? new ItemStack(planks, 4) : null;
                }

                @Override
                public CraftingGridLogic.RecipeMatch match(ItemStack[] grid) {
                    if (!hasLog(grid)) {
                        return null;
                    }
                    return new CraftingGridLogic.RecipeMatch() {

                        @Override
                        public ItemStack result(ItemStack[] g) {
                            return new ItemStack(planks, 4);
                        }

                        @Override
                        public boolean repeatable() {
                            return !Fixture.this.slow;
                        }
                    };
                }
            };
            CraftingGridAccess access = new CraftingGridAccess() {

                @Override
                public CraftingGridState gridState() {
                    return tile.gridState();
                }

                @Override
                public boolean playerCanUse(EntityPlayer p) {
                    return true;
                }

                @Override
                public void gridChanged() {}
            };
            container = new ContainerCraftingTerminal(
                player,
                world,
                0,
                0,
                0,
                access,
                true,
                finder,
                CraftingGridLogic.NO_LISTENER) {

                @Override
                public boolean canInteractWith(EntityPlayer p) {
                    return true;
                }
            };
            player.openContainer = container;
        }

        private static boolean hasLog(ItemStack[] grid) {
            int count = 0;
            for (ItemStack stack : grid) {
                if (stack != null) {
                    count++;
                }
            }
            return count == 1 && grid[4] != null;
        }

        int planksInInventory() {
            int total = 0;
            for (int slot = 0; slot < 36; slot++) {
                ItemStack stack = player.inventory.mainInventory[slot];
                if (stack != null && stack.getItem() == planks) {
                    total += stack.stackSize;
                }
            }
            return total;
        }

        int logsInChest() {
            int total = 0;
            for (int slot = 0; slot < chest.getSizeInventory(); slot++) {
                ItemStack stack = chest.getStackInSlot(slot);
                if (stack != null && stack.getItem() == log) {
                    total += stack.stackSize;
                }
            }
            return total;
        }
    }

    private CaptureNetwork capture;
    private SimpleNetworkWrapper oldTerminalChannel;
    private SimpleNetworkWrapper oldSccNetwork;

    @BeforeEach
    void setUp() throws Exception {
        WorkLoad.clear();
        WorkLoad.load(null);
        NetworkCache.clear();
        StockLog.clear();
        AvailableServer.reset();
        capture = (CaptureNetwork) UNSAFE.allocateInstance(CaptureNetwork.class);
        CaptureNetwork.SENT.clear();
        oldSccNetwork = SccPort.network;
        SccPort.network = capture;
        Field channel = CraftingTerminalNetwork.class.getDeclaredField("channel");
        channel.setAccessible(true);
        oldTerminalChannel = (SimpleNetworkWrapper) channel.get(null);
        channel.set(null, capture);
    }

    @AfterEach
    void tearDown() throws Exception {
        Field channel = CraftingTerminalNetwork.class.getDeclaredField("channel");
        channel.setAccessible(true);
        channel.set(null, oldTerminalChannel);
        SccPort.network = oldSccNetwork;
        WorkLoad.clear();
        WorkLoad.load(null);
        NetworkCache.clear();
        StockLog.clear();
        AvailableServer.reset();
    }

    /** From play: a held stack drawn over several slots, all the way through the server's window. */
    @Test
    void aDragOverTheGridEndsInTheServersWindow() {
        Fixture fixture = new Fixture(false);
        for (int slot = 0; slot < 9; slot++) {
            fixture.tile.gridState()
                .setStackAndPattern(slot, null);
        }
        fixture.player.inventory.setItemStack(new ItemStack(fixture.planks, 6));
        int chosen = 1 | 1 << 1 | 1 << 3 | 1 << 4 | 1 << 6 | 1 << 8;
        fixture.container.handleCraftingAction(CraftingActionMessage.ACTION_SPREAD, chosen, 0, false);
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = fixture.tile.gridState()
                .stack(slot);
            assertEquals((chosen & 1 << slot) != 0 ? 1 : 0, stack == null ? 0 : stack.stackSize, "slot " + slot);
        }
        assertEquals(null, fixture.player.inventory.getItemStack());
    }

    @Test
    void listGridAndInventoryChangeInTheSameTickAfterAShiftClick() {
        Fixture fixture = new Fixture(false);
        fixture.world.time = 0L;
        // Open the window first, as the player sees it before clicking.
        for (int tick = 0; tick < 40; tick++) {
            fixture.world.time = tick;
            fixture.container.detectAndSendChanges();
        }
        CaptureNetwork.SENT.clear();

        int planksBefore = fixture.planksInInventory();
        long revisionBefore = fixture.tile.gridState()
            .revision();
        fixture.container.handleCraftingAction(CraftingActionMessage.ACTION_RESULT, -1, 0, true);
        // The click is handled and the window is updated in the same server tick.
        fixture.container.detectAndSendChanges();

        int planksAfter = fixture.planksInInventory();
        assertTrue(planksAfter > planksBefore, "the player's inventory changed");
        assertTrue(
            fixture.tile.gridState()
                .revision() >= revisionBefore);
        assertNotNull(fixture.chest.getStackInSlot(0));
        assertTrue(fixture.logsInChest() < 10 || fixture.logsInChest() == 0);
        boolean list = false;
        boolean grid = false;
        for (IMessage message : CaptureNetwork.SENT) {
            if (message instanceof TerminalDeltaMessage || message instanceof TerminalListMessage) {
                list = true;
            }
            if (message instanceof CraftingGridSyncMessage) {
                CraftingGridSyncMessage sync = (CraftingGridSyncMessage) message;
                grid = true;
                assertNotNull(sync.getResult(), "the result slot stays visible");
                assertEquals(
                    fixture.planks,
                    sync.getResult()
                        .getItem());
            }
        }
        assertTrue(list, "the terminal list changed in the same tick");
        assertTrue(grid, "the crafting grid and result changed in the same tick");
        NetworkView view = NetworkCache.view(fixture.world, 0, 0, 0);
        assertEquals(
            Long.valueOf(fixture.logsInChest()),
            view.list()
                .get(ItemKey.of(new ItemStack(fixture.log, 1))));
    }

    @Test
    void slowClickProgressesEveryTickWithTheResultSlotShowingWork() {
        Fixture fixture = new Fixture(true);
        fixture.world.time = 0L;
        fixture.container.detectAndSendChanges();
        fixture.container.detectAndSendChanges();
        fixture.container.detectAndSendChanges();
        CaptureNetwork.SENT.clear();
        NetworkView network = NetworkCache.view(fixture.world, 0, 0, 0);
        // The network is marked as heavy: a click a player waits for must not pause for it.
        for (int i = 0; i < WorkLoad.WINDOW_TICKS; i++) {
            WorkLoad.spent(WorkLoad.Kind.TERMINALS, network, 0, 0, 0, 0, 20_000_000L);
            WorkLoad.tick();
        }
        assertTrue(WorkLoad.pause(network, 1L) > 1L, "network is marked heavy");
        fixture.container.handleCraftingAction(CraftingActionMessage.ACTION_RESULT, -1, 0, true);
        // The first step was done in handleCraftingAction; it is allowed to finish in one go.
        int previous = fixture.planksInInventory();
        int ticks = 0;
        while (fixture.container.hasPendingShiftCraft() && ticks < 200) {
            ticks++;
            fixture.world.time = ticks;
            CaptureNetwork.SENT.clear();
            fixture.container.detectAndSendChanges();
            WorkLoad.spent(WorkLoad.Kind.TERMINALS, network, 0, 0, 0, 0, 60_000_000L);
            WorkLoad.tick();
            int now = fixture.planksInInventory();
            assertTrue(
                now > previous || !fixture.container.hasPendingShiftCraft(),
                "the slow click waited in tick " + ticks);
            boolean gridSync = false;
            for (IMessage message : CaptureNetwork.SENT) {
                if (message instanceof CraftingGridSyncMessage) {
                    CraftingGridSyncMessage sync = (CraftingGridSyncMessage) message;
                    assertNotNull(
                        sync.getResult(),
                        "the result slot shows the work in tick " + ticks
                            + " planks "
                            + now
                            + " grid "
                            + (sync.getGridStack(4) == null ? "empty" : sync.getGridStack(4).stackSize)
                            + " pending "
                            + fixture.container.hasPendingShiftCraft());
                    assertEquals(
                        fixture.planks,
                        sync.getResult()
                            .getItem());
                    gridSync = true;
                }
            }
            if (fixture.container.hasPendingShiftCraft()) {
                assertTrue(gridSync, "grid and result were sent in tick " + ticks);
                assertTrue(now > previous, "inventory changed in tick " + ticks);
            }
            previous = now;
        }
        assertFalse(fixture.container.hasPendingShiftCraft(), "the slow click ended");
        assertTrue(ticks > 2, "the slow path really needed more than two ticks: " + ticks);
        assertEquals(576 * 4, fixture.planksInInventory());
    }

    @Test
    void fiftyThousandKindsChangingEveryTickKeepThePauseAndAClickStillShowsTheSameTick() throws Exception {
        Fixture fixture = new Fixture(false);
        Item filler = TerminalTestSupport.registeredItem(64);
        TileEntityItemVault vault = new TileEntityItemVault(StorageTier.SINGULARITY) {

            @Override
            public void markDirty() {}

            @Override
            protected void updateFillMetadata() {}
        };
        vault.setTierHint(StorageTier.SINGULARITY);
        for (int i = 0; i < 49_999; i++) {
            ItemKey key = ItemKey.of(new ItemStack(filler, 1, i));
            assertNotNull(key);
            assertEquals(
                1L,
                vault.itemStore()
                    .insertKey(key, 1L, false));
        }
        fixture.world.put(0, 1, 0, VaultStorage.block(VaultKind.ITEM, StorageTier.SINGULARITY), 0, vault);
        fixture.world.time = 0L;
        fixture.container.detectAndSendChanges();
        NetworkView network = NetworkCache.view(fixture.world, 0, 0, 0);
        assertNotNull(network);
        assertEquals(
            50_000,
            network.list()
                .size());
        StockLog log = StockLog.of(network);
        assertEquals(1, log.comparisons(), "the first look compares the 50,000 kinds");

        Field pauseField = StockLog.class.getDeclaredField("pauseUntil");
        pauseField.setAccessible(true);
        // The first comparison of 50,000 kinds pauses for a while; pin the end so the test checks
        // the rule itself and not how fast the computer is.
        pauseField.setLong(log, 30L);
        ItemKey toggled = ItemKey.of(new ItemStack(filler, 1, 0));
        boolean removed = false;
        for (long tick = 1L; tick < 30L; tick++) {
            fixture.world.time = tick;
            if (removed) {
                assertEquals(
                    1L,
                    vault.itemStore()
                        .insertKey(toggled, 1L, false));
                removed = false;
            } else {
                assertEquals(
                    1L,
                    vault.itemStore()
                        .extractKey(toggled, 1L, false));
                removed = true;
            }
            long version = network.version();
            network.list();
            assertTrue(network.version() > version, "the stock changes at tick " + tick);
            fixture.container.detectAndSendChanges();
            assertEquals(1, log.comparisons(), "the comparison must wait for the pause, tick " + tick);
        }
        fixture.world.time = 30L;
        fixture.container.detectAndSendChanges();
        assertEquals(2, log.comparisons(), "the comparison runs again after the pause");

        // Finish the first list parts so the messages after the click are the click's delta. Reset
        // the work-load turn each pass so one slow pass cannot starve the drain under heavy load.
        for (int drain = 0; drain < 10_000; drain++) {
            WorkLoad.tick();
            CaptureNetwork.SENT.clear();
            fixture.container.detectAndSendChanges();
            if (CaptureNetwork.SENT.isEmpty()) {
                break;
            }
        }
        assertTrue(CaptureNetwork.SENT.isEmpty(), "the first list was fully sent");

        pauseField.setLong(log, 100L);
        fixture.world.time = 31L;
        CaptureNetwork.SENT.clear();
        int beforeClick = log.comparisons();
        fixture.container.handleCraftingAction(CraftingActionMessage.ACTION_RESULT, -1, 0, true);
        fixture.container.detectAndSendChanges();
        assertEquals(beforeClick + 1, log.comparisons(), "the click's change is compared in the same tick");
        ItemKey logKey = ItemKey.of(new ItemStack(fixture.log, 1));
        long networkLogs = network.count(logKey);
        boolean showedLogChange = false;
        for (IMessage message : CaptureNetwork.SENT) {
            Map<ItemKey, Long> decoded = null;
            if (message instanceof TerminalDeltaMessage) {
                decoded = TerminalItemCodec
                    .decodeDelta(TerminalItemCodec.unpack(((TerminalDeltaMessage) message).getData()));
            } else if (message instanceof TerminalListMessage) {
                decoded = TerminalItemCodec.decode(TerminalItemCodec.unpack(((TerminalListMessage) message).getData()));
            }
            if (decoded != null && decoded.containsKey(logKey)) {
                assertEquals(Long.valueOf(networkLogs), decoded.get(logKey));
                showedLogChange = true;
            }
        }
        assertTrue(showedLogChange, "the click's change reached the terminal in the same tick");
        assertTrue(networkLogs < 10L, "the click took logs from the network");
    }
}
