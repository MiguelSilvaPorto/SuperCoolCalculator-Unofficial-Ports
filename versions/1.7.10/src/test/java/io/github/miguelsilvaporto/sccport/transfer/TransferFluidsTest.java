package io.github.miguelsilvaporto.sccport.transfer;

import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.stackable;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.fluid.FluidKey;
import io.github.miguelsilvaporto.sccport.fluid.FluidSide;
import io.github.miguelsilvaporto.sccport.fluid.TankState;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluids;

class TransferFluidsTest {

    private static final net.minecraftforge.fluids.Fluid WATER = new net.minecraftforge.fluids.Fluid(
        "transfer_test_water");
    private static final net.minecraftforge.fluids.Fluid LAVA = new net.minecraftforge.fluids.Fluid(
        "transfer_test_lava");
    private static final FluidKey WATER_KEY = FluidKey.of(WATER, null);
    private static final FluidKey LAVA_KEY = FluidKey.of(LAVA, null);

    private static final class TankSide implements FluidSide {

        FluidKey fluid;
        long amount;
        long capacity;

        TankSide(FluidKey fluid, long amount, long capacity) {
            this.fluid = fluid;
            this.amount = amount;
            this.capacity = capacity;
        }

        @Override
        public List<TankState> tanks() {
            List<TankState> list = new ArrayList<TankState>(1);
            list.add(new TankState(amount > 0L ? fluid : null, amount, capacity));
            return list;
        }

        @Override
        public boolean canFill(FluidKey key) {
            return key != null && capacity > amount && (fluid == null || fluid.equals(key));
        }

        @Override
        public boolean canDrain(FluidKey key) {
            return key != null && amount > 0L && key.equals(fluid);
        }

        @Override
        public long fill(FluidKey key, long requested, boolean simulate) {
            if (key == null || requested <= 0L || capacity <= amount) {
                return 0L;
            }
            if (fluid != null && !fluid.equals(key)) {
                return 0L;
            }
            long added = Math.min(requested, capacity - amount);
            if (!simulate && added > 0L) {
                if (fluid == null) {
                    fluid = key;
                }
                amount += added;
            }
            return added;
        }

        @Override
        public long drain(FluidKey key, long requested, boolean simulate) {
            if (key == null || requested <= 0L || amount <= 0L || !key.equals(fluid)) {
                return 0L;
            }
            long taken = Math.min(requested, amount);
            if (!simulate && taken > 0L) {
                amount -= taken;
                if (amount <= 0L) {
                    fluid = null;
                }
            }
            return taken;
        }
    }

    private static final class FakeNetwork implements TerminalFluids {

        final Map<FluidKey, Long> amounts = new LinkedHashMap<FluidKey, Long>();

        FakeNetwork put(FluidKey key, long amount) {
            amounts.put(key, Long.valueOf(amount));
            return this;
        }

        long amount(FluidKey key) {
            Long value = amounts.get(key);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public Map<TerminalFluidKey, Long> list() {
            Map<TerminalFluidKey, Long> result = new LinkedHashMap<TerminalFluidKey, Long>();
            for (Map.Entry<FluidKey, Long> entry : amounts.entrySet()) {
                if (entry.getValue() != null && entry.getValue()
                    .longValue() > 0L) {
                    result.put(
                        TerminalFluidKey.of(
                            entry.getKey()
                                .getFluid(),
                            entry.getKey()
                                .getTag()),
                        entry.getValue());
                }
            }
            return result;
        }

        @Override
        public long drain(TerminalFluidKey fluid, long requested, boolean simulate) {
            if (fluid == null || requested <= 0L) {
                return 0L;
            }
            FluidKey key = FluidKey.of(fluid.getFluid(), fluid.getTag());
            long have = amount(key);
            long taken = Math.min(requested, have);
            if (!simulate && taken > 0L) {
                amounts.put(key, Long.valueOf(have - taken));
            }
            return taken;
        }

        @Override
        public long fill(TerminalFluidKey fluid, long requested, boolean simulate) {
            if (fluid == null || requested <= 0L) {
                return 0L;
            }
            FluidKey key = FluidKey.of(fluid.getFluid(), fluid.getTag());
            if (!simulate) {
                amounts.put(key, Long.valueOf(amount(key) + requested));
            }
            return requested;
        }
    }

    private final Map<ItemKey, FluidKey> iconFluids = new LinkedHashMap<ItemKey, FluidKey>();

    @BeforeEach
    void installFluidLookup() {
        FilterFluids.setLookup(stack -> {
            if (stack == null) {
                return null;
            }
            ItemKey key = ItemKey.of(stack);
            return key == null ? null : iconFluids.get(key);
        });
    }

    @AfterEach
    void resetFluidLookup() {
        FilterFluids.setLookup(null);
    }

    private ItemStack fluidIcon(Item item, FluidKey fluid) {
        ItemStack stack = stack(item, 1);
        iconFluids.put(ItemKey.of(stack), fluid);
        return stack;
    }

    @Test
    void importDrainsTankIntoNetworkWithTierSpeedAndFilters() {
        TankSide tank = new TankSide(WATER_KEY, 9000L, 10000L);
        FakeNetwork network = new FakeNetwork();
        TransferSettings settings = new TransferSettings();
        TransferFluids fluids = new TransferFluids(settings, TransferTier.BASIC);
        FluidSide[] sides = new FluidSide[6];
        sides[2] = tank;

        TransferFluids.Result result = fluids.work(network, sides, 2, TransferTier.BASIC.itemsPerPass());

        assertEquals(8000L, result.getMoved(), "Basic batch 32 * 250 mB");
        assertEquals(1000L, tank.amount);
        assertEquals(8000L, network.amount(WATER_KEY));
        assertEquals("working", result.worked() ? "working" : "idle");
        assertNull(result.getStatus());

        // A smaller tier move is bounded by the batch of that pass.
        TankSide smallTank = new TankSide(WATER_KEY, 1000L, 1000L);
        FakeNetwork smallNetwork = new FakeNetwork();
        TransferFluids.Result small = new TransferFluids(settings, TransferTier.BASIC)
            .work(smallNetwork, new FluidSide[] { null, null, smallTank, null, null, null }, 2, 1);
        assertEquals(250L, small.getMoved());
        assertEquals(750L, smallTank.amount);

        // The import filter can list a fluid; denied fluids are excluded.
        TransferSettings filtered = new TransferSettings();
        filtered.importList()
            .setFilter(0, fluidIcon(stackable(), LAVA_KEY));
        filtered.importList()
            .setFluid(0, true);
        // Both test tanks are on manual Out sides (tank -> network) so the filter itself is
        // what excludes water.
        filtered.sides()
            .set(SideModes.FLUIDS, 2, SideModes.OUT);
        filtered.sides()
            .set(SideModes.FLUIDS, 3, SideModes.OUT);
        TankSide waterTank = new TankSide(WATER_KEY, 500L, 1000L);
        TankSide lavaTank = new TankSide(LAVA_KEY, 500L, 1000L);
        FakeNetwork filteredNetwork = new FakeNetwork();
        TransferFluids.Result onlyLava = new TransferFluids(filtered, TransferTier.BASIC)
            .work(filteredNetwork, new FluidSide[] { null, null, waterTank, lavaTank, null, null }, 2, 32);
        assertEquals(500L, onlyLava.getMoved());
        assertEquals(500L, waterTank.amount, "water is not in the whitelist");
        assertEquals(0L, lavaTank.amount);
        assertEquals(500L, filteredNetwork.amount(LAVA_KEY));

        filtered.importList()
            .setDeny(0, true);
        filteredNetwork = new FakeNetwork();
        TankSide deniedLava = new TankSide(LAVA_KEY, 500L, 1000L);
        TransferFluids.Result denied = new TransferFluids(filtered, TransferTier.BASIC)
            .work(filteredNetwork, new FluidSide[] { null, null, deniedLava, null, null, null }, 2, 32);
        assertEquals(0L, denied.getMoved(), "a deny fluid entry vetoes the same fluid");
        assertEquals(500L, deniedLava.amount);
    }

    @Test
    void exportFillsTankOnlyFromFluidFilterEntries() {
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.EXPORT);
        Item waterBucket = stackable();
        settings.exportList()
            .setFilter(0, fluidIcon(waterBucket, WATER_KEY));
        settings.exportList()
            .setFluid(0, true);
        TankSide tank = new TankSide(null, 0L, 2000L);
        FakeNetwork network = new FakeNetwork().put(WATER_KEY, 1000L);
        FluidSide[] sides = new FluidSide[6];
        sides[2] = tank;

        TransferFluids.Result result = new TransferFluids(settings, TransferTier.BASIC).work(network, sides, 2, 32);
        assertEquals(1000L, result.getMoved());
        assertEquals(1000L, tank.amount);
        assertEquals(WATER_KEY, tank.fluid);
        assertEquals(0L, network.amount(WATER_KEY));

        // No fluid entry: export does nothing even though the network has fluid.
        TransferSettings noFilter = new TransferSettings();
        noFilter.setMode(TransferMode.EXPORT);
        noFilter.exportList()
            .setFilter(0, stack(stackable(), 1));
        TankSide empty = new TankSide(null, 0L, 2000L);
        FakeNetwork full = new FakeNetwork().put(WATER_KEY, 1000L);
        TransferFluids.Result none = new TransferFluids(noFilter, TransferTier.BASIC)
            .work(full, new FluidSide[] { null, null, empty, null, null, null }, 2, 32);
        assertEquals(0L, none.getMoved());
        assertEquals(0L, empty.amount);

        // Container icon exported as an item (not fluid mode) does not fill a tank.
        TransferSettings itemMode = new TransferSettings();
        itemMode.setMode(TransferMode.EXPORT);
        itemMode.exportList()
            .setFilter(0, fluidIcon(stackable(), WATER_KEY));
        TankSide stillEmpty = new TankSide(null, 0L, 2000L);
        TransferFluids.Result notFluid = new TransferFluids(itemMode, TransferTier.BASIC)
            .work(full, new FluidSide[] { null, null, stillEmpty, null, null, null }, 2, 32);
        assertEquals(0L, notFluid.getMoved());

        // Full target reports targetfull without taking fluid out of the network.
        TransferSettings blocked = new TransferSettings();
        blocked.setMode(TransferMode.EXPORT);
        blocked.exportList()
            .setFilter(0, fluidIcon(stackable(), WATER_KEY));
        blocked.exportList()
            .setFluid(0, true);
        TankSide fullTank = new TankSide(WATER_KEY, 1000L, 1000L);
        FakeNetwork source = new FakeNetwork().put(WATER_KEY, 500L);
        TransferFluids.Result blockedResult = new TransferFluids(blocked, TransferTier.BASIC)
            .work(source, new FluidSide[] { null, null, fullTank, null, null, null }, 2, 32);
        assertEquals(0L, blockedResult.getMoved());
        assertEquals("targetfull", blockedResult.getStatus());
        assertEquals(500L, source.amount(WATER_KEY));
    }

    @Test
    void bothModeDoesNotDrainAFluidTheExportListWants() {
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.BOTH);
        settings.exportList()
            .setFilter(0, fluidIcon(stackable(), WATER_KEY));
        settings.exportList()
            .setFluid(0, true);
        TankSide tank = new TankSide(WATER_KEY, 500L, 2000L);
        FakeNetwork network = new FakeNetwork().put(WATER_KEY, 300L);
        TransferFluids.Result result = new TransferFluids(settings, TransferTier.BASIC)
            .work(network, new FluidSide[] { null, null, tank, null, null, null }, 2, 1);
        assertEquals(250L, result.getMoved());
        assertEquals(750L, tank.amount, "network water goes into the tank, tank water stays");
        assertEquals(50L, network.amount(WATER_KEY));
    }

    @Test
    void manualFluidSidesDecideEachFaceAndAutomaticUsesTouchedFaceOnly() {
        Item waterBucket = stackable();
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.EXPORT);
        settings.exportList()
            .setFilter(0, fluidIcon(waterBucket, WATER_KEY));
        settings.exportList()
            .setFluid(0, true);
        // Face WEST (4) = OUT (tank -> network); face EAST (5) = IN (network -> tank).
        settings.sides()
            .set(SideModes.FLUIDS, 4, SideModes.OUT);
        settings.sides()
            .set(SideModes.FLUIDS, 5, SideModes.IN);
        TankSide west = new TankSide(WATER_KEY, 400L, 1000L);
        TankSide east = new TankSide(null, 0L, 300L);
        FakeNetwork network = new FakeNetwork().put(WATER_KEY, 300L);
        FluidSide[] sides = new FluidSide[6];
        sides[4] = west;
        sides[5] = east;
        TransferFluids.Result result = new TransferFluids(settings, TransferTier.BASIC).work(network, sides, 2, 32);
        assertEquals(700L, result.getMoved(), "OUT drains west into network and IN fills east from network");
        assertEquals(0L, west.amount);
        assertEquals(300L, east.amount);
        assertEquals(400L, network.amount(WATER_KEY));

        // Automatic uses only the touched face even if another face has a tank.
        TransferSettings automatic = new TransferSettings();
        automatic.setMode(TransferMode.IMPORT);
        TankSide touched = new TankSide(WATER_KEY, 500L, 1000L);
        TankSide other = new TankSide(WATER_KEY, 500L, 1000L);
        FakeNetwork autoNetwork = new FakeNetwork();
        FluidSide[] autoSides = new FluidSide[6];
        autoSides[2] = touched;
        autoSides[3] = other;
        TransferFluids.Result auto = new TransferFluids(automatic, TransferTier.BASIC)
            .work(autoNetwork, autoSides, 2, 32);
        assertEquals(500L, auto.getMoved());
        assertEquals(0L, touched.amount);
        assertEquals(500L, other.amount, "untouched face is not used on Automatic");
    }

    @Test
    void filterFluidFlagRoundTripsAndNeverMatchesItems() {
        Item bucket = stackable();
        ItemStack waterBucket = fluidIcon(bucket, WATER_KEY);
        FilterList list = new FilterList();
        assertTrue(list.setFilter(0, waterBucket));
        assertTrue(list.setFluid(0, true));
        assertTrue(list.isFluid(0));
        assertFalse(list.setExact(0, true), "a fluid entry cannot be exact");
        assertTrue(list.hasPositiveFluid());
        assertFalse(list.hasPositive(), "a fluid entry does not enable item export");
        assertFalse(list.matchesAny(stack(bucket, 1)), "fluid filters do not match the container item");
        assertFalse(list.hits(0, stack(bucket, 1)));
        assertTrue(list.acceptsFluid(WATER_KEY, false));
        assertFalse(list.acceptsFluid(LAVA_KEY, false));
        assertFalse(list.acceptsFluid(WATER_KEY, true), "blacklist inverts the whitelist result");
        list.setDeny(0, true);
        assertFalse(list.acceptsFluid(WATER_KEY, false));
        assertTrue(list.acceptsFluid(WATER_KEY, true), "deny re-allows in a blacklist");

        // Toggle cycle requires a fluid in the icon; non-fluid icons stay container items.
        list.setDeny(0, false);
        assertFalse(list.toggleFluid(1));
        assertTrue(list.setFilter(1, stack(stackable(), 1)));
        assertFalse(list.toggleFluid(1));
        assertFalse(list.isFluid(1));

        // NBT round-trip saves and restores the fluid flag.
        TransferSettings settings = new TransferSettings();
        settings.importList()
            .setFilter(0, waterBucket);
        settings.importList()
            .setFluid(0, true);
        NBTTagCompound tag = settings.writeToNBT();
        assertTrue(
            tag.getTagList("filters", 10)
                .getCompoundTagAt(0)
                .getBoolean("fluid"));
        TransferSettings loaded = TransferSettings.fromNBT(tag);
        assertTrue(
            loaded.importList()
                .isFluid(0));
        assertFalse(
            loaded.importList()
                .hasPositive());
        FilterList copied = new FilterList();
        copied.copyFrom(list);
        assertTrue(copied.isFluid(0));
        copied.clear();
        assertFalse(copied.isFluid(0));
        // An item-only import list refuses fluids, while an empty one accepts them.
        FilterList itemOnly = new FilterList();
        itemOnly.setFilter(0, stack(stackable(), 1));
        assertFalse(itemOnly.acceptsFluid(WATER_KEY, false));
        assertTrue(new FilterList().acceptsFluid(WATER_KEY, false));

        // Clearing the slot clears the fluid state too.
        list.setFilter(0, null);
        assertFalse(list.isFluid(0));
    }

    @Test
    void workerMovesFluidWhenTheTargetOnlyHasATank() {
        TankSide tank = new TankSide(WATER_KEY, 300L, 1000L);
        FakeNetwork network = new FakeNetwork();
        TransferSettings settings = new TransferSettings();
        TransferWorker worker = new TransferWorker(settings, TransferTier.BASIC);
        final List<String> statuses = new ArrayList<String>();
        TransferWorker.Host host = new TransferWorker.Host() {

            @Override
            public int touchedFace() {
                return 2;
            }

            @Override
            public boolean powered() {
                return true;
            }

            @Override
            public IInventory containerInFront() {
                return null;
            }

            @Override
            public List<IInventory> networkInventories() {
                return new ArrayList<IInventory>();
            }

            @Override
            public FluidSide fluidSide(int face) {
                return face == 2 ? tank : null;
            }

            @Override
            public TerminalFluids networkFluids() {
                return network;
            }

            @Override
            public boolean hasNetworkSystem() {
                return true;
            }

            @Override
            public void statusChanged(String status) {
                statuses.add(status);
            }

            @Override
            public void activeChanged(boolean active) {}
        };

        worker.tick(host);
        assertEquals("working", worker.status());
        assertEquals(0L, tank.amount);
        assertEquals(300L, network.amount(WATER_KEY));
        assertTrue(statuses.contains("working"));
        assertTrue(worker.isActive());

        // Next pass finds the empty tank and goes idle.
        int tick = 0;
        while (worker.cooldown() > 0 && tick < 100) {
            worker.tick(host);
            tick++;
        }
        worker.tick(host);
        assertEquals("idle", worker.status());
    }
}
