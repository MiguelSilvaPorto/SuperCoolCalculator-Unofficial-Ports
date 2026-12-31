package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.gear.GearLink;
import io.github.miguelsilvaporto.sccport.gear.StellarBladeItem;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGearItem;
import io.github.miguelsilvaporto.sccport.proxy.CommonProxy;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.terminal.BlockMonitor;
import io.github.miguelsilvaporto.sccport.terminal.MonitorEvents;
import io.github.miguelsilvaporto.sccport.terminal.MonitorKind;
import io.github.miguelsilvaporto.sccport.terminal.StorageMonitorState;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityMonitor;

/** Client answers that reach no server must not change anything or open anything. */
class ClientUseAnswersTest {

    private static final UUID PLAYER_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");

    private static final class CountingProxy extends CommonProxy {

        int openedControllers;

        @Override
        public void openController(World world, int x, int y, int z) {
            openedControllers++;
        }
    }

    @Test
    void everyModItemOverridingOnItemUseFirstAnswersFalseOnTheClient() throws Exception {
        List<Class<?>> scanned = itemClasses();
        int seen = 0;
        for (Class<?> type : scanned) {
            Method method;
            try {
                method = type.getDeclaredMethod(
                    "onItemUseFirst",
                    ItemStack.class,
                    EntityPlayer.class,
                    World.class,
                    int.class,
                    int.class,
                    int.class,
                    int.class,
                    float.class,
                    float.class,
                    float.class);
            } catch (NoSuchMethodException notOverridden) {
                continue;
            }
            if (!Modifier.isPublic(method.getModifiers())) {
                method.setAccessible(true);
            }
            Item item = instantiate(type);
            if (item == null) {
                continue;
            }
            seen++;
            FakeWorld world = FakeWorld.create();
            world.isRemote = true;
            world.put(2, 64, 2, new BlockStorageTerminal(), 0);
            world.put(3, 64, 2, new BlockCalculatorController(), 0);
            world.put(4, 64, 2, new Block(Material.rock) {}, 0);
            FakePlayer player = FakePlayer.create(world, "Client", PLAYER_ID.toString(), false)
                .at(1.5D, 65.0D, 2.5D);
            for (int x = 2; x <= 4; x++) {
                ItemStack stack = new ItemStack(item, 1, 0);
                Object result = method.invoke(item, stack, player, world, x, 64, 2, 1, 0.5F, 0.5F, 0.5F);
                assertEquals(Boolean.FALSE, result, type.getName() + " answered the client at x=" + x);
                if (item instanceof StellarGearItem) {
                    assertNull(GearLink.link(stack), type.getName() + " changed the gear on the client");
                }
            }
        }
        assertTrue(seen >= 3, "expected the blade, the drill and the wrench, saw " + seen + " items");
    }

    private static List<Class<?>> itemClasses() throws Exception {
        URL location = SccPort.class.getProtectionDomain()
            .getCodeSource()
            .getLocation();
        if (location == null) {
            throw new AssertionError("no location for the mod classes");
        }
        File root;
        try {
            root = new File(location.toURI());
        } catch (URISyntaxException e) {
            root = new File(location.getPath());
        }
        File base = new File(root, "io/github/miguelsilvaporto/sccport");
        List<Class<?>> result = new ArrayList<Class<?>>();
        collectItems(base, "io.github.miguelsilvaporto.sccport", result);
        return result;
    }

    private static void collectItems(File directory, String packageName, List<Class<?>> result) throws Exception {
        File[] children = directory.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (child.isDirectory()) {
                collectItems(child, packageName + "." + child.getName(), result);
            } else if (child.getName()
                .endsWith(".class")
                && !child.getName()
                    .contains("$")) {
                        String name = packageName + "."
                            + child.getName()
                                .substring(
                                    0,
                                    child.getName()
                                        .length() - 6);
                        Class<?> type = Class.forName(name, false, SccPort.class.getClassLoader());
                        if (!type.isInterface() && !Modifier.isAbstract(type.getModifiers())
                            && Item.class.isAssignableFrom(type)) {
                            result.add(type);
                        }
                    }
        }
    }

    private static Item instantiate(Class<?> type) {
        try {
            Constructor<?> constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            return (Item) constructor.newInstance();
        } catch (ReflectiveOperationException noConstructor) {
            try {
                return (Item) SecurityTestSupport.UNSAFE.allocateInstance(type);
            } catch (InstantiationException e) {
                throw new AssertionError("Could not create " + type.getName(), e);
            }
        }
    }

    @Test
    void clientGearLinkLeavesTheStackUntouchedAndAnswersFalse() {
        FakeWorld world = FakeWorld.create();
        world.isRemote = true;
        world.put(2, 64, 2, new BlockStorageTerminal(), 0);
        FakePlayer player = FakePlayer.create(world, "Client", PLAYER_ID.toString(), false);
        ItemStack drill = new ItemStack(new StellarDrillItem(), 1, 0);
        ItemStack blade = new ItemStack(new StellarBladeItem(), 1, 0);
        assertFalse(GearLink.tryLink(drill, world, 2, 64, 2, player));
        assertFalse(GearLink.tryLink(blade, world, 2, 64, 2, player));
        assertNull(GearLink.link(drill));
        assertNull(GearLink.link(blade));
        assertTrue(player.messages.isEmpty());
    }

    @Test
    void serverGearLinkStoresTheLinkSyncsAndSaysSo() {
        FakeWorld world = FakeWorld.create();
        world.isRemote = false;
        world.put(2, 64, 2, new BlockStorageTerminal(), 0);
        FakePlayer player = FakePlayer.create(world, "Server", PLAYER_ID.toString(), false);
        final int[] synced = new int[1];
        player.openContainer = new net.minecraft.inventory.Container() {

            @Override
            public boolean canInteractWith(EntityPlayer p) {
                return true;
            }

            @Override
            public void detectAndSendChanges() {
                synced[0]++;
            }
        };
        ItemStack drill = new ItemStack(new StellarDrillItem(), 1, 0);
        assertTrue(GearLink.tryLink(drill, world, 2, 64, 2, player));
        assertTrue(GearLink.link(drill) != null);
        assertEquals(2, GearLink.link(drill).x);
        assertEquals(64, GearLink.link(drill).y);
        assertEquals(2, GearLink.link(drill).z);
        assertTrue(synced[0] > 0, "held tool was not synced to the client");
        assertTrue(player.actionBars.contains("scc.gear.msg.linked"));
        assertTrue(player.messages.isEmpty());
    }

    @Test
    void controllerDoesNotOpenAClientWindowWhileGearLinks() {
        CountingProxy proxy = new CountingProxy();
        CommonProxy old = SccPort.proxy;
        SccPort.proxy = proxy;
        try {
            FakeWorld world = FakeWorld.create();
            world.isRemote = true;
            BlockCalculatorController block = new BlockCalculatorController();
            world.put(0, 64, 0, block, 0);
            FakePlayer player = FakePlayer.create(world, "Client", PLAYER_ID.toString(), false)
                .at(1.5D, 65.0D, 0.5D);
            player.inventory.currentItem = 0;
            player.inventory.mainInventory[0] = new ItemStack(new StellarBladeItem(), 1, 0);
            assertTrue(block.onBlockActivated(world, 0, 64, 0, player, 1, 0.5F, 0.5F, 0.5F));
            assertEquals(0, proxy.openedControllers, "the client opened the controller while linking gear");
            player.inventory.mainInventory[0] = null;
            assertTrue(block.onBlockActivated(world, 0, 64, 0, player, 1, 0.5F, 0.5F, 0.5F));
            assertEquals(1, proxy.openedControllers, "an empty hand still opens the controller");
        } finally {
            SccPort.proxy = old;
        }
    }

    @Test
    void leftClickingAMonitorWithAWatchDoesNotCancelTheClientEvent() {
        FakeWorld world = FakeWorld.create();
        world.isRemote = true;
        BlockMonitor block = new BlockMonitor(false);
        TileEntityMonitor tile = new TileEntityMonitor(MonitorKind.STORAGE);
        StorageMonitorState state = tile.monitorState();
        state.setWatched(new ItemStack(new Item().setMaxStackSize(64), 1, 0));
        assertTrue(state.hasWatch());
        world.put(0, 64, 0, block, 0, tile);
        FakePlayer player = FakePlayer.create(world, "Client", PLAYER_ID.toString(), false)
            .at(0.5D, 65.0D, 0.5D);
        PlayerInteractEvent event = new PlayerInteractEvent(
            player,
            PlayerInteractEvent.Action.LEFT_CLICK_BLOCK,
            0,
            64,
            0,
            1,
            world);
        new MonitorEvents().onLeftClick(event);
        assertFalse(event.isCanceled(), "client event was cancelled without a server answer");
        assertNotEquals(PlayerInteractEvent.Result.DENY, event.useBlock);
    }
}
