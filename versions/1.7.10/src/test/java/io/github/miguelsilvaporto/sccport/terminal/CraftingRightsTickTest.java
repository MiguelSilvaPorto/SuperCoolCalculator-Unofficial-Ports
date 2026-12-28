package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.load.WorkLoad;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingActionMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingTerminalNetwork;

/** A shift click that continues in later ticks rechecks the Take right before each step. */
class CraftingRightsTickTest {

    private static final UUID OWNER = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final UUID TRUSTED = UUID.fromString("60000000-0000-0000-0000-000000000002");

    private static final class CaptureNetwork extends SimpleNetworkWrapper {

        CaptureNetwork() {
            super("scc_crafting_rights_test");
        }

        @Override
        public void sendTo(IMessage message, EntityPlayerMP player) {}

        @Override
        public void sendToAll(IMessage message) {}
    }

    private ControllerConfig oldConfig;
    private SimpleNetworkWrapper oldSccNetwork;
    private SimpleNetworkWrapper oldTerminalChannel;
    private FakeWorld world;
    private TileEntityCraftingTerminal tile;
    private TileEntityCalculatorController controller;
    private TileEntityChest chest;
    private FakePlayer player;
    private ContainerCraftingTerminal container;
    private Item log;
    private Item planks;

    @BeforeEach
    void setUp() throws Exception {
        WorkLoad.clear();
        WorkLoad.load(null);
        NetworkCache.clear();
        oldConfig = ControllerConfig.get();
        ControllerConfig config = oldConfig.copy();
        config.setSecurity(true);
        ControllerConfig.setGlobal(config);
        CaptureNetwork capture = (CaptureNetwork) io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.UNSAFE
            .allocateInstance(CaptureNetwork.class);
        oldSccNetwork = SccPort.network;
        SccPort.network = capture;
        Field channel = CraftingTerminalNetwork.class.getDeclaredField("channel");
        channel.setAccessible(true);
        oldTerminalChannel = (SimpleNetworkWrapper) channel.get(null);
        channel.set(null, capture);

        log = TerminalTestSupport.registeredItem(64);
        planks = TerminalTestSupport.registeredItem(64);
        world = FakeWorld.create();
        tile = new TileEntityCraftingTerminal();
        world.put(0, 0, 0, new BlockCraftingTerminal(), 0, tile);
        controller = new TileEntityCalculatorController();
        controller.setOwner(OWNER, "Owner");
        world.put(0, 1, 0, new BlockCalculatorController(), 0, controller);
        int east = ForgeDirection.EAST.ordinal();
        world.put(1, 0, 0, new BlockStorageConnector(), east, new TileEntityStorageConnector(east));
        chest = new TileEntityChest();
        world.put(2, 0, 0, world.air, 0, chest);
        for (int slot = 0; slot < 9; slot++) {
            chest.setInventorySlotContents(slot, new ItemStack(log, 64));
        }
        tile.gridState()
            .setStackAndPattern(4, new ItemStack(log, 1));
        player = FakePlayer.create(world, "Trusted", TRUSTED.toString(), false)
            .at(0.5D, 1.0D, 0.5D);
        final CraftingGridLogic.RecipeFinder finder = new CraftingGridLogic.RecipeFinder() {

            private int calls;

            @Override
            public ItemStack result(ItemStack[] grid) {
                if (++calls == 1 || calls == 3) {
                    long until = System.nanoTime() + 4_000_000L;
                    while (System.nanoTime() < until) {
                        // make the first tick's slice run out after one craft
                    }
                }
                return matches(grid) ? new ItemStack(planks, 4) : null;
            }

            @Override
            public CraftingGridLogic.RecipeMatch match(ItemStack[] grid) {
                if (!matches(grid)) {
                    return null;
                }
                return new CraftingGridLogic.RecipeMatch() {

                    @Override
                    public ItemStack result(ItemStack[] g) {
                        return new ItemStack(planks, 4);
                    }

                    @Override
                    public boolean repeatable() {
                        return false;
                    }
                };
            }

            private boolean matches(ItemStack[] grid) {
                if (grid == null) {
                    return false;
                }
                int occupied = 0;
                for (ItemStack stack : grid) {
                    if (stack != null) {
                        occupied++;
                    }
                }
                return occupied == 1 && grid[4] != null && grid[4].getItem() == log;
            }
        };
        final CraftingGridAccess access = new CraftingGridAccess() {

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
        controller.trust(TRUSTED, "Trusted", SccSecurity.Right.TAKE.bit());
        NetworkCache.clear();
    }

    @AfterEach
    void tearDown() throws Exception {
        ControllerConfig.setGlobal(oldConfig);
        Field channel = CraftingTerminalNetwork.class.getDeclaredField("channel");
        channel.setAccessible(true);
        channel.set(null, oldTerminalChannel);
        SccPort.network = oldSccNetwork;
        WorkLoad.clear();
        WorkLoad.load(null);
        NetworkCache.clear();
        io.github.miguelsilvaporto.sccport.order.AvailableServer.reset();
    }

    private int planksInInventory() {
        int total = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = player.inventory.mainInventory[slot];
            if (stack != null && stack.getItem() == planks) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    @Test
    void revokingTakeStopsAShiftClickBeforeTheNextTick() {
        world.time = 0L;
        container.handleCraftingAction(CraftingActionMessage.ACTION_RESULT, -1, 0, true);
        assertTrue(container.hasPendingShiftCraft(), "the shift click finished in one tick too early");
        int crafted = planksInInventory();
        controller.untrust(TRUSTED);
        world.time = 1L;
        container.detectAndSendChanges();
        assertFalse(container.hasPendingShiftCraft(), "the shift click kept going after Take was revoked");
        assertEquals(crafted, planksInInventory(), "a revoked shift click crafted more planks");
    }
}
