package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/** Test helpers for the processing engine: registered fake items, stores and invented machines. */
final class ProcessingTestSupport {

    private static final AtomicInteger NEXT_ID = new AtomicInteger(20000);
    private static final AtomicInteger NEXT_NAME = new AtomicInteger();

    private ProcessingTestSupport() {}

    static Item item(String name) {
        return item(name, 64);
    }

    static Item item(String name, int maxStack) {
        return registerItem(new Item().setMaxStackSize(maxStack), name);
    }

    static Item registerItem(Item item, String name) {
        item.setUnlocalizedName("scc_test_" + name + "_" + NEXT_NAME.incrementAndGet());
        registerForTests(item, NEXT_ID.getAndIncrement(), "scc_processing_test:" + name + "_" + NEXT_NAME.get());
        return item;
    }

    static Item tool(String name) {
        return item(name, 1);
    }

    /** Damage-wear tool whose fresh stack breaks after {@code maxUses} uses. */
    static Item wearTool(String name, int maxUses) {
        return registerItem(new WearToolItem(maxUses), name);
    }

    static final class WearToolItem extends Item {

        private final int maxUses;

        WearToolItem(int maxUses) {
            this.maxUses = maxUses;
            setMaxStackSize(1);
        }

        int maxUses() {
            return maxUses;
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            int damage = stack.getItemDamage();
            if (damage + 1 >= maxUses) {
                return null;
            }
            return new ItemStack(this, 1, damage + 1);
        }
    }

    @SuppressWarnings("unchecked")
    static void registerBlock(net.minecraft.block.Block block, String name) {
        try {
            RegistryNamespaced registry = net.minecraft.block.Block.blockRegistry;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            ((Map<String, Object>) objectsField.get(registry)).put(name, block);
            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ((ObjectIntIdentityMap) idMapField.get(registry)).func_148746_a(block, NEXT_ID.getAndIncrement());
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register test block", e);
        }
    }

    private static void registerForTests(Item item, int id, String name) {
        try {
            RegistryNamespaced registry = Item.itemRegistry;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, Item> objects = (Map<String, Item>) objectsField.get(registry);
            objects.put(name, item);

            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
            idMap.func_148746_a(item, id);

            Field delegateField = Item.class.getField("delegate");
            @SuppressWarnings("unchecked")
            RegistryDelegate.Delegate<Item> delegate = (RegistryDelegate.Delegate<Item>) delegateField.get(item);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register test item", e);
        }
    }

    static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    static FluidStack fluidStack(Fluid fluid, int amount) {
        try {
            java.lang.reflect.Field unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            sun.misc.Unsafe unsafe = (sun.misc.Unsafe) unsafeField.get(null);
            FluidStack stack = (FluidStack) unsafe.allocateInstance(FluidStack.class);
            java.lang.reflect.Field fluidField = FluidStack.class.getDeclaredField("fluid");
            fluidField.setAccessible(true);
            unsafe.putObject(stack, unsafe.objectFieldOffset(fluidField), fluid);
            java.lang.reflect.Field amountField = FluidStack.class.getDeclaredField("amount");
            amountField.setAccessible(true);
            unsafe.putInt(stack, unsafe.objectFieldOffset(amountField), amount);
            java.lang.reflect.Field delegateField = FluidStack.class.getDeclaredField("fluidDelegate");
            delegateField.setAccessible(true);
            unsafe.putObject(
                stack,
                unsafe.objectFieldOffset(delegateField),
                new cpw.mods.fml.common.registry.RegistryDelegate<Fluid>() {

                    @Override
                    public Fluid get() {
                        return fluid;
                    }

                    @Override
                    public String name() {
                        return fluid.getName();
                    }

                    @Override
                    public Class<Fluid> type() {
                        return Fluid.class;
                    }
                });
            return stack;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static ItemStack tagged(ItemStack stack, String key, String value) {
        if (stack.stackTagCompound == null) {
            stack.stackTagCompound = new NBTTagCompound();
        }
        stack.stackTagCompound.setString(key, value);
        return stack;
    }

    static ItemKey key(Item item) {
        return ItemKey.of(stack(item, 1));
    }

    static ItemKey key(Item item, int damage) {
        return ItemKey.of(stack(item, 1, damage));
    }

    static class TestStore implements ItemStore {

        private final Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();

        TestStore put(ItemStack stack) {
            ItemKey key = ItemKey.of(stack);
            Long current = items.get(key);
            items.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + stack.stackSize));
            return this;
        }

        TestStore put(Item item, int amount) {
            return put(stack(item, amount));
        }

        long total() {
            long total = 0L;
            for (Long value : items.values()) {
                total += value == null ? 0L : value.longValue();
            }
            return total;
        }

        @Override
        public Map<ItemKey, Long> list() {
            return new LinkedHashMap<ItemKey, Long>(items);
        }

        @Override
        public long count(ItemKey key) {
            Long value = items.get(key);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            if (input == null || input.stackSize <= 0 || input.getItem() == null) {
                return input;
            }
            ItemKey key = ItemKey.of(input);
            if (!simulate) {
                Long current = items.get(key);
                items.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + input.stackSize));
            }
            return null;
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            if (key == null || amount <= 0) {
                return null;
            }
            Long current = items.get(key);
            long have = current == null ? 0L : current.longValue();
            int taken = (int) Math.min(Math.min(amount, have), Integer.MAX_VALUE);
            if (taken <= 0) {
                return null;
            }
            if (!simulate) {
                long left = have - taken;
                if (left > 0L) {
                    items.put(key, Long.valueOf(left));
                } else {
                    items.remove(key);
                }
            }
            return key.toStack(taken);
        }
    }

    static final class TestFluidStore implements FluidStore {

        private final Map<FluidKey, Long> amounts = new LinkedHashMap<FluidKey, Long>();

        TestFluidStore put(FluidKey key, long amount) {
            if (key != null && amount > 0L) {
                Long current = amounts.get(key);
                amounts.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
            }
            return this;
        }

        long total() {
            long total = 0L;
            for (Long value : amounts.values()) {
                total += value == null ? 0L : value.longValue();
            }
            return total;
        }

        @Override
        public long getAmount(FluidKey fluid) {
            Long value = amounts.get(fluid);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public long drain(FluidKey fluid, long amount, boolean simulate) {
            if (fluid == null || amount <= 0L) {
                return 0L;
            }
            long have = getAmount(fluid);
            long taken = Math.min(have, amount);
            if (taken > 0L && !simulate) {
                long left = have - taken;
                if (left > 0L) {
                    amounts.put(fluid, Long.valueOf(left));
                } else {
                    amounts.remove(fluid);
                }
            }
            return taken;
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            if (fluid == null || amount <= 0L) {
                return 0L;
            }
            if (!simulate) {
                Long current = amounts.get(fluid);
                amounts.put(fluid, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
            }
            return amount;
        }
    }

    /** Invented machine with distinct tool, input and output slots and a simple cook loop. */
    static final class FakeMachine implements MachineTarget {

        final String id;
        final String type;
        boolean available = true;
        boolean busy;
        boolean running;
        boolean busyWhileRunning;
        boolean keepContentsWhenGone = true;
        boolean autoStart = true;
        boolean refuseAll;
        int remaining;
        int cookTicks;
        int toolCapacity = 2;
        int inputCapacity = 256;
        final Map<ItemKey, Integer> tools = new LinkedHashMap<ItemKey, Integer>();
        final Map<ItemKey, Integer> inputs = new LinkedHashMap<ItemKey, Integer>();
        final Map<ItemKey, Integer> outputs = new LinkedHashMap<ItemKey, Integer>();
        final Map<FluidKey, Integer> fluids = new LinkedHashMap<FluidKey, Integer>();
        final Map<FluidKey, Integer> outputFluids = new LinkedHashMap<FluidKey, Integer>();
        boolean acceptFluids = true;
        int fluidCapacity = 100000;
        String refusal;
        String stall;
        int progress = -1;
        int maxProgress = -1;
        boolean hasFuelSlot;
        boolean fuelRefuse;
        int fuelCapacity = 64;
        ItemKey fuelKey;
        int fuelCount;
        boolean acceptsEnergy = true;
        boolean energyRefuse;
        long energyStored;
        long energyCapacity = 10000;
        final List<String> events = new ArrayList<String>();
        TaughtRecipe activeRecipe;
        ItemKey extraOutputKey;
        int extraOutputCount;

        FakeMachine(String id, String type) {
            this.id = id;
            this.type = type;
        }

        FakeMachine attach(TaughtRecipe recipe, int ticks) {
            this.activeRecipe = recipe;
            this.cookTicks = Math.max(0, ticks);
            return this;
        }

        void tick() {
            if (!available) {
                return;
            }
            if (running) {
                if (remaining > 0) {
                    remaining--;
                }
                if (remaining <= 0) {
                    finishRun();
                }
                return;
            }
            if (!autoStart || busy || activeRecipe == null) {
                return;
            }
            if (!hasRunInputs()) {
                return;
            }
            remaining = cookTicks;
            running = true;
            if (busyWhileRunning) {
                busy = true;
            }
            if (remaining > 0) {
                remaining--;
            }
            if (remaining <= 0) {
                finishRun();
            }
        }

        private boolean hasRunInputs() {
            for (Map.Entry<ItemKey, Long> entry : activeRecipe.consumedPerRun()
                .entrySet()) {
                Integer have = inputs.get(entry.getKey());
                if (have == null || have.intValue() < entry.getValue()
                    .longValue()) {
                    return false;
                }
            }
            for (RecipeFluid fluid : activeRecipe.fluidIngredients()) {
                Integer have = fluids.get(fluid.fluid());
                if (have == null || have.intValue() < fluid.amount()) {
                    return false;
                }
            }
            return true;
        }

        private void finishRun() {
            events.add("machine:finish");
            for (Map.Entry<ItemKey, Long> entry : activeRecipe.consumedPerRun()
                .entrySet()) {
                remove(
                    inputs,
                    entry.getKey(),
                    entry.getValue()
                        .intValue());
            }
            for (RecipeFluid fluid : activeRecipe.fluidIngredients()) {
                removeFluid(fluid.fluid(), fluid.amount());
            }
            for (RecipeFluid fluid : activeRecipe.fluidOutputs()) {
                addFluid(outputFluids, fluid.fluid(), fluid.amount());
            }
            add(outputs, activeRecipe.output(), activeRecipe.outputCount());
            if (extraOutputKey != null && extraOutputCount > 0) {
                add(outputs, extraOutputKey, extraOutputCount);
            }
            running = false;
            if (busyWhileRunning) {
                busy = false;
            }
        }

        private static void add(Map<ItemKey, Integer> map, ItemKey key, int amount) {
            Integer current = map.get(key);
            map.put(key, Integer.valueOf((current == null ? 0 : current.intValue()) + amount));
        }

        private static int remove(Map<ItemKey, Integer> map, ItemKey key, int amount) {
            Integer current = map.get(key);
            int have = current == null ? 0 : current.intValue();
            int taken = Math.min(have, amount);
            if (have - taken > 0) {
                map.put(key, Integer.valueOf(have - taken));
            } else {
                map.remove(key);
            }
            return taken;
        }

        private static void addFluid(Map<FluidKey, Integer> map, FluidKey key, int amount) {
            if (key == null || amount <= 0) {
                return;
            }
            Integer current = map.get(key);
            map.put(key, Integer.valueOf((current == null ? 0 : current.intValue()) + amount));
        }

        private int removeFluid(FluidKey key, int amount) {
            Integer current = fluids.get(key);
            int have = current == null ? 0 : current.intValue();
            int taken = Math.min(have, amount);
            if (have - taken > 0) {
                fluids.put(key, Integer.valueOf(have - taken));
            } else {
                fluids.remove(key);
            }
            return taken;
        }

        void putTool(ItemStack stack) {
            add(tools, ItemKey.of(stack), stack.stackSize);
        }

        void putInput(ItemStack stack) {
            add(inputs, ItemKey.of(stack), stack.stackSize);
        }

        void putOutput(ItemStack stack) {
            add(outputs, ItemKey.of(stack), stack.stackSize);
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public String machineType() {
            return type;
        }

        @Override
        public boolean available() {
            return available;
        }

        @Override
        public boolean busy() {
            return busy;
        }

        @Override
        public boolean running() {
            return running;
        }

        @Override
        public int progress() {
            return progress;
        }

        @Override
        public int maxProgress() {
            return maxProgress;
        }

        @Override
        public String stallReason(TaughtRecipe recipe) {
            return stall != null ? stall : refusal(recipe);
        }

        @Override
        public List<ItemKey> heldTools() {
            List<ItemKey> keys = new ArrayList<ItemKey>();
            for (Map.Entry<ItemKey, Integer> entry : tools.entrySet()) {
                if (entry.getValue() != null && entry.getValue()
                    .intValue() > 0) {
                    keys.add(entry.getKey());
                }
            }
            return keys;
        }

        @Override
        public int countTool(ItemKey key) {
            Integer count = tools.get(key);
            return count == null ? 0 : count.intValue();
        }

        @Override
        public int insertTool(ItemKey key, int count) {
            if (!available || count <= 0) {
                return 0;
            }
            events.add("insertTool:" + key + ":" + count);
            Integer current = tools.get(key);
            if (current != null && current.intValue() > 0) {
                return 0;
            }
            if (tools.size() >= toolCapacity) {
                return 0;
            }
            tools.put(key, Integer.valueOf(1));
            return 1;
        }

        @Override
        public int takeTool(ItemKey key, int count) {
            if (count <= 0) {
                return 0;
            }
            events.add("takeTool:" + key + ":" + count);
            if (!available && !keepContentsWhenGone) {
                return 0;
            }
            return remove(tools, key, count);
        }

        @Override
        public int countIngredient(ItemKey key) {
            Integer count = inputs.get(key);
            return count == null ? 0 : count.intValue();
        }

        @Override
        public boolean hasStoredItemContents() {
            return !inputs.isEmpty() || !tools.isEmpty();
        }

        @Override
        public boolean hasInputFluidContents() {
            return !fluids.isEmpty();
        }

        @Override
        public boolean hasOutputItemContents() {
            return !outputs.isEmpty();
        }

        @Override
        public boolean hasOutputFluidContents() {
            return !outputFluids.isEmpty();
        }

        @Override
        public Map<ItemKey, Integer> inputContents() {
            Map<ItemKey, Integer> copy = new LinkedHashMap<ItemKey, Integer>();
            for (Map.Entry<ItemKey, Integer> entry : inputs.entrySet()) {
                if (entry.getValue() != null && entry.getValue()
                    .intValue() > 0) {
                    copy.put(entry.getKey(), entry.getValue());
                }
            }
            return copy;
        }

        @Override
        public int insertIngredient(ItemKey key, int count) {
            if (count <= 0) {
                return 0;
            }
            events.add("insertIngredient:" + key + ":" + count);
            if (!available || refuseAll) {
                return 0;
            }
            int total = 0;
            for (Integer value : inputs.values()) {
                total += value == null ? 0 : value.intValue();
            }
            int room = Math.max(0, inputCapacity - total);
            int accepted = Math.min(Math.min(count, room), 64);
            if (accepted > 0) {
                add(inputs, key, accepted);
            }
            return accepted;
        }

        @Override
        public int takeIngredient(ItemKey key, int count) {
            if (count <= 0) {
                return 0;
            }
            events.add("takeIngredient:" + key + ":" + count);
            if (!available && !keepContentsWhenGone) {
                return 0;
            }
            return remove(inputs, key, count);
        }

        @Override
        public Map<ItemKey, Integer> outputContents() {
            Map<ItemKey, Integer> copy = new LinkedHashMap<ItemKey, Integer>();
            if (!available && !keepContentsWhenGone) {
                return copy;
            }
            for (Map.Entry<ItemKey, Integer> entry : outputs.entrySet()) {
                if (entry.getValue() != null && entry.getValue()
                    .intValue() > 0) {
                    copy.put(entry.getKey(), entry.getValue());
                }
            }
            return copy;
        }

        @Override
        public int takeOutput(ItemKey key, int count) {
            if (count <= 0) {
                return 0;
            }
            events.add("takeOutput:" + key + ":" + count);
            if (!available && !keepContentsWhenGone) {
                return 0;
            }
            return remove(outputs, key, count);
        }

        @Override
        public boolean acceptsFluids() {
            return acceptFluids;
        }

        @Override
        public int countFluid(FluidKey key) {
            Integer count = fluids.get(key);
            return count == null ? 0 : count.intValue();
        }

        @Override
        public int insertFluid(FluidKey key, int amount) {
            if (!available || !acceptFluids || amount <= 0) {
                return 0;
            }
            int total = 0;
            for (Integer value : fluids.values()) {
                total += value == null ? 0 : value.intValue();
            }
            int room = Math.max(0, fluidCapacity - total);
            int accepted = Math.min(amount, room);
            if (accepted > 0) {
                Integer current = fluids.get(key);
                fluids.put(key, Integer.valueOf((current == null ? 0 : current.intValue()) + accepted));
            }
            return accepted;
        }

        @Override
        public int takeFluid(FluidKey key, int amount) {
            if (amount <= 0 || (!available && !keepContentsWhenGone)) {
                return 0;
            }
            return removeFluid(key, amount);
        }

        @Override
        public String refusal(TaughtRecipe recipe) {
            return refusal;
        }

        @Override
        public Map<FluidKey, Integer> outputFluids() {
            Map<FluidKey, Integer> copy = new LinkedHashMap<FluidKey, Integer>();
            for (Map.Entry<FluidKey, Integer> entry : outputFluids.entrySet()) {
                if (entry.getValue() != null && entry.getValue()
                    .intValue() > 0) {
                    copy.put(entry.getKey(), entry.getValue());
                }
            }
            return copy;
        }

        @Override
        public int takeOutputFluid(FluidKey key, int amount) {
            if (key == null || amount <= 0) {
                return 0;
            }
            Integer current = outputFluids.get(key);
            int have = current == null ? 0 : current.intValue();
            int taken = Math.min(amount, have);
            if (taken > 0) {
                if (have - taken > 0) {
                    outputFluids.put(key, Integer.valueOf(have - taken));
                } else {
                    outputFluids.remove(key);
                }
            }
            return taken;
        }

        @Override
        public Map<FluidKey, Integer> inputFluids() {
            Map<FluidKey, Integer> copy = new LinkedHashMap<FluidKey, Integer>();
            for (Map.Entry<FluidKey, Integer> entry : fluids.entrySet()) {
                if (entry.getValue() != null && entry.getValue()
                    .intValue() > 0) {
                    copy.put(entry.getKey(), entry.getValue());
                }
            }
            return copy;
        }

        @Override
        public boolean hasFuelSlot() {
            return hasFuelSlot;
        }

        @Override
        public int countFuelItems() {
            return fuelCount;
        }

        @Override
        public boolean acceptsFuelItem(ItemKey key) {
            if (!hasFuelSlot || fuelRefuse || key == null) {
                return false;
            }
            return fuelKey == null || fuelKey.equals(key);
        }

        @Override
        public int insertFuelItem(ItemKey key, int count) {
            if (count <= 0 || !acceptsFuelItem(key)) {
                return 0;
            }
            int room = Math.max(0, fuelCapacity - fuelCount);
            int accepted = Math.min(count, room);
            if (accepted > 0) {
                if (fuelKey == null) {
                    fuelKey = key;
                }
                fuelCount += accepted;
            }
            return accepted;
        }

        @Override
        public boolean acceptsEnergy() {
            return acceptsEnergy && !energyRefuse;
        }

        @Override
        public long energyStored() {
            return energyStored;
        }

        @Override
        public long energyCapacity() {
            return energyCapacity;
        }

        @Override
        public long insertEnergy(long amount) {
            if (amount <= 0 || !acceptsEnergy()) {
                return 0L;
            }
            long room = Math.max(0L, energyCapacity - energyStored);
            long accepted = Math.min(amount, room);
            energyStored += accepted;
            return accepted;
        }

        @Override
        public Object owner() {
            return claimedBy;
        }

        private Object claimedBy;

        @Override
        public boolean claim(Object owner) {
            if (claimedBy == null || claimedBy == owner) {
                claimedBy = owner;
                return true;
            }
            return false;
        }

        @Override
        public void release(Object owner) {
            if (claimedBy == owner) {
                claimedBy = null;
            }
        }
    }
}
