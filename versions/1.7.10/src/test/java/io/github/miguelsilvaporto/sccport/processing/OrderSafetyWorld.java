package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.processing.OneAtATimeTest.FaithfulMachine;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestFluidStore;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * In-memory world for order safety tests. It keeps loaded chunks, calculators and machines like
 * the game: slot objects are rebuilt on every call, a chunk reload replaces every tile entity
 * with a fresh object carrying the saved contents, an old tile entity target still answers
 * available like a stale chunk reference, and the player can take or put items by hand.
 */
final class OrderSafetyWorld {

    static final class CellKey {

        private final int x;
        private final int y;
        private final int z;

        CellKey(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof CellKey)) {
                return false;
            }
            CellKey key = (CellKey) other;
            return x == key.x && y == key.y && z == key.z;
        }

        @Override
        public int hashCode() {
            int result = x;
            result = 31 * result + y;
            result = 31 * result + z;
            return result;
        }
    }

    static final class MachineTile extends TileEntity {

        final String type;
        FaithfulMachine state;
        boolean broken;
        boolean changedByPlayer;

        MachineTile(String type, FaithfulMachine state) {
            this.type = type;
            this.state = state;
        }
    }

    static final class CalculatorTile extends TileEntity {

        ProcessingSettings settings;
        SccTier tier;
        boolean redstonePowered;

        CalculatorTile(ProcessingSettings settings, SccTier tier) {
            this.settings = settings == null ? new ProcessingSettings() : settings;
            this.tier = tier == null ? SccTier.BASIC : tier;
        }

        CalculatorTile copy() {
            CalculatorTile copy = new CalculatorTile(settings.copy(), tier);
            copy.redstonePowered = redstonePowered;
            return copy;
        }
    }

    static final class FakeMachine {

        final FakeNetwork network;
        final int x;
        final int y;
        final int z;
        final String type;
        MachineTile tile;

        FakeMachine(FakeNetwork network, int x, int y, int z, String type) {
            this.network = network;
            this.x = x;
            this.y = y;
            this.z = z;
            this.type = type == null ? TaughtRecipe.ANY_MACHINE : type;
            this.tile = new MachineTile(this.type, new FaithfulMachine(this.type, this.type));
        }

        FaithfulMachine state() {
            return tile.state;
        }
    }

    static final class FakeCalculator {

        final FakeNetwork network;
        final int x;
        final int y;
        final int z;
        CalculatorTile tile;
        FakeMachine machine;
        boolean broken;

        FakeCalculator(FakeNetwork network, int x, int y, int z, FakeMachine machine, ProcessingSettings settings,
            SccTier tier) {
            this.network = network;
            this.x = x;
            this.y = y;
            this.z = z;
            this.machine = machine;
            this.tile = new CalculatorTile(settings, tier);
        }

        String machineId() {
            return machine == null ? "" : "calculator:" + x + "," + y + "," + z + ":" + machine.type;
        }
    }

    final class FakeNetwork {

        final String key;
        final int anchorX;
        final int anchorY;
        final int anchorZ;
        final TestStore rawStorage = new TestStore();
        final TestFluidStore rawFluids = new TestFluidStore();
        final FullableStore storage = new FullableStore(rawStorage);
        final List<FakeCalculator> calculators = new ArrayList<FakeCalculator>();
        boolean storageFull;

        FakeNetwork(String key, int anchorX, int anchorY, int anchorZ) {
            this.key = key;
            this.anchorX = anchorX;
            this.anchorY = anchorY;
            this.anchorZ = anchorZ;
        }

        FakeHost host() {
            return new FakeHost(this);
        }
    }

    static final class FullableStore implements ItemStore {

        private final TestStore delegate;
        boolean full;

        FullableStore(TestStore delegate) {
            this.delegate = delegate;
        }

        @Override
        public Map<ItemKey, Long> list() {
            return delegate.list();
        }

        @Override
        public long count(ItemKey key) {
            return delegate.count(key);
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            if (full && input != null) {
                return input.copy();
            }
            return delegate.insert(input, simulate);
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            return delegate.extract(key, amount, simulate);
        }
    }

    static final class TileMachineTarget implements MachineTarget {

        private final OrderSafetyWorld world;
        final FakeCalculator calculator;
        final MachineTile tile;
        final String id;
        final String type;

        TileMachineTarget(OrderSafetyWorld world, FakeCalculator calculator, MachineTile tile) {
            this.world = world;
            this.calculator = calculator;
            this.tile = tile;
            this.type = tile.type;
            this.id = calculator.machineId();
        }

        private FaithfulMachine state() {
            return tile.state;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public Object machineIdentity() {
            return tile;
        }

        @Override
        public String machineType() {
            return type;
        }

        @Override
        public boolean available() {
            return !tile.broken && state().available;
        }

        @Override
        public boolean salvageAfterGone() {
            return !tile.broken;
        }

        @Override
        public boolean busy() {
            return state().busy();
        }

        @Override
        public boolean running() {
            return state().running();
        }

        @Override
        public int progress() {
            return state().progress();
        }

        @Override
        public int maxProgress() {
            return state().maxProgress();
        }

        @Override
        public String stallReason(TaughtRecipe recipe) {
            if (!world.powered) {
                return "No power";
            }
            return state().stallReason(recipe);
        }

        @Override
        public List<ItemKey> heldTools() {
            return state().heldTools();
        }

        @Override
        public int countTool(ItemKey key) {
            return state().countTool(key);
        }

        @Override
        public int insertTool(ItemKey key, int count) {
            return state().insertTool(key, count);
        }

        @Override
        public int takeTool(ItemKey key, int count) {
            return state().takeTool(key, count);
        }

        @Override
        public int countIngredient(ItemKey key) {
            return state().countIngredient(key);
        }

        @Override
        public int insertIngredient(ItemKey key, int count) {
            return state().insertIngredient(key, count);
        }

        @Override
        public int takeIngredient(ItemKey key, int count) {
            return state().takeIngredient(key, count);
        }

        @Override
        public Map<ItemKey, Integer> outputContents() {
            return state().outputContents();
        }

        @Override
        public boolean hasStoredItemContents() {
            return state().hasStoredItemContents();
        }

        @Override
        public boolean hasInputFluidContents() {
            return state().hasInputFluidContents();
        }

        @Override
        public boolean hasOutputItemContents() {
            return state().hasOutputItemContents();
        }

        @Override
        public boolean hasOutputFluidContents() {
            return state().hasOutputFluidContents();
        }

        @Override
        public int takeOutput(ItemKey key, int count) {
            return state().takeOutput(key, count);
        }

        @Override
        public int countFluid(FluidKey key) {
            return state().countFluid(key);
        }

        @Override
        public int insertFluid(FluidKey key, int amount) {
            return state().insertFluid(key, amount);
        }

        @Override
        public int takeFluid(FluidKey key, int amount) {
            return state().takeFluid(key, amount);
        }

        @Override
        public Map<FluidKey, Integer> outputFluids() {
            return state().outputFluids();
        }

        @Override
        public int takeOutputFluid(FluidKey key, int amount) {
            return state().takeOutputFluid(key, amount);
        }

        @Override
        public boolean acceptsFluids() {
            return state().acceptsFluids();
        }

        @Override
        public Map<FluidKey, Integer> inputFluids() {
            return state().inputFluids();
        }

        @Override
        public Map<ItemKey, Integer> inputContents() {
            return state().inputContents();
        }

        @Override
        public String refusal(TaughtRecipe recipe) {
            return state().refusal(recipe);
        }

        @Override
        public boolean hasSpecialSlot() {
            return state().hasSpecialSlot();
        }

        @Override
        public ItemKey specialSlotItem() {
            return state().specialSlotItem();
        }

        @Override
        public int insertSpecialItem(ItemKey key, int count) {
            return state().insertSpecialItem(key, count);
        }

        @Override
        public int takeSpecialItem(ItemKey key, int count) {
            return state().takeSpecialItem(key, count);
        }

        @Override
        public Object owner() {
            return state().owner();
        }

        @Override
        public boolean claim(Object owner) {
            return state().claim(owner);
        }

        @Override
        public void release(Object owner) {
            state().release(owner);
        }
    }

    final class FakeHost implements ProcessingOrderHost {

        final FakeNetwork network;

        FakeHost(FakeNetwork network) {
            this.network = network;
        }

        @Override
        public int anchorX() {
            return network.anchorX;
        }

        @Override
        public int anchorY() {
            return network.anchorY;
        }

        @Override
        public int anchorZ() {
            return network.anchorZ;
        }

        @Override
        public ItemStore storage() {
            if (!chunkLoaded(network.anchorX, network.anchorZ)) {
                return null;
            }
            network.storage.full = network.storageFull;
            return network.storage;
        }

        @Override
        public FluidStore fluids() {
            if (!chunkLoaded(network.anchorX, network.anchorZ)) {
                return FluidStore.empty();
            }
            return network.rawFluids;
        }

        @Override
        public List<MachineSlot> machines() {
            List<MachineSlot> slots = new ArrayList<MachineSlot>();
            if (!chunkLoaded(network.anchorX, network.anchorZ)) {
                return slots;
            }
            for (FakeCalculator calculator : network.calculators) {
                if (calculator.broken || calculator.machine == null) {
                    continue;
                }
                if (!chunkLoaded(calculator.x, calculator.z)
                    || !chunkLoaded(calculator.machine.x, calculator.machine.z)) {
                    continue;
                }
                if (calculator.machine.tile.broken) {
                    continue;
                }
                MachineTile tile = calculator.machine.tile;
                slots.add(
                    new MachineSlot(
                        calculator.x,
                        calculator.y,
                        calculator.z,
                        new TileMachineTarget(OrderSafetyWorld.this, calculator, tile),
                        calculator.tile.settings,
                        calculator.tile.redstonePowered,
                        calculator.tile.tier));
            }
            return slots;
        }

        @Override
        public String networkKey() {
            return network.key;
        }

        @Override
        public long worldTicks() {
            return ticks;
        }

        @Override
        public boolean machineSlotGone(int x, int y, int z, String machineId) {
            if (!chunkLoaded(x, z)) {
                return false;
            }
            FakeCalculator calculator = calculatorAt(x, y, z);
            if (calculator == null || calculator.broken) {
                return true;
            }
            if (calculator.machine == null) {
                return true;
            }
            if (!chunkLoaded(calculator.machine.x, calculator.machine.z)) {
                return false;
            }
            return !calculator.machineId()
                .equals(machineId);
        }

        @Override
        public boolean machineLoaded(String machineId) {
            FakeMachine machine = machinesById.get(machineId);
            if (machine == null) {
                return true;
            }
            return chunkLoaded(machine.x, machine.z);
        }

        @Override
        public void progress(int x, int y, int z, boolean working, String status, String message, long delivered,
            long target, long runsDone, long runsPlanned) {}

        @Override
        public void clearProgress(int x, int y, int z) {}
    }

    final Map<CellKey, FakeCalculator> calculators = new LinkedHashMap<CellKey, FakeCalculator>();
    final Map<CellKey, FakeMachine> machines = new LinkedHashMap<CellKey, FakeMachine>();
    final Map<String, FakeMachine> machinesById = new LinkedHashMap<String, FakeMachine>();
    final List<FakeNetwork> networks = new ArrayList<FakeNetwork>();
    final TestStore player = new TestStore();
    private final List<Long> loadedChunkKeys = new ArrayList<Long>();
    long ticks;
    boolean powered = true;

    FakeNetwork network(String key, int anchorX, int anchorY, int anchorZ) {
        FakeNetwork network = new FakeNetwork(key, anchorX, anchorY, anchorZ);
        networks.add(network);
        loadChunkAt(anchorX, anchorZ);
        return network;
    }

    private static long chunkKey(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) ^ (chunkZ & 0xffffffffL);
    }

    boolean chunkLoaded(int x, int z) {
        return loadedChunkKeys.contains(Long.valueOf(chunkKey(x >> 4, z >> 4)));
    }

    void unloadChunkAt(int x, int z) {
        loadedChunkKeys.remove(Long.valueOf(chunkKey(x >> 4, z >> 4)));
    }

    void loadChunkAt(int x, int z) {
        Long key = Long.valueOf(chunkKey(x >> 4, z >> 4));
        if (!loadedChunkKeys.add(key)) {
            return;
        }
        int chunkX = x >> 4;
        int chunkZ = z >> 4;
        for (FakeCalculator calculator : calculators.values()) {
            if ((calculator.x >> 4) == chunkX && (calculator.z >> 4) == chunkZ && !calculator.broken) {
                calculator.tile = calculator.tile.copy();
            }
        }
        for (FakeMachine machine : machines.values()) {
            if ((machine.x >> 4) == chunkX && (machine.z >> 4) == chunkZ) {
                MachineTile old = machine.tile;
                machine.tile = new MachineTile(old.type, copyState(old.state));
                if (old.broken) {
                    machine.tile.broken = true;
                }
            }
        }
    }

    FakeMachine placeMachine(FakeNetwork network, String type, int x, int y, int z) {
        FakeMachine machine = new FakeMachine(network, x, y, z, type);
        machines.put(new CellKey(x, y, z), machine);
        loadChunkAt(x, z);
        return machine;
    }

    FakeCalculator placeCalculator(FakeNetwork network, int x, int y, int z, FakeMachine machine,
        ProcessingSettings settings, SccTier tier) {
        FakeCalculator calculator = new FakeCalculator(network, x, y, z, machine, settings, tier);
        calculators.put(new CellKey(x, y, z), calculator);
        network.calculators.add(calculator);
        loadChunkAt(x, z);
        registerMachineId(calculator);
        return calculator;
    }

    private void registerMachineId(FakeCalculator calculator) {
        if (calculator.machine != null) {
            machinesById.put(calculator.machineId(), calculator.machine);
        }
    }

    FakeCalculator calculatorAt(int x, int y, int z) {
        return calculators.get(new CellKey(x, y, z));
    }

    void turnCalculator(FakeCalculator calculator, FakeMachine machine) {
        calculator.machine = machine;
        registerMachineId(calculator);
    }

    void breakCalculator(FakeCalculator calculator) {
        calculator.broken = true;
    }

    void breakMachine(FakeMachine machine, boolean dropContents) {
        if (dropContents) {
            FaithfulMachine state = machine.tile.state;
            dropItems(machine.network.rawStorage, state.inputs);
            dropItems(machine.network.rawStorage, state.tools);
            dropItems(machine.network.rawStorage, state.outputs);
            dropItems(machine.network.rawStorage, state.progressItems);
            if (state.special != null) {
                machine.network.rawStorage.put(state.special.toStack(1));
            }
            dropFluids(machine.network.rawFluids, state.fluids);
            dropFluids(machine.network.rawFluids, state.outputFluids);
            dropFluids(machine.network.rawFluids, state.progressFluids);
            clearState(state);
        }
        machine.tile.broken = true;
        machine.tile.state.available = false;
    }

    private static void dropItems(TestStore store, Map<ItemKey, Integer> map) {
        for (Map.Entry<ItemKey, Integer> entry : map.entrySet()) {
            int amount = entry.getValue() == null ? 0 : entry.getValue().intValue();
            if (entry.getKey() != null && amount > 0) {
                store.put(entry.getKey().toStack(amount));
            }
        }
    }

    private static void dropFluids(TestFluidStore store, Map<FluidKey, Integer> map) {
        for (Map.Entry<FluidKey, Integer> entry : map.entrySet()) {
            int amount = entry.getValue() == null ? 0 : entry.getValue().intValue();
            if (entry.getKey() != null && amount > 0) {
                store.put(entry.getKey(), amount);
            }
        }
    }

    private static void clearState(FaithfulMachine state) {
        state.inputs.clear();
        state.tools.clear();
        state.outputs.clear();
        state.fluids.clear();
        state.outputFluids.clear();
        state.progressItems.clear();
        state.progressFluids.clear();
        state.special = null;
    }

    void tickMachines() {
        for (FakeMachine machine : machines.values()) {
            if (!chunkLoaded(machine.x, machine.z) || machine.tile.broken) {
                continue;
            }
            if (powered) {
                machine.tile.state.tick();
            }
        }
    }

    void setPower(boolean on) {
        powered = on;
    }

    int takeToolByPlayer(FakeMachine machine, ItemKey key) {
        int taken = machine.tile.state.takeTool(key, 64);
        if (taken > 0) {
            player.put(key.toStack(taken));
            machine.tile.changedByPlayer = true;
        }
        return taken;
    }

    int takeSpecialByPlayer(FakeMachine machine) {
        ItemKey key = machine.tile.state.special;
        if (key == null) {
            return 0;
        }
        int taken = machine.tile.state.takeSpecialItem(key, 1);
        if (taken > 0) {
            player.put(key.toStack(taken));
            machine.tile.changedByPlayer = true;
        }
        return taken;
    }

    int takeInputByPlayer(FakeMachine machine, ItemKey key, int amount) {
        int taken = machine.tile.state.takeIngredient(key, amount);
        if (taken > 0) {
            player.put(key.toStack(taken));
            machine.tile.changedByPlayer = true;
        }
        return taken;
    }

    int takeOutputByPlayer(FakeMachine machine, ItemKey key, int amount) {
        int taken = machine.tile.state.takeOutput(key, amount);
        if (taken > 0) {
            player.put(key.toStack(taken));
            machine.tile.changedByPlayer = true;
        }
        return taken;
    }

    void putItemByPlayer(ItemKey key, int amount) {
        if (!machines.isEmpty()) {
            machines.values().iterator().next().network.rawStorage.put(key.toStack(amount));
        }
    }

    private FakeNetwork networkOf(FakeMachine machine) {
        return machine.network;
    }

    void returnPlayerItemsToStorage(FakeNetwork network) {
        Map<ItemKey, Long> list = player.list();
        for (Map.Entry<ItemKey, Long> entry : list.entrySet()) {
            long amount = entry.getValue() == null ? 0L : entry.getValue().longValue();
            if (amount <= 0L) {
                continue;
            }
            network.rawStorage.put(entry.getKey().toStack((int) Math.min(Integer.MAX_VALUE, amount)));
            player.extract(entry.getKey(), (int) Math.min(Integer.MAX_VALUE, amount), false);
        }
    }

    void putToolByPlayer(FakeMachine machine, ItemKey key) {
        ItemStack available = player.extract(key, 1, false);
        if (available != null && available.stackSize > 0) {
            int accepted = machine.tile.state.insertTool(key, 1);
            if (accepted > 0) {
                available.stackSize -= accepted;
            }
            if (available.stackSize > 0) {
                player.put(available);
            }
        }
    }

    long totalItems() {
        long total = 0L;
        for (FakeNetwork network : networks) {
            for (Long amount : network.rawStorage.list().values()) {
                total += amount == null ? 0L : amount.longValue();
            }
        }
        for (FakeMachine machine : machines.values()) {
            total += machine.tile.state.totalItems();
        }
        for (Long amount : player.list().values()) {
            total += amount == null ? 0L : amount.longValue();
        }
        return total;
    }

    long totalFluids() {
        long total = 0L;
        for (FakeNetwork network : networks) {
            total += network.rawFluids.total();
        }
        for (FakeMachine machine : machines.values()) {
            total += machine.tile.state.totalFluids();
        }
        return total;
    }

    long totalItemsWithJobs(Iterable<ProcessingOrderJob> jobs) {
        long total = totalItems();
        for (ProcessingOrderJob job : jobs) {
            if (job == null) {
                continue;
            }
            for (Long amount : job.stock().list().values()) {
                total += amount == null ? 0L : amount.longValue();
            }
            for (Long amount : job.pendingItems().values()) {
                total += amount == null ? 0L : amount.longValue();
            }
        }
        return total;
    }

    long totalFluidsWithJobs(Iterable<ProcessingOrderJob> jobs) {
        long total = totalFluids();
        for (ProcessingOrderJob job : jobs) {
            if (job == null) {
                continue;
            }
            for (Long amount : job.pendingFluids().values()) {
                total += amount == null ? 0L : amount.longValue();
            }
        }
        return total;
    }

    private static FaithfulMachine copyState(FaithfulMachine source) {
        source.observe();
        FaithfulMachine copy = new FaithfulMachine(source.id, source.type);
        copy.available = source.available;
        copy.refusal = source.refusal;
        copy.stopReason = source.stopReason;
        copy.autoStart = source.autoStart;
        copy.busyWhileRunning = source.busyWhileRunning;
        copy.cookTicks = source.cookTicks;
        copy.inputCapacity = source.inputCapacity;
        copy.fluidCapacity = source.fluidCapacity;
        copy.outputCapacity = source.outputCapacity;
        copy.outputFluidCapacity = source.outputFluidCapacity;
        copy.toolCapacity = source.toolCapacity;
        copy.inputs.putAll(source.inputs);
        copy.tools.putAll(source.tools);
        copy.outputs.putAll(source.outputs);
        copy.fluids.putAll(source.fluids);
        copy.outputFluids.putAll(source.outputFluids);
        copy.progressItems.putAll(source.progressItems);
        copy.progressFluids.putAll(source.progressFluids);
        copy.special = source.special;
        copy.activeRecipe = source.activeRecipe;
        copy.runningRecipe = source.runningRecipe;
        copy.recipes.addAll(source.recipes);
        copy.progress = source.progress;
        copy.maxProgress = source.maxProgress;
        copy.running = source.running;
        copy.outputBlocked = source.outputBlocked;
        copy.maxRunsInside = source.maxRunsInside;
        return copy;
    }
}
