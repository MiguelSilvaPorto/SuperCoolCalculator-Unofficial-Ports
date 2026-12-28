package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/** Second attack on the foreign-storage pass repair. */
class NetworkSecondHuntTest {

    private final Item item = TestItems.item(64);
    private final Item other = TestItems.item(64);

    private static ItemKey key(Item of) {
        return ItemKey.of(TestItems.stack(of, 1));
    }

    private static NetworkView view(FakeStorageWorld world, ConnectorState state) {
        world.cable(0, 0, 0);
        world.getCable(0, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), state);
        return NetworkScanner.scan(world, 0, 0, 0);
    }

    @Test
    void theFirstReportProbeWithAFilterChangeEveryTurnStillReachesTheLastSlot() {
        Big big = new Big(4000);
        ItemFilter filter = new ItemFilter(27, TestItems.lookup(), TestItems.oreLookup());
        filter.set(0, "i:" + TestItems.id(other));
        ConnectorState state = new ConnectorState(filter);
        state.setFilterReads(true);
        NetworkView view = view(new FakeStorageWorld().tile(1, 0, 0, big), state);
        assertTrue(
            view.list()
                .isEmpty());
        big.slots[3999] = TestItems.stack(other, 5);
        for (int turn = 0; turn < 400; turn++) {
            filter.set(1, turn % 2 == 0 ? "i:" + TestItems.id(item) : null);
            if (view.list()
                .containsKey(key(other))) {
                return;
            }
        }
        throw new AssertionError("the last slot was never reached while the connector changed");
    }

    @Disabled("HOLE hunt-vaults-2 4: a slot read while the filter hides it is stored as null and the cursor passes it; with 4096 slots a filter that shows it every other call never shows it")
    @Test
    void aFilterThatShowsTheLastSlotEveryOtherTurnStillShowsIt() {
        Big big = new Big(4096);
        big.slots[4095] = TestItems.stack(other, 5);
        ItemFilter filter = new ItemFilter(27, TestItems.lookup(), TestItems.oreLookup());
        filter.set(0, "i:" + TestItems.id(item));
        ConnectorState state = new ConnectorState(filter);
        state.setFilterReads(true);
        NetworkView view = view(new FakeStorageWorld().tile(1, 0, 0, big), state);
        view.list();
        for (int turn = 0; turn < 400; turn++) {
            // On even calls the filter shows only "other", on odd calls it hides it.
            boolean showing = turn % 2 == 0;
            filter.set(0, "i:" + TestItems.id(showing ? other : item));
            if (showing && view.list()
                .containsKey(key(other))) {
                return;
            }
            if (!showing) {
                view.list();
            }
        }
        throw new AssertionError("the last slot was never shown although the filter shows it every other call");
    }

    @Disabled("HOLE hunt-vaults-2 4: flow EXPORT clears the pass and advances the cursor; a connector that reads every other call never reads the last slot while reading")
    @Test
    void aFlowThatReadsEveryOtherTurnStillSeesTheLastSlot() {
        Big big = new Big(4096);
        ConnectorState state = new ConnectorState();
        NetworkView view = view(new FakeStorageWorld().tile(1, 0, 0, big), state);
        assertTrue(
            view.list()
                .isEmpty());
        big.slots[4095] = TestItems.stack(other, 5);
        for (int turn = 0; turn < 400; turn++) {
            boolean reading = turn % 2 == 0;
            state.setFlow(reading ? ConnectorState.Flow.BOTH : ConnectorState.Flow.EXPORT);
            if (reading && view.list()
                .containsKey(key(other))) {
                return;
            }
            if (!reading) {
                view.list();
            }
        }
        throw new AssertionError("the last slot was never seen although the connector reads every other call");
    }

    @Test
    void aSecondConnectorDoesNotResetThePassOfTheFirst() {
        Big big = new Big(4096);
        Big small = new Big(10);
        small.slots[9] = TestItems.stack(other, 3);
        FakeStorageWorld world = new FakeStorageWorld().tile(1, 0, 0, big)
            .tile(-1, 0, 0, small)
            .cable(0, 0, 0);
        ConnectorState bigState = new ConnectorState();
        ConnectorState smallState = new ConnectorState();
        world.getCable(0, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), bigState);
        world.getCable(0, 0, 0)
            .addPart(ForgeDirection.WEST.ordinal(), smallState);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertTrue(
            view.list()
                .containsKey(key(other)));
        big.slots[4095] = TestItems.stack(other, 5);
        for (int turn = 0; turn < 400; turn++) {
            smallState.setFlow(turn % 2 == 0 ? ConnectorState.Flow.EXPORT : ConnectorState.Flow.BOTH);
            if (turn % 2 == 1 && view.list()
                .get(key(other)) != null
                && view.list()
                    .get(key(other))
                    .longValue() == 8L) {
                return;
            }
            if (turn % 2 == 0) {
                view.list();
            }
        }
        throw new AssertionError("the second connector's flow change prevented reaching the last slot of the first");
    }

    private static final class Big extends TileEntity implements IInventory {

        private final net.minecraft.item.ItemStack[] slots;

        Big(int size) {
            slots = new net.minecraft.item.ItemStack[size];
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public net.minecraft.item.ItemStack getStackInSlot(int slot) {
            return slots[slot];
        }

        @Override
        public net.minecraft.item.ItemStack decrStackSize(int slot, int amount) {
            return slots[slot] == null ? null : slots[slot].splitStack(amount);
        }

        @Override
        public net.minecraft.item.ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, net.minecraft.item.ItemStack stack) {
            slots[slot] = stack;
        }

        @Override
        public String getInventoryName() {
            return "big";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 64;
        }

        @Override
        public boolean isUseableByPlayer(net.minecraft.entity.player.EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, net.minecraft.item.ItemStack stack) {
            return true;
        }
    }
}
