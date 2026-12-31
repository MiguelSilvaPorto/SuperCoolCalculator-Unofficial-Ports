package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.order.AvailableCodec;
import io.github.miguelsilvaporto.sccport.order.OrderAvailableMessage;
import io.github.miguelsilvaporto.sccport.order.OrderWire;
import io.github.miguelsilvaporto.sccport.order.client.AvailableClient;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.github.miguelsilvaporto.sccport.terminal.TerminalTestSupport;
import sun.misc.Unsafe;

/** The real terminal screen keeps its model for child windows and cleans up only on a real close. */
class GuiTerminalChildTest {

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

    @AfterEach
    void clean() {
        AvailableClient.clear();
        TerminalScreens.clear();
    }

    private static OrderAvailableMessage full(int x, int y, int z, ItemKey key) {
        byte[] data = AvailableCodec.encode(
            new AvailableCodec.Payload(
                true,
                1,
                0,
                Collections.<ItemKey>emptySet(),
                Collections.singleton(key)),
            OrderWire.REGISTRY);
        return new OrderAvailableMessage(x, y, z, 1, 0, 1, data);
    }

    @Test
    void childWindowKeepsTheAvailableSetAndServerContainerAndRealCloseForgetsThem() throws Exception {
        EntityClientPlayerMP player = (EntityClientPlayerMP) UNSAFE.allocateInstance(EntityClientPlayerMP.class);
        player.inventory = new InventoryPlayer(player);
        ContainerTerminal container = new ContainerTerminal(player, 4, 64, 9);
        player.openContainer = container;
        GuiTerminal gui = new GuiTerminal(container, 4, 64, 9);
        Minecraft mc = (Minecraft) UNSAFE.allocateInstance(Minecraft.class);
        mc.thePlayer = player;
        gui.mc = mc;
        // The screen registers itself in initGui; open it here without the full font and language setup.
        TerminalScreens.opened(gui);

        Item item = TerminalTestSupport.registeredItem(64);
        ItemKey key = ItemKey.of(new ItemStack(item, 1, 0));
        AvailableClient.accept(full(4, 64, 9, key));
        assertTrue(AvailableClient.contains(4, 64, 9, key));
        assertSame(gui, TerminalScreens.behind(4, 64, 9));

        // A child window opens over the terminal while its container stays open: this is the onGuiClosed call.
        gui.onGuiClosed();
        assertTrue(AvailableClient.contains(4, 64, 9, key), "the craftable set is not forgotten for a child");
        assertTrue(AvailableClient.hasAnswer(4, 64, 9));
        assertSame(gui, TerminalScreens.behind(4, 64, 9));
        assertTrue(player.openContainer == container, "the open container stays the terminal's");

        // The player really closes the terminal: the container is no longer the open one.
        player.openContainer = null;
        gui.onGuiClosed();
        assertFalse(AvailableClient.hasAnswer(4, 64, 9));
        assertNull(TerminalScreens.behind(4, 64, 9));
        AvailableClient.resetTerminal(4, 64, 9);
        assertEquals(Arrays.asList(key), AvailableClient.keys(4, 64, 9), "the next open shows the remembered set");
    }
}
