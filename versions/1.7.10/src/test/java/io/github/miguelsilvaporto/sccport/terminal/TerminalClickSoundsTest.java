package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Collections;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.InventoryStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class TerminalClickSoundsTest {

    private static Item item() {
        return new Item().setMaxStackSize(64);
    }

    private static ItemStack stack(Item item, int size) {
        return new ItemStack(item, size, 0);
    }

    private static ItemKey key(Item item, int damage) {
        return ItemKey.of(new ItemStack(item, 1, damage));
    }

    private static InventoryStore storage(IInventory inventory) {
        return new InventoryStore(Collections.singletonList(inventory));
    }

    @Test
    void protectedOpenTerminalCannotBeStoredFromCursorOrShiftClick() {
        Item terminal = item();
        Item extra = item();
        TestInventory storage = new TestInventory(2);
        TestInventory player = new TestInventory(36);
        ItemStack open = stack(terminal, 1);
        TerminalClicks.Result blocked = TerminalClicks.applyWithSound(
            storage(storage),
            player,
            open,
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, null),
            open);
        assertEquals(TerminalClicks.Sound.NONE, blocked.getSound());
        assertSame(open, blocked.getCursor());
        assertNull(storage.getStackInSlot(0));

        ItemStack storedExtra = TerminalClicks
            .applyWithSound(
                storage(storage),
                player,
                stack(extra, 1),
                TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, null),
                open)
            .getCursor();
        assertNull(storedExtra);
        assertNotNull(storage.getStackInSlot(0));

        player.put(0, open);
        TerminalClicks.Result shiftBlocked = TerminalClicks.applyWithSound(
            storage(storage),
            player,
            null,
            TerminalClick.player(0, TerminalClick.BUTTON_LEFT, true),
            open);
        assertEquals(TerminalClicks.Sound.NONE, shiftBlocked.getSound());
        assertSame(open, player.getStackInSlot(0));
        assertEquals(1, storage.getStackInSlot(0).stackSize);
    }

    @Test
    void takingFromStorageReportsTakenAndFailedTakesReportNone() {
        Item item = item();
        TestInventory storage = new TestInventory(2);
        storage.put(0, stack(item, 10));
        TestInventory player = new TestInventory(36);

        TerminalClicks.Result left = TerminalClicks.applyWithSound(
            storage(storage),
            player,
            null,
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, key(item, 0)));
        assertEquals(TerminalClicks.Sound.TAKEN, left.getSound());
        assertNotNull(left.getCursor());
        storage.put(0, stack(item, 10));

        TerminalClicks.Result right = TerminalClicks.applyWithSound(
            storage(storage),
            player,
            null,
            TerminalClick.storage(TerminalClick.BUTTON_RIGHT, false, key(item, 0)));
        assertEquals(TerminalClicks.Sound.TAKEN, right.getSound());

        TestInventory empty = new TestInventory(1);
        TerminalClicks.Result nothing = TerminalClicks.applyWithSound(
            storage(empty),
            player,
            null,
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, key(item, 0)));
        assertEquals(TerminalClicks.Sound.NONE, nothing.getSound());
        assertNull(nothing.getCursor());
    }

    @Test
    void shiftTakeReportsTakenAndOnlyWhenSomethingMoved() {
        Item item = item();
        Item other = item();
        TestInventory storage = new TestInventory(1);
        storage.put(0, stack(item, 30));
        TestInventory player = new TestInventory(36);
        TerminalClicks.Result moved = TerminalClicks.applyWithSound(
            storage(storage),
            player,
            null,
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, true, key(item, 0)));
        assertEquals(TerminalClicks.Sound.TAKEN, moved.getSound());
        assertNull(moved.getCursor());

        TestInventory fullPlayer = new TestInventory(36);
        for (int slot = 0; slot < 36; slot++) {
            fullPlayer.put(slot, stack(other, 64));
        }
        TestInventory kept = new TestInventory(1);
        kept.put(0, stack(item, 30));
        TerminalClicks.Result blocked = TerminalClicks.applyWithSound(
            storage(kept),
            fullPlayer,
            null,
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, true, key(item, 0)));
        assertEquals(TerminalClicks.Sound.NONE, blocked.getSound());
        assertEquals(30, kept.getStackInSlot(0).stackSize);
    }

    @Test
    void storingFromCursorReportsStoredAndFullStorageReportsNone() {
        Item item = item();
        Item other = item();
        TestInventory storage = new TestInventory(1);
        TestInventory player = new TestInventory(36);

        TerminalClicks.Result stored = TerminalClicks.applyWithSound(
            storage(storage),
            player,
            stack(item, 12),
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, key(item, 0)));
        assertEquals(TerminalClicks.Sound.STORED, stored.getSound());
        assertNull(stored.getCursor());
        assertEquals(12, storage.getStackInSlot(0).stackSize);

        TestInventory full = new TestInventory(1);
        full.put(0, stack(other, 64));
        TerminalClicks.Result none = TerminalClicks.applyWithSound(
            storage(full),
            player,
            stack(item, 5),
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, key(item, 0)));
        assertEquals(TerminalClicks.Sound.NONE, none.getSound());
        assertEquals(5, none.getCursor().stackSize);

        TestInventory partial = new TestInventory(2);
        partial.put(0, stack(other, 60));
        TerminalClicks.Result storedPart = TerminalClicks.applyWithSound(
            storage(partial),
            player,
            stack(item, 5),
            TerminalClick.storage(TerminalClick.BUTTON_RIGHT, false, key(item, 0)));
        assertEquals(TerminalClicks.Sound.STORED, storedPart.getSound());
        assertEquals(4, storedPart.getCursor().stackSize);
    }

    @Test
    void playerShiftClickStoresWithSoundAndOtherPlayerClicksStaySilent() {
        Item item = item();
        Item other = item();
        TestInventory storage = new TestInventory(1);
        TestInventory player = new TestInventory(36);
        player.put(0, stack(item, 10));

        TerminalClicks.Result stored = TerminalClicks
            .applyWithSound(storage(storage), player, null, TerminalClick.player(0, TerminalClick.BUTTON_LEFT, true));
        assertEquals(TerminalClicks.Sound.STORED, stored.getSound());
        assertNull(player.getStackInSlot(0));

        TestInventory full = new TestInventory(1);
        full.put(0, stack(other, 64));
        TestInventory second = new TestInventory(36);
        second.put(0, stack(item, 10));
        TerminalClicks.Result blocked = TerminalClicks
            .applyWithSound(storage(full), second, null, TerminalClick.player(0, TerminalClick.BUTTON_LEFT, true));
        assertEquals(TerminalClicks.Sound.NONE, blocked.getSound());

        TestInventory pickStorage = new TestInventory(1);
        TestInventory pickPlayer = new TestInventory(1);
        pickPlayer.put(0, stack(item, 8));
        TerminalClicks.Result picked = TerminalClicks.applyWithSound(
            storage(pickStorage),
            pickPlayer,
            null,
            TerminalClick.player(0, TerminalClick.BUTTON_LEFT, false));
        assertEquals(TerminalClicks.Sound.NONE, picked.getSound());
        assertEquals(8, picked.getCursor().stackSize);
    }
}
