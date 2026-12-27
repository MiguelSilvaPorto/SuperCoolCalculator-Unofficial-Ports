package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

class TerminalClicksTest {

    @Test
    void leftClickWithEmptyCursorTakesUpToOneStack() {
        Item item = item();
        TestInventory storage = new TestInventory(3);
        storage.put(0, stack(item, 40));
        storage.put(1, stack(item, 40));
        TestInventory player = new TestInventory(36);

        ItemStack cursor = TerminalClicks.apply(
            storage(storage),
            player,
            null,
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, key(item, 0)));

        assertNotNull(cursor);
        assertEquals(64, cursor.stackSize);
        assertStackEquals(stack(item, 64), cursor);
        assertNull(storage.getStackInSlot(0));
        assertStackEquals(stack(item, 16), storage.getStackInSlot(1));
        assertNull(player.getStackInSlot(0));

        TestInventory small = new TestInventory(1);
        small.put(0, stack(item, 10));
        ItemStack smallCursor = TerminalClicks
            .apply(storage(small), player, null, TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, key(item, 0)));
        assertStackEquals(stack(item, 10), smallCursor);
        assertNull(small.getStackInSlot(0));
    }

    @Test
    void rightClickWithEmptyCursorTakesHalfRoundedUpUpToOneStack() {
        Item item = item();
        TestInventory player = new TestInventory(36);

        TestInventory full = new TestInventory(1);
        full.put(0, stack(item, 64));
        ItemStack fullCursor = TerminalClicks
            .apply(storage(full), player, null, TerminalClick.storage(TerminalClick.BUTTON_RIGHT, false, key(item, 0)));
        assertStackEquals(stack(item, 32), fullCursor);
        assertStackEquals(stack(item, 32), full.getStackInSlot(0));

        TestInventory five = new TestInventory(1);
        five.put(0, stack(item, 5));
        ItemStack fiveCursor = TerminalClicks
            .apply(storage(five), player, null, TerminalClick.storage(TerminalClick.BUTTON_RIGHT, false, key(item, 0)));
        assertStackEquals(stack(item, 3), fiveCursor);
        assertStackEquals(stack(item, 2), five.getStackInSlot(0));

        TestInventory one = new TestInventory(1);
        one.put(0, stack(item, 1));
        ItemStack oneCursor = TerminalClicks
            .apply(storage(one), player, null, TerminalClick.storage(TerminalClick.BUTTON_RIGHT, false, key(item, 0)));
        assertStackEquals(stack(item, 1), oneCursor);
        assertNull(one.getStackInSlot(0));

        TestInventory many = new TestInventory(2);
        many.put(0, stack(item, 64));
        many.put(1, stack(item, 36));
        ItemStack manyCursor = TerminalClicks
            .apply(storage(many), player, null, TerminalClick.storage(TerminalClick.BUTTON_RIGHT, false, key(item, 0)));
        assertStackEquals(stack(item, 32), manyCursor);
        assertStackEquals(stack(item, 32), many.getStackInSlot(0));
        assertStackEquals(stack(item, 36), many.getStackInSlot(1));
    }

    @Test
    void shiftLeftWithEmptyCursorMovesUpToOneStackToPlayerInventory() {
        Item item = item();
        TestInventory storage = new TestInventory(2);
        storage.put(0, stack(item, 64));
        storage.put(1, stack(item, 36));
        TestInventory player = new TestInventory(36);

        ItemStack cursor = TerminalClicks.apply(
            storage(storage),
            player,
            null,
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, true, key(item, 0)));

        assertNull(cursor);
        assertStackEquals(stack(item, 64), player.getStackInSlot(0));
        assertStackEquals(stack(item, 36), storage.getStackInSlot(1));
        assertNull(storage.getStackInSlot(0));

        TestInventory singleStorage = new TestInventory(1);
        singleStorage.put(0, stack(item, 30));
        TestInventory emptyPlayer = new TestInventory(36);
        TerminalClicks.apply(
            storage(singleStorage),
            emptyPlayer,
            null,
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, true, key(item, 0)));
        assertStackEquals(stack(item, 30), emptyPlayer.getStackInSlot(0));
        assertNull(singleStorage.getStackInSlot(0));
    }

    @Test
    void shiftLeftLeavesWhatDoesNotFitInStorage() {
        Item item = item();
        Item other = item();
        TestInventory storage = new TestInventory(1);
        storage.put(0, stack(item, 30));
        TestInventory player = new TestInventory(36);
        for (int slot = 0; slot < 35; slot++) {
            player.put(slot, stack(other, 64));
        }
        player.put(35, stack(item, 54));

        ItemStack cursor = TerminalClicks.apply(
            storage(storage),
            player,
            null,
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, true, key(item, 0)));

        assertNull(cursor);
        assertStackEquals(stack(item, 64), player.getStackInSlot(35));
        assertStackEquals(stack(item, 20), storage.getStackInSlot(0));

        TestInventory fullPlayer = new TestInventory(36);
        for (int slot = 0; slot < 36; slot++) {
            fullPlayer.put(slot, stack(other, 64));
        }
        TestInventory fullStorage = new TestInventory(1);
        fullStorage.put(0, stack(item, 30));
        ItemStack[] playerBefore = fullPlayer.snapshot();
        TerminalClicks.apply(
            storage(fullStorage),
            fullPlayer,
            null,
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, true, key(item, 0)));
        assertStackEquals(stack(item, 30), fullStorage.getStackInSlot(0));
        assertInventoryEquals(playerBefore, fullPlayer);
    }

    @Test
    void leftClickWithCursorStoresAll() {
        Item item = item();
        TestInventory storage = new TestInventory(2);
        TestInventory player = new TestInventory(36);

        ItemStack cursor = TerminalClicks.apply(
            storage(storage),
            player,
            stack(item, 20),
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, null));
        assertNull(cursor);
        assertStackEquals(stack(item, 20), storage.getStackInSlot(0));

        TestInventory partial = new TestInventory(2);
        partial.put(0, stack(item, 30));
        ItemStack partialCursor = TerminalClicks.apply(
            storage(partial),
            player,
            stack(item, 50),
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, null));
        assertNull(partialCursor);
        assertStackEquals(stack(item, 64), partial.getStackInSlot(0));
        assertStackEquals(stack(item, 16), partial.getStackInSlot(1));

        TestInventory full = new TestInventory(1);
        full.put(0, stack(item(), 64));
        ItemStack[] before = full.snapshot();
        ItemStack fullCursor = TerminalClicks.apply(
            storage(full),
            player,
            stack(item, 20),
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, null));
        assertStackEquals(stack(item, 20), fullCursor);
        assertInventoryEquals(before, full);

        TestInventory noRoom = new TestInventory(2);
        noRoom.put(0, stack(item, 60));
        noRoom.put(1, stack(item(), 64));
        ItemStack noRoomCursor = TerminalClicks.apply(
            storage(noRoom),
            player,
            stack(item, 10),
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, null));
        assertStackEquals(stack(item, 6), noRoomCursor);
        assertStackEquals(stack(item, 64), noRoom.getStackInSlot(0));
    }

    @Test
    void rightClickWithCursorStoresOne() {
        Item item = item();
        TestInventory storage = new TestInventory(2);
        TestInventory player = new TestInventory(36);

        ItemStack cursor = TerminalClicks.apply(
            storage(storage),
            player,
            stack(item, 10),
            TerminalClick.storage(TerminalClick.BUTTON_RIGHT, false, null));
        assertStackEquals(stack(item, 9), cursor);
        assertStackEquals(stack(item, 1), storage.getStackInSlot(0));

        ItemStack oneCursor = TerminalClicks.apply(
            storage(storage),
            player,
            stack(item, 1),
            TerminalClick.storage(TerminalClick.BUTTON_RIGHT, false, null));
        assertNull(oneCursor);
        assertStackEquals(stack(item, 2), storage.getStackInSlot(0));

        TestInventory full = new TestInventory(1);
        full.put(0, stack(item(), 64));
        ItemStack[] before = full.snapshot();
        ItemStack fullCursor = TerminalClicks.apply(
            storage(full),
            player,
            stack(item, 10),
            TerminalClick.storage(TerminalClick.BUTTON_RIGHT, false, null));
        assertStackEquals(stack(item, 10), fullCursor);
        assertInventoryEquals(before, full);

        TestInventory nearFull = new TestInventory(2);
        nearFull.put(0, stack(item, 63));
        nearFull.put(1, stack(item(), 64));
        ItemStack nearFullCursor = TerminalClicks.apply(
            storage(nearFull),
            player,
            stack(item, 10),
            TerminalClick.storage(TerminalClick.BUTTON_RIGHT, false, null));
        assertStackEquals(stack(item, 9), nearFullCursor);
        assertStackEquals(stack(item, 64), nearFull.getStackInSlot(0));
    }

    @Test
    void shiftClickInPlayerInventoryStoresThatStack() {
        Item item = item();
        Item other = item();
        TestInventory storage = new TestInventory(2);
        TestInventory player = new TestInventory(36);
        player.put(4, stack(item, 30));

        ItemStack cursor = TerminalClicks
            .apply(storage(storage), player, stack(other, 5), TerminalClick.player(4, TerminalClick.BUTTON_LEFT, true));

        assertStackEquals(stack(other, 5), cursor);
        assertNull(player.getStackInSlot(4));
        assertStackEquals(stack(item, 30), storage.getStackInSlot(0));

        TestInventory partialStorage = new TestInventory(2);
        partialStorage.put(0, stack(item, 50));
        partialStorage.put(1, stack(other, 64));
        TestInventory player2 = new TestInventory(36);
        player2.put(0, stack(item, 40));
        TerminalClicks
            .apply(storage(partialStorage), player2, null, TerminalClick.player(0, TerminalClick.BUTTON_LEFT, true));
        assertStackEquals(stack(item, 64), partialStorage.getStackInSlot(0));
        assertStackEquals(stack(item, 26), player2.getStackInSlot(0));

        TestInventory fullStorage = new TestInventory(1);
        fullStorage.put(0, stack(other, 64));
        TestInventory player3 = new TestInventory(36);
        player3.put(0, stack(item, 30));
        ItemStack[] storageBefore = fullStorage.snapshot();
        TerminalClicks
            .apply(storage(fullStorage), player3, null, TerminalClick.player(0, TerminalClick.BUTTON_RIGHT, true));
        assertStackEquals(stack(item, 30), player3.getStackInSlot(0));
        assertInventoryEquals(storageBefore, fullStorage);
    }

    @Test
    void stackSizeOneItemsMoveOneAtATime() {
        Item single = singleItem();
        TestInventory storage = new TestInventory(3);
        storage.put(0, stack(single, 1));
        storage.put(1, stack(single, 1));
        storage.put(2, stack(single, 1));
        TestInventory player = new TestInventory(36);
        ItemKey target = key(single, 0);

        ItemStack cursor = TerminalClicks
            .apply(storage(storage), player, null, TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, target));
        assertStackEquals(stack(single, 1), cursor);
        assertEquals(
            2,
            StorageLogic.list(storage(storage))
                .get(target)
                .longValue());

        cursor = TerminalClicks
            .apply(storage(storage), player, cursor, TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, target));
        assertNull(cursor);
        assertEquals(
            3,
            StorageLogic.list(storage(storage))
                .get(target)
                .longValue());

        storage = new TestInventory(2);
        storage.put(0, stack(single, 1));
        storage.put(1, stack(single, 1));
        cursor = TerminalClicks
            .apply(storage(storage), player, null, TerminalClick.storage(TerminalClick.BUTTON_RIGHT, false, target));
        assertStackEquals(stack(single, 1), cursor);
        assertEquals(
            1,
            StorageLogic.list(storage(storage))
                .get(target)
                .longValue());

        storage = new TestInventory(2);
        storage.put(0, stack(single, 1));
        storage.put(1, stack(single, 1));
        cursor = TerminalClicks
            .apply(storage(storage), player, null, TerminalClick.storage(TerminalClick.BUTTON_LEFT, true, target));
        assertNull(cursor);
        assertStackEquals(stack(single, 1), player.getStackInSlot(0));
        assertEquals(
            1,
            StorageLogic.list(storage(storage))
                .get(target)
                .longValue());

        storage = new TestInventory(1);
        cursor = TerminalClicks.apply(
            storage(storage),
            player,
            stack(single, 1),
            TerminalClick.storage(TerminalClick.BUTTON_RIGHT, false, null));
        assertNull(cursor);
        assertStackEquals(stack(single, 1), storage.getStackInSlot(0));

        TestInventory player2 = new TestInventory(36);
        player2.put(7, stack(single, 1));
        TerminalClicks.apply(
            storage(new TestInventory(1)),
            player2,
            null,
            TerminalClick.player(7, TerminalClick.BUTTON_LEFT, true));
        assertNull(player2.getStackInSlot(7));
    }

    @Test
    void keepsNbtAndDamageApart() {
        Item item = item();
        TestInventory storage = new TestInventory(6);
        storage.put(0, stack(item, 20));
        storage.put(1, stack(item, 12, 2));
        storage.put(2, tagged(stack(item, 9), 1));
        storage.put(3, tagged(stack(item, 9), 2));
        TestInventory player = new TestInventory(36);

        ItemStack cursor = TerminalClicks.apply(
            storage(storage),
            player,
            null,
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, key(tagged(stack(item, 1), 1))));
        assertNotNull(cursor);
        assertEquals(9, cursor.stackSize);
        assertEquals(0, cursor.getItemDamage());
        assertEquals(1, cursor.stackTagCompound.getInteger("v"));
        assertNull(storage.getStackInSlot(2));
        assertStackEquals(stack(item, 20), storage.getStackInSlot(0));
        assertStackEquals(stack(item, 12, 2), storage.getStackInSlot(1));
        assertEquals(2, storage.getStackInSlot(3).stackTagCompound.getInteger("v"));

        ItemStack damagedCursor = TerminalClicks.apply(
            storage(storage),
            player,
            null,
            TerminalClick.storage(TerminalClick.BUTTON_RIGHT, false, key(stack(item, 1, 2))));
        assertNotNull(damagedCursor);
        assertEquals(6, damagedCursor.stackSize);
        assertEquals(2, damagedCursor.getItemDamage());
        assertStackEquals(stack(item, 6, 2), storage.getStackInSlot(1));

        ItemStack mergeCursor = TerminalClicks.apply(
            storage(storage),
            player,
            tagged(stack(item, 5), 2),
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, null));
        assertNull(mergeCursor);
        assertStackEquals(tagged(stack(item, 14), 2), storage.getStackInSlot(3));
        assertStackEquals(stack(item, 20), storage.getStackInSlot(0));
        assertStackEquals(stack(item, 6, 2), storage.getStackInSlot(1));
        assertNull(storage.getStackInSlot(2));

        player.put(5, tagged(stack(item, 7, 2), 3));
        TerminalClicks.apply(storage(storage), player, null, TerminalClick.player(5, TerminalClick.BUTTON_LEFT, true));
        assertNull(player.getStackInSlot(5));
        int storedSlot = -1;
        for (int slot = 0; slot < 6; slot++) {
            ItemStack stored = storage.getStackInSlot(slot);
            if (stored != null && stored.stackTagCompound != null && stored.stackTagCompound.getInteger("v") == 3) {
                storedSlot = slot;
            }
        }
        assertTrue(storedSlot >= 0, "tagged stack was not stored");
        assertEquals(
            2,
            storage.getStackInSlot(storedSlot)
                .getItemDamage());

        ItemStack retrieved = TerminalClicks.apply(
            storage(storage),
            player,
            null,
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, key(tagged(stack(item, 1, 2), 3))));
        assertNotNull(retrieved);
        assertEquals(7, retrieved.stackSize);
        assertEquals(2, retrieved.getItemDamage());
        assertEquals(3, retrieved.stackTagCompound.getInteger("v"));
        assertNull(storage.getStackInSlot(storedSlot));
    }

    @Test
    void forgedRequestsDoNothing() {
        Item item = item();
        Item other = item();
        TestInventory storage = new TestInventory(2);
        storage.put(0, stack(other, 10));
        storage.put(1, stack(item, 5));
        TestInventory player = new TestInventory(36);
        player.put(0, stack(item, 8));
        ItemKey absent = key(tagged(stack(item, 1), 42));
        ItemKey present = key(item, 0);

        ItemStack[] storageBefore = storage.snapshot();
        ItemStack[] playerBefore = player.snapshot();

        assertNull(
            TerminalClicks.apply(
                storage(storage),
                player,
                null,
                TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, absent)));
        assertNull(
            TerminalClicks.apply(
                storage(storage),
                player,
                null,
                TerminalClick.storage(TerminalClick.BUTTON_RIGHT, false, absent)));
        assertNull(
            TerminalClicks
                .apply(storage(storage), player, null, TerminalClick.storage(TerminalClick.BUTTON_LEFT, true, absent)));
        assertNull(
            TerminalClicks
                .apply(storage(storage), player, null, TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, null)));
        assertNull(
            TerminalClicks
                .apply(storage(storage), player, null, TerminalClick.storage(TerminalClick.BUTTON_RIGHT, false, null)));
        assertNull(
            TerminalClicks
                .apply(storage(storage), player, null, TerminalClick.storage(TerminalClick.BUTTON_LEFT, true, null)));
        assertInventoryEquals(storageBefore, storage);
        assertInventoryEquals(playerBefore, player);

        int[] absurdButtons = { -1, 2, 3, 99, Integer.MIN_VALUE, Integer.MAX_VALUE };
        for (int button : absurdButtons) {
            assertNull(
                TerminalClicks.apply(storage(storage), player, null, TerminalClick.storage(button, false, present)));
            ItemStack held = stack(item, 4);
            ItemStack returned = TerminalClicks
                .apply(storage(storage), player, held, TerminalClick.storage(button, true, present));
            assertStackEquals(held, returned);
            ItemStack playerReturned = TerminalClicks
                .apply(storage(storage), player, null, TerminalClick.player(0, button, false));
            assertNull(playerReturned);
            TerminalClicks.apply(storage(storage), player, null, TerminalClick.player(0, button, true));
            assertInventoryEquals(storageBefore, storage);
            assertInventoryEquals(playerBefore, player);
        }

        assertNull(
            TerminalClicks
                .apply(storage(storage), player, null, TerminalClick.player(-1, TerminalClick.BUTTON_LEFT, false)));
        assertNull(
            TerminalClicks
                .apply(storage(storage), player, null, TerminalClick.player(36, TerminalClick.BUTTON_LEFT, true)));
        assertNull(
            TerminalClicks.apply(
                storage(storage),
                player,
                null,
                TerminalClick.of(77, TerminalClick.BUTTON_LEFT, false, -1, null)));
        ItemStack untouchedCursor = stack(item, 3);
        assertEquals(untouchedCursor, TerminalClicks.apply(storage(storage), player, untouchedCursor, null));
        assertInventoryEquals(storageBefore, storage);
        assertInventoryEquals(playerBefore, player);
    }

    @Test
    void playerInventoryNormalClicksBehaveLikeVanilla() {
        Item item = item();
        Item other = item();
        TestInventory player = new TestInventory(36);
        TestInventory storage = new TestInventory(1);
        player.put(0, stack(item, 20));

        ItemStack cursor = TerminalClicks
            .apply(storage(storage), player, null, TerminalClick.player(0, TerminalClick.BUTTON_LEFT, false));
        assertStackEquals(stack(item, 20), cursor);
        assertNull(player.getStackInSlot(0));

        cursor = TerminalClicks
            .apply(storage(storage), player, cursor, TerminalClick.player(1, TerminalClick.BUTTON_LEFT, false));
        assertNull(cursor);
        assertStackEquals(stack(item, 20), player.getStackInSlot(1));

        cursor = TerminalClicks
            .apply(storage(storage), player, null, TerminalClick.player(1, TerminalClick.BUTTON_RIGHT, false));
        assertStackEquals(stack(item, 10), cursor);
        assertStackEquals(stack(item, 10), player.getStackInSlot(1));

        cursor = TerminalClicks
            .apply(storage(storage), player, cursor, TerminalClick.player(2, TerminalClick.BUTTON_RIGHT, false));
        assertStackEquals(stack(item, 9), cursor);
        assertStackEquals(stack(item, 1), player.getStackInSlot(2));

        cursor = TerminalClicks
            .apply(storage(storage), player, cursor, TerminalClick.player(2, TerminalClick.BUTTON_LEFT, false));
        assertNull(cursor);
        assertStackEquals(stack(item, 10), player.getStackInSlot(2));

        player.put(0, stack(item, 60));
        cursor = TerminalClicks.apply(
            storage(storage),
            player,
            stack(item, 10),
            TerminalClick.player(0, TerminalClick.BUTTON_LEFT, false));
        assertStackEquals(stack(item, 6), cursor);
        assertStackEquals(stack(item, 64), player.getStackInSlot(0));

        cursor = TerminalClicks
            .apply(storage(storage), player, stack(item, 1), TerminalClick.player(1, TerminalClick.BUTTON_LEFT, true));
        assertStackEquals(stack(item, 1), cursor);

        player.put(3, stack(other, 5));
        cursor = TerminalClicks.apply(
            storage(storage),
            player,
            stack(item, 7),
            TerminalClick.player(3, TerminalClick.BUTTON_RIGHT, false));
        assertStackEquals(stack(item, 7), cursor);
        assertStackEquals(stack(other, 5), player.getStackInSlot(3));

        cursor = TerminalClicks
            .apply(storage(storage), player, stack(item, 7), TerminalClick.player(3, TerminalClick.BUTTON_LEFT, false));
        assertStackEquals(stack(other, 5), cursor);
        assertStackEquals(stack(item, 7), player.getStackInSlot(3));
    }

    @Test
    void playerInventoryRespectsStackSizeOneAndRefusedSlots() {
        Item single = singleItem();
        Item item = item();
        TestInventory player = new TestInventory(36).refuse(0);
        TestInventory storage = new TestInventory(1);
        ItemStack cursor = TerminalClicks
            .apply(storage(storage), player, stack(item, 5), TerminalClick.player(0, TerminalClick.BUTTON_LEFT, false));
        assertStackEquals(stack(item, 5), cursor);
        assertNull(player.getStackInSlot(0));

        player.put(1, stack(single, 1));
        ItemStack otherSingle = TerminalClicks.apply(
            storage(storage),
            player,
            TerminalClicks
                .apply(storage(storage), player, null, TerminalClick.player(1, TerminalClick.BUTTON_RIGHT, false)),
            TerminalClick.player(2, TerminalClick.BUTTON_LEFT, false));
        assertNull(otherSingle);
        assertNull(player.getStackInSlot(1));
        assertStackEquals(stack(single, 1), player.getStackInSlot(2));
    }

    @Test
    void conservesItemsOver1500RandomClicks() {
        Random random = new Random(0xC0FFEEL);
        Item[] pool = { item(), item(), item().setMaxStackSize(16), singleItem(), singleItem(), item(), item() };
        TestInventory storageA = new TestInventory(27);
        TestInventory storageB = new TestInventory(27);
        TestInventory storageC = new TestInventory(16, 16);
        TestInventory player = new TestInventory(36);
        List<IInventory> storage = storage(storageA, storageB, storageC);

        for (int slot = 0; slot < storageA.getSizeInventory(); slot++) {
            if (random.nextInt(100) < 70) {
                storageA.put(slot, randomStack(random, pool));
            }
        }
        for (int slot = 0; slot < storageB.getSizeInventory(); slot++) {
            if (random.nextInt(100) < 55) {
                storageB.put(slot, randomStack(random, pool));
            }
        }
        for (int slot = 0; slot < storageC.getSizeInventory(); slot++) {
            if (random.nextInt(100) < 60) {
                storageC.put(slot, randomStack(random, pool));
            }
        }
        for (int slot = 0; slot < player.getSizeInventory(); slot++) {
            if (random.nextInt(100) < 35) {
                player.put(slot, randomStack(random, pool));
            }
        }
        ItemStack cursorStack = random.nextInt(100) < 50 ? randomStack(random, pool) : null;

        Map<ItemKey, Long> initialTotals = totals(storage, player, cursorStack);
        assertValidState(storage, player, cursorStack);
        int storageActions = 0;
        int playerShiftActions = 0;
        int cursorActions = 0;

        for (int step = 0; step < 1500; step++) {
            boolean hadCursor = cursorStack != null;
            TerminalClick click = randomClick(random, storage, cursorStack);
            if (click.getArea() == TerminalClick.AREA_STORAGE) {
                storageActions++;
            }
            if (click.getArea() == TerminalClick.AREA_PLAYER && click.isShift()) {
                playerShiftActions++;
            }
            cursorStack = TerminalClicks.apply(storage, player, cursorStack, click);
            if (hadCursor != (cursorStack != null)) {
                cursorActions++;
            }
            assertEquals(initialTotals, totals(storage, player, cursorStack), "items changed at step " + step);
            assertValidState(storage, player, cursorStack);
        }

        assertTrue(storageActions > 0);
        assertTrue(playerShiftActions > 0);
        assertTrue(cursorActions > 0);
    }

    @Test
    void storageClicksReadOnlyWhatTheyNeedInsteadOfListingTheWholeNetwork() {
        Item item = item();
        TestInventory rightClick = new TestInventory(300);
        rightClick.put(0, stack(item, 64));
        rightClick.slotReads = 0;
        ItemStack half = TerminalClicks.apply(
            storage(rightClick),
            new TestInventory(36),
            null,
            TerminalClick.storage(TerminalClick.BUTTON_RIGHT, false, key(item, 0)));
        assertStackEquals(stack(item, 32), half);
        assertTrue(rightClick.slotReads <= 4, "right click read " + rightClick.slotReads + " slots");

        TestInventory shiftClick = new TestInventory(300);
        shiftClick.put(0, stack(item, 64));
        shiftClick.slotReads = 0;
        TestInventory player = new TestInventory(36);
        ItemStack moved = TerminalClicks.apply(
            storage(shiftClick),
            player,
            null,
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, true, key(item, 0)));
        assertNull(moved);
        assertStackEquals(stack(item, 64), player.getStackInSlot(0));
        assertTrue(shiftClick.slotReads <= 4, "shift click read " + shiftClick.slotReads + " slots");
    }

    private static TerminalClick randomClick(Random random, List<IInventory> storage, ItemStack cursor) {
        List<ItemKey> keys = new ArrayList<ItemKey>(
            StorageLogic.list(storage)
                .keySet());
        int roll = random.nextInt(100);
        int button = random.nextInt(2);
        if (roll < 68) {
            boolean shift = random.nextInt(100) < 35;
            ItemKey target;
            int targetRoll = random.nextInt(10);
            if (targetRoll < 8 && !keys.isEmpty()) {
                target = keys.get(random.nextInt(keys.size()));
            } else if (targetRoll == 8) {
                Item missing = new Item().setMaxStackSize(64);
                target = ItemKey.of(tagged(stack(missing, 1), 999));
            } else {
                target = null;
            }
            return TerminalClick.storage(button, shift, target);
        }
        if (roll < 93) {
            int slot = random.nextInt(36);
            boolean shift = random.nextInt(100) < 60;
            return TerminalClick.player(slot, button, shift);
        }
        if (roll < 97) {
            int[] absurd = { -1, 2, 3, 99, Integer.MIN_VALUE, Integer.MAX_VALUE };
            int badButton = absurd[random.nextInt(absurd.length)];
            if (random.nextBoolean()) {
                ItemKey target = keys.isEmpty() ? null : keys.get(random.nextInt(keys.size()));
                return TerminalClick.storage(badButton, random.nextBoolean(), target);
            }
            return TerminalClick.player(random.nextInt(36), badButton, random.nextBoolean());
        }
        if (random.nextBoolean()) {
            return TerminalClick.of(77, button, random.nextBoolean(), -1, null);
        }
        return TerminalClick.player(random.nextBoolean() ? -1 : 36, button, random.nextBoolean());
    }

    private static ItemStack randomStack(Random random, Item[] pool) {
        Item item = pool[random.nextInt(pool.length)];
        int max = item.getItemStackLimit();
        int count = 1 + random.nextInt(Math.max(1, max));
        ItemStack stack = stack(item, count, random.nextInt(3));
        if (random.nextInt(100) < 35) {
            tagged(stack, random.nextInt(4));
        }
        return stack;
    }

    private static Map<ItemKey, Long> totals(List<IInventory> storage, IInventory player, ItemStack cursor) {
        List<IInventory> all = new ArrayList<IInventory>(storage);
        all.add(player);
        Map<ItemKey, Long> totals = new LinkedHashMap<ItemKey, Long>(StorageLogic.list(all));
        if (cursor != null && cursor.stackSize > 0) {
            ItemKey key = ItemKey.of(cursor);
            assertNotNull(key);
            Long previous = totals.get(key);
            totals.put(key, Long.valueOf((previous == null ? 0L : previous.longValue()) + cursor.stackSize));
        }
        return totals;
    }

    private static void assertValidState(List<IInventory> storage, IInventory player, ItemStack cursor) {
        List<IInventory> all = new ArrayList<IInventory>(storage);
        all.add(player);
        for (IInventory inventory : all) {
            for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                if (stack == null) {
                    continue;
                }
                assertNotNull(stack.getItem(), "stack without item");
                assertTrue(stack.stackSize > 0, "stack with non-positive size");
                assertTrue(
                    stack.stackSize <= stack.getMaxStackSize(),
                    "stack above max stack size: " + stack.stackSize + " > " + stack.getMaxStackSize());
                assertTrue(stack.stackSize <= inventory.getInventoryStackLimit(), "stack above inventory limit");
            }
        }
        if (cursor != null) {
            assertNotNull(cursor.getItem(), "cursor without item");
            assertTrue(cursor.stackSize > 0, "cursor with non-positive size");
            assertTrue(cursor.stackSize <= cursor.getMaxStackSize(), "cursor above max stack size");
        }
    }

    private static Item item() {
        return new Item().setMaxStackSize(64)
            .setUnlocalizedName("test_item");
    }

    private static Item singleItem() {
        return new Item().setMaxStackSize(1)
            .setUnlocalizedName("test_single");
    }

    private static ItemStack stack(Item item, int count) {
        return stack(item, count, 0);
    }

    private static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    private static ItemStack tagged(ItemStack stack, int value) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("v", value);
        tag.setString("name", "tag" + value);
        stack.stackTagCompound = tag;
        return stack;
    }

    private static ItemKey key(ItemStack stack) {
        return ItemKey.of(stack);
    }

    private static ItemKey key(Item item, int damage) {
        return ItemKey.of(new ItemStack(item, 1, damage));
    }

    private static List<IInventory> storage(IInventory... inventories) {
        return Arrays.<IInventory>asList(inventories);
    }

    private static void assertStackEquals(ItemStack expected, ItemStack actual) {
        assertNotNull(actual, "expected " + describe(expected) + " but was null");
        assertEquals(expected.getItem(), actual.getItem());
        assertEquals(expected.getItemDamage(), actual.getItemDamage());
        assertEquals(expected.stackSize, actual.stackSize);
        if (expected.stackTagCompound == null) {
            assertNull(actual.stackTagCompound);
        } else {
            assertNotNull(actual.stackTagCompound);
            assertEquals(expected.stackTagCompound, actual.stackTagCompound);
        }
    }

    private static String describe(ItemStack stack) {
        return stack == null ? "null" : stack.stackSize + "x damage " + stack.getItemDamage();
    }

    private static void assertInventoryEquals(ItemStack[] expected, IInventory actual) {
        assertEquals(expected.length, actual.getSizeInventory());
        for (int slot = 0; slot < expected.length; slot++) {
            ItemStack actualStack = actual.getStackInSlot(slot);
            if (expected[slot] == null) {
                assertNull(actualStack, "slot " + slot);
            } else {
                assertStackEquals(expected[slot], actualStack);
            }
        }
    }
}
