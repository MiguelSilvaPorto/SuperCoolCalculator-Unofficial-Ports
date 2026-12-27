package io.github.miguelsilvaporto.sccport.terminal.fluid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

class TerminalFluidClicksTest {

    @Test
    void waterRowClickTakesAnEmptyBucketAndFillsItFromTheNetwork() {
        FluidFixture f = new FluidFixture();
        f.storage.put(0, f.emptyBucket(1));
        f.fluids.put(f.waterKey, 2500);

        TerminalFluidClicks.Result result = TerminalFluidClicks
            .applyRow(f.storages(), f.player, null, f.fluids, f.waterKey, 0, false, false, f.containers);

        assertEquals(TerminalFluidClicks.Sound.TAKEN, result.getSound());
        assertNull(result.getMessageKey());
        assertTrue(result.isChanged());
        assertStack(f.waterBucket(1), result.getCursor());
        assertNull(f.storage.getStackInSlot(0));
        assertEquals(1500L, f.fluids.total(f.waterKey));
        assertEquals(0, f.player.countNonEmpty());
    }

    @Test
    void lavaRowShiftPutsTheFilledBucketIntoTheInventoryAndRightClickAlsoFills() {
        FluidFixture f = new FluidFixture();
        f.storage.put(0, f.emptyBucket(2));
        f.fluids.put(f.lavaKey, 4000);

        TerminalFluidClicks.Result shifted = TerminalFluidClicks
            .applyRow(f.storages(), f.player, null, f.fluids, f.lavaKey, 0, true, false, f.containers);
        assertNull(shifted.getCursor());
        assertStack(f.lavaBucket(1), f.player.getStackInSlot(0));
        assertEquals(3000L, f.fluids.total(f.lavaKey));
        assertStack(f.emptyBucket(1), f.storage.getStackInSlot(0));

        // Right click on a fluid row fills one bucket on the cursor too, as in the original.
        TerminalFluidClicks.Result right = TerminalFluidClicks
            .applyRow(f.storages(), f.player, null, f.fluids, f.lavaKey, 1, false, false, f.containers);
        assertStack(f.lavaBucket(1), right.getCursor());
        assertEquals(2000L, f.fluids.total(f.lavaKey));
        assertNull(f.storage.getStackInSlot(0));
    }

    @Test
    void emptyBucketInThePlayersInventoryIsUsedWhenTheNetworkHasNone() {
        FluidFixture f = new FluidFixture();
        f.player.put(4, f.emptyBucket(1));
        f.fluids.put(f.waterKey, 1000);

        TerminalFluidClicks.Result result = TerminalFluidClicks
            .applyRow(f.storages(), f.player, null, f.fluids, f.waterKey, 0, false, false, f.containers);
        assertStack(f.waterBucket(1), result.getCursor());
        assertNull(f.player.getStackInSlot(4));
        assertEquals(0L, f.fluids.total(f.waterKey));
    }

    @Test
    void modFluidUsesItsRegisteredCellContainerWhenThePlayerHoldsOne() {
        FluidFixture f = new FluidFixture();
        f.storage.put(0, f.emptyCell(1));
        f.fluids.put(f.modKey, 1000);

        TerminalFluidClicks.Result result = TerminalFluidClicks
            .applyRow(f.storages(), f.player, null, f.fluids, f.modKey, 0, false, false, f.containers);
        assertStack(f.modCell(1), result.getCursor());
        assertNull(f.storage.getStackInSlot(0));
        assertEquals(0L, f.fluids.total(f.modKey));

        // A registered cell the player holds in the inventory can be filled too.
        FluidFixture g = new FluidFixture();
        g.player.put(1, g.emptyCell(1));
        g.fluids.put(g.modKey, 1000);
        TerminalFluidClicks.Result heldCell = TerminalFluidClicks
            .applyRow(g.storages(), g.player, null, g.fluids, g.modKey, 0, false, false, g.containers);
        assertStack(g.modCell(1), heldCell.getCursor());
        assertNull(g.player.getStackInSlot(1));
        assertEquals(0L, g.fluids.total(g.modKey));
    }

    @Test
    void fluidWithoutABucketSaysNobucketAndUsesAHeldTankInstead() {
        FluidFixture f = new FluidFixture();
        f.storage.put(0, f.emptyBucket(1));
        f.fluids.put(f.noBucketKey, 1200);

        TerminalFluidClicks.Result noBucket = TerminalFluidClicks
            .applyRow(f.storages(), f.player, null, f.fluids, f.noBucketKey, 0, false, false, f.containers);
        assertEquals(TerminalFluidClicks.MSG_NOBUCKET, noBucket.getMessageKey());
        assertNull(noBucket.getCursor());
        assertEquals(1200L, f.fluids.total(f.noBucketKey));
        assertStack(f.emptyBucket(1), f.storage.getStackInSlot(0));

        // The player carries a partly filled tank; the click tops it up from the network.
        f.player.put(3, f.tankWith(f.noBucketKey, 400, 1));
        TerminalFluidClicks.Result filled = TerminalFluidClicks
            .applyRow(f.storages(), f.player, null, f.fluids, f.noBucketKey, 0, false, false, f.containers);
        assertNull(filled.getMessageKey());
        assertEquals(200L, f.fluids.total(f.noBucketKey));
        assertEquals(1400L, f.containers.fluidAmountIn(f.player.getStackInSlot(3)));
        assertEquals(
            f.noBucketKey,
            f.containers.fluidOf(f.player.getStackInSlot(3))
                .getKey());

        // A nearly full tank has only 200 mB of space: the click takes just that, not a bucket.
        f.fluids.put(f.noBucketKey, 1000);
        f.player.put(3, f.tankWith(f.noBucketKey, 1800, 1));
        TerminalFluidClicks.Result toppedUp = TerminalFluidClicks
            .applyRow(f.storages(), f.player, null, f.fluids, f.noBucketKey, 0, false, false, f.containers);
        assertNull(toppedUp.getMessageKey());
        assertEquals(800L, f.fluids.total(f.noBucketKey));
        assertEquals(2000L, f.containers.fluidAmountIn(f.player.getStackInSlot(3)));
    }

    @Test
    void nbtFluidKeepsItsTagAndCannotUseAVanillaBucket() {
        FluidFixture f = new FluidFixture();
        f.storage.put(0, f.emptyBucket(1));
        f.fluids.put(f.nbtKey, 1000);
        TerminalFluidKey otherTag = TerminalFluidKey.of(f.nbtFluid, FluidFixture.tag(8));
        f.fluids.put(otherTag, 500);

        TerminalFluidClicks.Result noTank = TerminalFluidClicks
            .applyRow(f.storages(), f.player, null, f.fluids, f.nbtKey, 0, false, false, f.containers);
        assertEquals(TerminalFluidClicks.MSG_NOBUCKET, noTank.getMessageKey());
        assertStack(f.emptyBucket(1), f.storage.getStackInSlot(0));
        assertEquals(1000L, f.fluids.total(f.nbtKey));
        assertEquals(500L, f.fluids.total(otherTag));

        f.player.put(2, f.emptyTank(1));
        TerminalFluidClicks.Result withTank = TerminalFluidClicks
            .applyRow(f.storages(), f.player, null, f.fluids, f.nbtKey, 0, false, false, f.containers);
        assertNull(withTank.getMessageKey());
        ItemStack tank = f.player.getStackInSlot(2);
        assertEquals(1000L, f.containers.fluidAmountIn(tank));
        assertEquals(
            f.nbtKey,
            f.containers.fluidOf(tank)
                .getKey());
        assertEquals(0L, f.fluids.total(f.nbtKey));
        assertEquals(500L, f.fluids.total(otherTag));

        // Emptying the tagged tank puts the same NBT key back into the network; the empty tank
        // stays on the cursor because it is the same item type.
        f.player.put(2, null);
        TerminalFluidClicks.Result emptied = TerminalFluidClicks
            .applyCarried(f.storages(), f.player, tank, f.fluids, f.nbtKey, 1, false, false, f.containers);
        assertNotNull(emptied.getCursor());
        assertNull(emptied.getCursor().stackTagCompound);
        assertEquals(1000L, f.fluids.total(f.nbtKey));
        assertEquals(500L, f.fluids.total(otherTag));
    }

    @Test
    void noEmptyBucketGivesTheOriginalMessageAndChangesNothing() {
        FluidFixture f = new FluidFixture();
        f.fluids.put(f.waterKey, 1000);
        f.storage.put(0, f.other(1));
        ItemStack[] storageBefore = f.storage.snapshot();
        ItemStack[] playerBefore = f.player.snapshot();

        TerminalFluidClicks.Result result = TerminalFluidClicks
            .applyRow(f.storages(), f.player, null, f.fluids, f.waterKey, 0, false, false, f.containers);
        assertEquals(TerminalFluidClicks.MSG_NOEMPTY, result.getMessageKey());
        assertNull(result.getCursor());
        assertEquals(1000L, f.fluids.total(f.waterKey));
        assertInventoryEquals(storageBefore, f.storage);
        assertInventoryEquals(playerBefore, f.player);
    }

    @Test
    void lastBucketTwoPlayersAtTheSameMomentOnlyOneGetsWater() {
        FluidFixture f = new FluidFixture();
        f.storage.put(0, f.emptyBucket(1));
        f.fluids.put(f.waterKey, 1000);

        TerminalFluidClicks.Result first = TerminalFluidClicks
            .applyRow(f.storages(), f.player, null, f.fluids, f.waterKey, 0, false, false, f.containers);
        assertStack(f.waterBucket(1), first.getCursor());
        assertEquals(0L, f.fluids.total(f.waterKey));

        // Second player sees the bucket already gone after the simulation.
        TerminalFluidClicks.Result second = TerminalFluidClicks
            .applyRow(f.storages(), f.player, null, f.fluids, f.waterKey, 0, false, false, f.containers);
        assertNull(second.getCursor());
        assertEquals(TerminalFluidClicks.MSG_NOEMPTY, second.getMessageKey());
        assertEquals(0L, f.fluids.total(f.waterKey));
        assertNull(f.storage.getStackInSlot(0));
    }

    @Test
    void bucketTakenBetweenSimulationAndExtractionAbortsWithoutDrainingFluid() {
        FluidFixture f = new FluidFixture();
        final int[] reads = new int[1];
        FluidTestInventory racing = new FluidTestInventory(1) {

            @Override
            public ItemStack getStackInSlot(int slot) {
                reads[0]++;
                ItemStack stack = super.getStackInSlot(slot);
                if (reads[0] == 1) {
                    // The simulation saw the bucket; another player takes it before the real
                    // extraction reads the slot again.
                    put(slot, null);
                    return stack;
                }
                return super.getStackInSlot(slot);
            }
        };
        racing.put(0, f.emptyBucket(1));
        f.fluids.put(f.waterKey, 1000);

        TerminalFluidClicks.Result result = TerminalFluidClicks.applyRow(
            Arrays.<IInventory>asList(racing),
            f.player,
            null,
            f.fluids,
            f.waterKey,
            0,
            false,
            false,
            f.containers);
        assertNull(result.getCursor());
        assertEquals(TerminalFluidClicks.MSG_NOEMPTY, result.getMessageKey());
        assertEquals(1000L, f.fluids.total(f.waterKey));
        assertNull(racing.getStackInSlot(0));
    }

    @Test
    void lessThanOneBucketInTheNetworkSaysToolittleAndTakesNothing() {
        FluidFixture f = new FluidFixture();
        f.storage.put(0, f.emptyBucket(1));
        f.fluids.put(f.waterKey, 999);

        TerminalFluidClicks.Result result = TerminalFluidClicks
            .applyRow(f.storages(), f.player, null, f.fluids, f.waterKey, 0, false, false, f.containers);
        assertEquals(TerminalFluidClicks.MSG_TOOLITTLE, result.getMessageKey());
        assertNull(result.getCursor());
        assertStack(f.emptyBucket(1), f.storage.getStackInSlot(0));
        assertEquals(999L, f.fluids.total(f.waterKey));
    }

    @Test
    void fullInventoryShiftClickChangesNothingAndLosesNothing() {
        FluidFixture f = new FluidFixture();
        for (int slot = 0; slot < f.player.getSizeInventory(); slot++) {
            f.player.put(slot, f.other(64));
        }
        f.storage.put(0, f.emptyBucket(1));
        f.fluids.put(f.waterKey, 1000);
        ItemStack[] storageBefore = f.storage.snapshot();
        ItemStack[] playerBefore = f.player.snapshot();

        TerminalFluidClicks.Result result = TerminalFluidClicks
            .applyRow(f.storages(), f.player, null, f.fluids, f.waterKey, 0, true, false, f.containers);
        assertNull(result.getCursor());
        assertNull(result.getMessageKey());
        assertEquals(1000L, f.fluids.total(f.waterKey));
        assertInventoryEquals(storageBefore, f.storage);
        assertInventoryEquals(playerBefore, f.player);
    }

    @Test
    void fullOrPartlyFullTankStorageDoesNotPourPartially() {
        FluidFixture f = new FluidFixture();
        ItemStack cursor = f.waterBucket(1);
        f.fluids.put(f.waterKey, 500);
        f.fluids.capacity = Long.valueOf(1000L);

        TerminalFluidClicks.Result partial = TerminalFluidClicks
            .applyCarried(f.storages(), f.player, cursor, f.fluids, f.waterKey, 1, false, false, f.containers);
        assertStack(f.waterBucket(1), partial.getCursor());
        assertEquals(500L, f.fluids.total(f.waterKey));
        assertEquals(0, f.storage.countNonEmpty());
        assertEquals(0, f.player.countNonEmpty());

        f.fluids.put(f.waterKey, 1000);
        TerminalFluidClicks.Result full = TerminalFluidClicks
            .applyCarried(f.storages(), f.player, cursor, f.fluids, f.waterKey, 1, false, false, f.containers);
        assertStack(f.waterBucket(1), full.getCursor());
        assertEquals(1000L, f.fluids.total(f.waterKey));
        assertEquals(0, f.storage.countNonEmpty());
    }

    @Test
    void cursorWithAnotherItemSaysHandfullWhileShiftStillUsesTheInventory() {
        FluidFixture f = new FluidFixture();
        f.storage.put(1, f.emptyBucket(1));
        f.fluids.put(f.waterKey, 1000);
        ItemStack cursor = f.other(5);

        TerminalFluidClicks.Result left = TerminalFluidClicks
            .applyRow(f.storages(), f.player, cursor, f.fluids, f.waterKey, 0, false, false, f.containers);
        assertStack(cursor, left.getCursor());
        assertEquals(TerminalFluidClicks.MSG_HANDFULL, left.getMessageKey());
        assertEquals(0, countItem(f.storage, f.other));
        assertStack(f.emptyBucket(1), f.storage.getStackInSlot(1));
        assertEquals(1000L, f.fluids.total(f.waterKey));

        TerminalFluidClicks.Result right = TerminalFluidClicks
            .applyRow(f.storages(), f.player, cursor, f.fluids, f.waterKey, 1, false, false, f.containers);
        assertStack(cursor, right.getCursor());
        assertEquals(TerminalFluidClicks.MSG_HANDFULL, right.getMessageKey());
        assertEquals(0, countItem(f.storage, f.other));
        assertEquals(1000L, f.fluids.total(f.waterKey));

        // Shift checks the inventory instead of the cursor and does not change the cursor item.
        TerminalFluidClicks.Result shifted = TerminalFluidClicks
            .applyRow(f.storages(), f.player, cursor, f.fluids, f.waterKey, 0, true, false, f.containers);
        assertStack(cursor, shifted.getCursor());
        assertNull(shifted.getMessageKey());
        assertStack(f.waterBucket(1), f.player.getStackInSlot(0));
        assertNull(f.storage.getStackInSlot(1));
        assertEquals(0L, f.fluids.total(f.waterKey));

        // Clicking the grid (carried mode) with a non-container item still stores one on right.
        FluidFixture g = new FluidFixture();
        TerminalFluidClicks.Result gridRight = TerminalFluidClicks
            .applyCarried(g.storages(), g.player, g.other(5), g.fluids, null, 1, false, false, g.containers);
        assertStack(g.other(4), gridRight.getCursor());
        assertEquals(1, countItem(g.storage, g.other));
    }

    @Test
    void stackOfFilledBucketsEmptiesOneAtATime() {
        FluidFixture f = new FluidFixture();
        f.fluids.capacity = Long.valueOf(100000L);
        ItemStack cursor = f.waterBucket(3);

        TerminalFluidClicks.Result first = TerminalFluidClicks
            .applyCarried(f.storages(), f.player, cursor, f.fluids, f.waterKey, 1, false, false, f.containers);
        assertStack(f.waterBucket(2), first.getCursor());
        assertStack(f.emptyBucket(1), f.player.getStackInSlot(0));
        assertEquals(1000L, f.fluids.total(f.waterKey));

        TerminalFluidClicks.Result second = TerminalFluidClicks.applyCarried(
            f.storages(),
            f.player,
            first.getCursor(),
            f.fluids,
            f.waterKey,
            1,
            false,
            false,
            f.containers);
        assertStack(f.waterBucket(1), second.getCursor());
        assertEquals(2000L, f.fluids.total(f.waterKey));
        assertEquals(2, countItem(f.player, f.emptyBucket));
    }

    @Test
    void stackOfEmptyBucketsOnTheCursorFillsOneAtATime() {
        FluidFixture f = new FluidFixture();
        f.fluids.put(f.waterKey, 3000);

        TerminalFluidClicks.Result result = TerminalFluidClicks
            .applyRow(f.storages(), f.player, f.emptyBucket(3), f.fluids, f.waterKey, 0, false, false, f.containers);
        assertStack(f.emptyBucket(2), result.getCursor());
        assertStack(f.waterBucket(1), f.player.getStackInSlot(0));
        assertEquals(2000L, f.fluids.total(f.waterKey));
    }

    @Test
    void filledBucketOnTheCursorFollowsTheOriginalRuleLeftStoresRightEmpties() {
        FluidFixture f = new FluidFixture();
        f.fluids.capacity = Long.valueOf(10000L);

        TerminalFluidClicks.Result left = TerminalFluidClicks.applyCarried(
            f.storages(),
            f.player,
            f.waterBucket(1),
            f.fluids,
            f.waterKey,
            0,
            false,
            false,
            f.containers);
        assertNull(left.getCursor());
        assertStack(f.waterBucket(1), f.storage.getStackInSlot(0));
        assertEquals(0L, f.fluids.total(f.waterKey));

        FluidFixture g = new FluidFixture();
        g.fluids.capacity = Long.valueOf(10000L);
        TerminalFluidClicks.Result right = TerminalFluidClicks.applyCarried(
            g.storages(),
            g.player,
            g.waterBucket(1),
            g.fluids,
            g.waterKey,
            1,
            false,
            false,
            g.containers);
        assertStack(g.emptyBucket(1), right.getCursor());
        assertEquals(1000L, g.fluids.total(g.waterKey));
        assertEquals(0, g.storage.countNonEmpty());
    }

    @Test
    void shiftRightEmptiesOnlyOneBucketAndCtrlPutsTheEmptyContainerInStorage() {
        FluidFixture f = new FluidFixture();
        f.fluids.capacity = Long.valueOf(100000L);
        ItemStack tank = f.tankWith(f.waterKey, 1500, 1);

        TerminalFluidClicks.Result shift = TerminalFluidClicks
            .applyCarried(f.storages(), f.player, tank, f.fluids, f.waterKey, 1, true, false, f.containers);
        assertEquals(1000L, f.fluids.total(f.waterKey));
        assertEquals(500L, f.containers.fluidAmountIn(shift.getCursor()));
        assertEquals(
            f.waterKey,
            f.containers.fluidOf(shift.getCursor())
                .getKey());

        FluidFixture g = new FluidFixture();
        g.fluids.capacity = Long.valueOf(100000L);
        TerminalFluidClicks.Result ctrl = TerminalFluidClicks
            .applyCarried(g.storages(), g.player, g.waterBucket(1), g.fluids, g.waterKey, 1, false, true, g.containers);
        assertNull(ctrl.getCursor());
        assertStack(g.emptyBucket(1), g.storage.getStackInSlot(0));
        assertEquals(1000L, g.fluids.total(g.waterKey));
    }

    @Test
    void throwingAndLyingFluidStorageConservesBucketsAndFluid() {
        FluidFixture f = new FluidFixture();
        f.storage.put(0, f.emptyBucket(1));
        f.fluids.put(f.waterKey, 1000);
        f.fluids.throwRealDrain = true;

        TerminalFluidClicks.Result threw = TerminalFluidClicks
            .applyRow(f.storages(), f.player, null, f.fluids, f.waterKey, 0, false, false, f.containers);
        assertNull(threw.getCursor());
        assertEquals(TerminalFluidClicks.MSG_TOOLITTLE, threw.getMessageKey());
        assertStack(f.emptyBucket(1), f.storage.getStackInSlot(0));
        assertEquals(1000L, f.fluids.total(f.waterKey));

        // Throws after taking the fluid: the measured delta is put back.
        FluidFixture mutate = new FluidFixture();
        mutate.storage.put(0, mutate.emptyBucket(1));
        mutate.fluids.put(mutate.waterKey, 1000);
        mutate.fluids.mutateDrainThenThrow = true;
        TerminalFluidClicks.Result afterThrow = TerminalFluidClicks.applyRow(
            mutate.storages(),
            mutate.player,
            null,
            mutate.fluids,
            mutate.waterKey,
            0,
            false,
            false,
            mutate.containers);
        assertNull(afterThrow.getCursor());
        assertEquals(1000L, mutate.fluids.total(mutate.waterKey));
        assertStack(mutate.emptyBucket(1), mutate.storage.getStackInSlot(0));

        // Drain returns a wrong amount while really moving 1000 mB: measure by list, not trust.
        FluidFixture lying = new FluidFixture();
        lying.storage.put(0, lying.emptyBucket(1));
        lying.fluids.put(lying.waterKey, 1000);
        lying.fluids.realDrainReturn = Long.valueOf(0L);
        TerminalFluidClicks.Result lie = TerminalFluidClicks.applyRow(
            lying.storages(),
            lying.player,
            null,
            lying.fluids,
            lying.waterKey,
            0,
            false,
            false,
            lying.containers);
        assertStack(lying.waterBucket(1), lie.getCursor());
        assertEquals(0L, lying.fluids.total(lying.waterKey));

        // Drain claims 1000 mB but really moves nothing: no bucket is created or taken.
        FluidFixture liar = new FluidFixture();
        liar.storage.put(0, liar.emptyBucket(1));
        liar.fluids.put(liar.waterKey, 1000);
        liar.fluids.drainReturnWithoutMoving = true;
        liar.fluids.realDrainReturn = Long.valueOf(1000L);
        TerminalFluidClicks.Result noMove = TerminalFluidClicks
            .applyRow(liar.storages(), liar.player, null, liar.fluids, liar.waterKey, 0, false, false, liar.containers);
        assertNull(noMove.getCursor());
        assertStack(liar.emptyBucket(1), liar.storage.getStackInSlot(0));
        assertEquals(1000L, liar.fluids.total(liar.waterKey));

        // The network gives only 500 mB of the 1000 mB it simulated (another player took the
        // rest in between): the drained part goes back and the bucket is returned.
        FluidFixture partial = new FluidFixture();
        partial.storage.put(0, partial.emptyBucket(1));
        partial.fluids.put(partial.waterKey, 1000);
        partial.fluids.realDrainLimit = Long.valueOf(500L);
        TerminalFluidClicks.Result partialResult = TerminalFluidClicks.applyRow(
            partial.storages(),
            partial.player,
            null,
            partial.fluids,
            partial.waterKey,
            0,
            false,
            false,
            partial.containers);
        assertNull(partialResult.getCursor());
        assertEquals(TerminalFluidClicks.MSG_TOOLITTLE, partialResult.getMessageKey());
        assertStack(partial.emptyBucket(1), partial.storage.getStackInSlot(0));
        assertEquals(1000L, partial.fluids.total(partial.waterKey));
    }

    @Test
    void throwingAndLyingContainersAndItemStoragesConserveEverything() {
        FluidFixture f = new FluidFixture();
        f.storage.put(0, f.emptyBucket(1));
        f.fluids.put(f.waterKey, 1000);
        f.containers.throwFill = true;
        TerminalFluidClicks.Result containerThrew = TerminalFluidClicks
            .applyRow(f.storages(), f.player, null, f.fluids, f.waterKey, 0, false, false, f.containers);
        assertNull(containerThrew.getCursor());
        assertEquals(1000L, f.fluids.total(f.waterKey));
        assertStack(f.emptyBucket(1), f.storage.getStackInSlot(0));

        // A lying container claims it moved 1000 mB but returns no fluid change.
        FluidFixture lie = new FluidFixture();
        lie.storage.put(0, lie.emptyBucket(1));
        lie.fluids.put(lie.waterKey, 1000);
        lie.containers.lieFillDelta = -1000L;
        TerminalFluidClicks.Result lieResult = TerminalFluidClicks
            .applyRow(lie.storages(), lie.player, null, lie.fluids, lie.waterKey, 0, false, false, lie.containers);
        assertNull(lieResult.getCursor());
        assertEquals(1000L, lie.fluids.total(lie.waterKey));
        assertStack(lie.emptyBucket(1), lie.storage.getStackInSlot(0));

        // Item storage throws on write during extraction: snapshot restore keeps the bucket.
        FluidFixture throwingStorage = new FluidFixture();
        FluidTestInventory throwing = new FluidTestInventory(2);
        throwing.put(0, throwingStorage.emptyBucket(1));
        throwing.throwOnWrite = true;
        throwingStorage.fluids.put(throwingStorage.waterKey, 1000);
        TerminalFluidClicks.Result storageThrew = TerminalFluidClicks.applyRow(
            Arrays.<IInventory>asList(throwing),
            throwingStorage.player,
            null,
            throwingStorage.fluids,
            throwingStorage.waterKey,
            0,
            false,
            false,
            throwingStorage.containers);
        assertNull(storageThrew.getCursor());
        assertEquals(1000L, throwingStorage.fluids.total(throwingStorage.waterKey));
        assertStack(throwingStorage.emptyBucket(1), throwing.getStackInSlot(0));

        // Emptying a bucket into a network fill that throws after mutating rolls it back.
        FluidFixture fillThrow = new FluidFixture();
        fillThrow.fluids.capacity = Long.valueOf(10000L);
        fillThrow.fluids.mutateFillThenThrow = true;
        TerminalFluidClicks.Result fillThrew = TerminalFluidClicks.applyCarried(
            fillThrow.storages(),
            fillThrow.player,
            fillThrow.waterBucket(1),
            fillThrow.fluids,
            fillThrow.waterKey,
            1,
            false,
            false,
            fillThrow.containers);
        assertStack(fillThrow.waterBucket(1), fillThrew.getCursor());
        assertEquals(0L, fillThrow.fluids.total(fillThrow.waterKey));
        assertEquals(0, fillThrow.storage.countNonEmpty());

        // A network fill that lies about the amount still ends with the real stored fluid.
        FluidFixture fillLie = new FluidFixture();
        fillLie.fluids.capacity = Long.valueOf(10000L);
        fillLie.fluids.realFillReturn = Long.valueOf(0L);
        TerminalFluidClicks.Result fillLied = TerminalFluidClicks.applyCarried(
            fillLie.storages(),
            fillLie.player,
            fillLie.waterBucket(1),
            fillLie.fluids,
            fillLie.waterKey,
            1,
            false,
            false,
            fillLie.containers);
        assertStack(fillLie.emptyBucket(1), fillLied.getCursor());
        assertEquals(1000L, fillLie.fluids.total(fillLie.waterKey));

        // A network fill that claims 1000 mB but stores nothing must not empty the bucket.
        FluidFixture fillNoMove = new FluidFixture();
        fillNoMove.fluids.capacity = Long.valueOf(10000L);
        fillNoMove.fluids.fillReturnWithoutMoving = true;
        fillNoMove.fluids.realFillReturn = Long.valueOf(1000L);
        TerminalFluidClicks.Result fillLiedNothing = TerminalFluidClicks.applyCarried(
            fillNoMove.storages(),
            fillNoMove.player,
            fillNoMove.waterBucket(1),
            fillNoMove.fluids,
            fillNoMove.waterKey,
            1,
            false,
            false,
            fillNoMove.containers);
        assertStack(fillNoMove.waterBucket(1), fillLiedNothing.getCursor());
        assertEquals(0L, fillNoMove.fluids.total(fillNoMove.waterKey));
        assertEquals(0, fillNoMove.storage.countNonEmpty());
    }

    @Test
    void fullInventoryAndStorageLeaveTheCarriedBucketOnTheCursor() {
        FluidFixture f = new FluidFixture();
        f.fluids.capacity = Long.valueOf(100000L);
        FluidTestInventory fullStorage = new FluidTestInventory(1);
        fullStorage.put(0, f.other(64));
        for (int slot = 0; slot < f.player.getSizeInventory(); slot++) {
            f.player.put(slot, f.other(64));
        }
        TerminalFluidClicks.Result ctrlResult = TerminalFluidClicks.applyCarried(
            Arrays.<IInventory>asList(fullStorage),
            f.player,
            f.waterBucket(1),
            f.fluids,
            f.waterKey,
            1,
            false,
            true,
            f.containers);
        assertStack(f.waterBucket(1), ctrlResult.getCursor());
        assertEquals(0L, f.fluids.total(f.waterKey));
        assertStack(f.other(64), fullStorage.getStackInSlot(0));

        // A stack can only give its empty bucket away when there is room elsewhere.
        TerminalFluidClicks.Result stackResult = TerminalFluidClicks.applyCarried(
            Arrays.<IInventory>asList(fullStorage),
            f.player,
            f.waterBucket(2),
            f.fluids,
            f.waterKey,
            1,
            false,
            false,
            f.containers);
        assertStack(f.waterBucket(2), stackResult.getCursor());
        assertEquals(0L, f.fluids.total(f.waterKey));
        assertStack(f.other(64), fullStorage.getStackInSlot(0));
    }

    @Test
    void throwingListSimulationContainerLookupAndMarkDirtyAbortCleanly() {
        FluidFixture listThrows = new FluidFixture();
        listThrows.storage.put(0, listThrows.emptyBucket(1));
        listThrows.fluids.put(listThrows.waterKey, 1000);
        listThrows.fluids.throwList = true;
        TerminalFluidClicks.Result listResult = TerminalFluidClicks.applyRow(
            listThrows.storages(),
            listThrows.player,
            null,
            listThrows.fluids,
            listThrows.waterKey,
            0,
            false,
            false,
            listThrows.containers);
        assertEquals(TerminalFluidClicks.MSG_TOOLITTLE, listResult.getMessageKey());
        assertNull(listResult.getCursor());
        assertStack(listThrows.emptyBucket(1), listThrows.storage.getStackInSlot(0));
        assertEquals(1000L, listThrows.fluids.total(listThrows.waterKey));

        FluidFixture simulateThrows = new FluidFixture();
        simulateThrows.storage.put(0, simulateThrows.emptyBucket(1));
        simulateThrows.fluids.put(simulateThrows.waterKey, 1000);
        simulateThrows.fluids.throwSimulateDrain = true;
        TerminalFluidClicks.Result simResult = TerminalFluidClicks.applyRow(
            simulateThrows.storages(),
            simulateThrows.player,
            null,
            simulateThrows.fluids,
            simulateThrows.waterKey,
            0,
            false,
            false,
            simulateThrows.containers);
        assertEquals(TerminalFluidClicks.MSG_TOOLITTLE, simResult.getMessageKey());
        assertStack(simulateThrows.emptyBucket(1), simulateThrows.storage.getStackInSlot(0));
        assertEquals(1000L, simulateThrows.fluids.total(simulateThrows.waterKey));

        FluidFixture fixedThrows = new FluidFixture();
        fixedThrows.storage.put(0, fixedThrows.emptyBucket(1));
        fixedThrows.fluids.put(fixedThrows.waterKey, 1000);
        fixedThrows.containers.throwFixed = true;
        TerminalFluidClicks.Result fixedResult = TerminalFluidClicks.applyRow(
            fixedThrows.storages(),
            fixedThrows.player,
            null,
            fixedThrows.fluids,
            fixedThrows.waterKey,
            0,
            false,
            false,
            fixedThrows.containers);
        assertEquals(TerminalFluidClicks.MSG_NOBUCKET, fixedResult.getMessageKey());
        assertStack(fixedThrows.emptyBucket(1), fixedThrows.storage.getStackInSlot(0));
        assertEquals(1000L, fixedThrows.fluids.total(fixedThrows.waterKey));

        FluidFixture markDirtyThrows = new FluidFixture();
        FluidTestInventory badMark = new FluidTestInventory(2);
        badMark.put(0, markDirtyThrows.emptyBucket(1));
        badMark.throwOnMarkDirty = true;
        markDirtyThrows.fluids.put(markDirtyThrows.waterKey, 1000);
        TerminalFluidClicks.Result markResult = TerminalFluidClicks.applyRow(
            Arrays.<IInventory>asList(badMark),
            markDirtyThrows.player,
            null,
            markDirtyThrows.fluids,
            markDirtyThrows.waterKey,
            0,
            false,
            false,
            markDirtyThrows.containers);
        assertNull(markResult.getCursor());
        assertEquals(TerminalFluidClicks.MSG_NOEMPTY, markResult.getMessageKey());
        assertStack(markDirtyThrows.emptyBucket(1), badMark.getStackInSlot(0));
        assertEquals(1000L, markDirtyThrows.fluids.total(markDirtyThrows.waterKey));

        FluidFixture readThrows = new FluidFixture();
        FluidTestInventory badRead = new FluidTestInventory(2);
        badRead.put(0, readThrows.other(1));
        readThrows.fluids.put(readThrows.waterKey, 1000);
        readThrows.player.throwOnRead = true;
        TerminalFluidClicks.Result readResult = TerminalFluidClicks.applyRow(
            Arrays.<IInventory>asList(badRead),
            readThrows.player,
            null,
            readThrows.fluids,
            readThrows.waterKey,
            0,
            false,
            false,
            readThrows.containers);
        assertNull(readResult.getCursor());
        assertEquals(TerminalFluidClicks.MSG_NOEMPTY, readResult.getMessageKey());
        assertEquals(1000L, readThrows.fluids.total(readThrows.waterKey));
        assertStack(readThrows.other(1), badRead.getStackInSlot(0));
    }

    @Test
    void rightClickWithAnEmptyBucketStoresOneItemAsTheOriginal() {
        FluidFixture f = new FluidFixture();
        TerminalFluidClicks.Result result = TerminalFluidClicks
            .applyCarried(f.storages(), f.player, f.emptyBucket(2), f.fluids, null, 1, false, false, f.containers);
        assertStack(f.emptyBucket(1), result.getCursor());
        assertStack(f.emptyBucket(1), f.storage.getStackInSlot(0));
        assertEquals(TerminalFluidClicks.Sound.STORED, result.getSound());
    }

    private static int countItem(IInventory inventory, net.minecraft.item.Item item) {
        int count = 0;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    private static void assertStack(ItemStack expected, ItemStack actual) {
        assertNotNull(actual, "expected " + expected + " but was null");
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

    private static void assertInventoryEquals(ItemStack[] expected, IInventory actual) {
        assertEquals(expected.length, actual.getSizeInventory());
        for (int slot = 0; slot < expected.length; slot++) {
            ItemStack actualStack = actual.getStackInSlot(slot);
            if (expected[slot] == null) {
                assertNull(actualStack, "slot " + slot);
            } else {
                assertStack(expected[slot], actualStack);
            }
        }
    }

}
