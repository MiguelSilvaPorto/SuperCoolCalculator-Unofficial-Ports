package io.github.miguelsilvaporto.sccport.order;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import sun.misc.Unsafe;

/** Synthetic items, fluids and inventories for order tests; no Minecraft bootstrap needed. */
final class OrderTestSupport {

    private static final Unsafe UNSAFE;
    private static final long FLUID_OFFSET;
    private static final long AMOUNT_OFFSET;
    private static final long TAG_OFFSET;
    private static final long DELEGATE_OFFSET;

    static {
        try {
            Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            UNSAFE = (Unsafe) unsafeField.get(null);
            FLUID_OFFSET = offset("fluid");
            AMOUNT_OFFSET = offset("amount");
            TAG_OFFSET = offset("tag");
            DELEGATE_OFFSET = offset("fluidDelegate");
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private OrderTestSupport() {}

    private static long offset(String name) throws NoSuchFieldException {
        Field field = FluidStack.class.getDeclaredField(name);
        field.setAccessible(true);
        return UNSAFE.objectFieldOffset(field);
    }

    static final class TestResolver implements OrderWire.Resolver {

        private final Map<Item, Integer> ids = new IdentityHashMap<Item, Integer>();
        private final Map<Integer, Item> items = new HashMap<Integer, Item>();
        private final Map<String, Fluid> fluids = new LinkedHashMap<String, Fluid>();
        private int nextItem = 1;
        private int nextFluid = 1;

        Item item() {
            return register(new Item().setMaxStackSize(64));
        }

        Item register(Item item) {
            int id = nextItem++;
            ids.put(item, Integer.valueOf(id));
            items.put(Integer.valueOf(id), item);
            return item;
        }

        Fluid fluid() {
            Fluid fluid = new Fluid("order_test_fluid_" + nextFluid++);
            fluids.put(fluid.getName(), fluid);
            return fluid;
        }

        @Override
        public int itemId(Item item) {
            Integer id = ids.get(item);
            return id == null ? -1 : id.intValue();
        }

        @Override
        public Item item(int id) {
            return items.get(Integer.valueOf(id));
        }

        @Override
        public String fluidName(Fluid fluid) {
            return fluid == null ? null : fluid.getName();
        }

        @Override
        public Fluid fluid(String name) {
            return fluids.get(name);
        }
    }

    // Items in 1.7.10 have ids below 32768: ItemStack NBT stores the id as a signed short.
    private static final java.util.concurrent.atomic.AtomicInteger NEXT_GLOBAL_ID = new java.util.concurrent.atomic.AtomicInteger(
        5000);

    /** Returns an item also registered in the real Minecraft item registry for packet tests. */
    static Item registeredItem() {
        Item item = new Item().setMaxStackSize(64);
        int id = NEXT_GLOBAL_ID.getAndIncrement();
        String name = "scc_order_test:item" + id;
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
            return item;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register order test item", e);
        }
    }

    static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    static ItemStack tagged(Item item, int count, int damage, String key, String value) {
        ItemStack stack = new ItemStack(item, count, damage);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString(key, value);
        stack.stackTagCompound = tag;
        return stack;
    }

    static CraftRecipe recipe(ItemStack output, ItemStack... ingredients) {
        Ingredient[] slots = new Ingredient[ingredients.length];
        for (int i = 0; i < ingredients.length; i++) {
            slots[i] = Ingredient.of(ingredients[i]);
        }
        return CraftRecipe.of(output, slots);
    }

    static Map<ItemKey, Long> stock(ItemStack... stacks) {
        Map<ItemKey, Long> result = new LinkedHashMap<ItemKey, Long>();
        for (ItemStack stack : stacks) {
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            ItemKey key = ItemKey.of(stack);
            Long current = result.get(key);
            result.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + stack.stackSize));
        }
        return result;
    }

    static Item oneUseTool() {
        Item tool = new Item() {

            @Override
            public boolean hasContainerItem(ItemStack stack) {
                return true;
            }

            @Override
            public ItemStack getContainerItem(ItemStack stack) {
                return null;
            }
        };
        tool.setMaxStackSize(1);
        return tool;
    }

    static FluidStack fluidStack(Fluid fluid, int amount, NBTTagCompound tag) {
        try {
            FluidStack stack = (FluidStack) UNSAFE.allocateInstance(FluidStack.class);
            UNSAFE.putObject(stack, FLUID_OFFSET, fluid);
            UNSAFE.putInt(stack, AMOUNT_OFFSET, amount);
            UNSAFE.putObject(stack, TAG_OFFSET, tag == null ? null : tag.copy());
            UNSAFE.putObject(stack, DELEGATE_OFFSET, new RegistryDelegate<Fluid>() {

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

    static final class TestRecipeSource implements RecipeSource {

        private final Map<ItemKey, List<CraftRecipe>> recipes = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        private final boolean ready;

        TestRecipeSource() {
            this(true);
        }

        TestRecipeSource(boolean ready) {
            this.ready = ready;
        }

        TestRecipeSource add(CraftRecipe recipe) {
            ItemKey key = recipe.getOutputKey();
            List<CraftRecipe> list = recipes.get(key);
            if (list == null) {
                list = new ArrayList<CraftRecipe>();
                recipes.put(key, list);
            }
            list.add(recipe);
            return this;
        }

        @Override
        public boolean isReady() {
            return ready;
        }

        @Override
        public String getNotReadyReason() {
            return ready ? null : "test not ready";
        }

        @Override
        public java.util.Set<ItemKey> outputKeys() {
            return recipes.keySet();
        }

        @Override
        public List<CraftRecipe> recipesFor(ItemKey output) {
            List<CraftRecipe> list = recipes.get(output);
            return list == null ? Collections.<CraftRecipe>emptyList() : Collections.unmodifiableList(list);
        }

        @Override
        public List<CraftRecipe> recipesMatchingOutput(ItemStack pattern) {
            List<CraftRecipe> result = new ArrayList<CraftRecipe>();
            if (pattern == null || pattern.getItem() == null) {
                return result;
            }
            for (ItemKey key : recipes.keySet()) {
                if (RecipeSource.patternMatches(pattern, key)) {
                    result.addAll(recipes.get(key));
                }
            }
            return result;
        }
    }

    static final class TestFluidStore implements FluidStore {

        private final Map<FluidKey, Long> amounts = new LinkedHashMap<FluidKey, Long>();

        TestFluidStore set(FluidKey fluid, long amount) {
            amounts.put(fluid, Long.valueOf(amount));
            return this;
        }

        @Override
        public long getAmount(FluidKey fluid) {
            Long value = amounts.get(fluid);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public long drain(FluidKey fluid, long amount, boolean simulate) {
            long current = getAmount(fluid);
            long actual = Math.min(current, Math.max(0L, amount));
            if (!simulate && actual > 0L) {
                set(fluid, current - actual);
            }
            return actual;
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            if (amount <= 0L) {
                return 0L;
            }
            long actual = Math.min(Long.MAX_VALUE - getAmount(fluid), amount);
            if (!simulate && actual > 0L) {
                set(fluid, getAmount(fluid) + actual);
            }
            return actual;
        }
    }

    static final class FluidContainerItem extends Item implements IFluidContainerItem {

        private final Fluid fluid;

        FluidContainerItem(Fluid fluid) {
            this.fluid = fluid;
            setMaxStackSize(1);
        }

        ItemStack filled(int amount) {
            ItemStack stack = new ItemStack(this, 1, 0);
            fill(stack, fluidStack(fluid, amount, null), true);
            return stack;
        }

        @Override
        public FluidStack getFluid(ItemStack container) {
            if (container == null || container.stackTagCompound == null
                || !container.stackTagCompound.hasKey("FluidAmount")) {
                return null;
            }
            int amount = container.stackTagCompound.getInteger("FluidAmount");
            if (amount <= 0) {
                return null;
            }
            return fluidStack(fluid, amount, null);
        }

        @Override
        public int getCapacity(ItemStack container) {
            return 1000;
        }

        @Override
        public int fill(ItemStack container, FluidStack resource, boolean doFill) {
            if (resource == null || resource.getFluid() != fluid || resource.amount <= 0) {
                return 0;
            }
            FluidStack current = getFluid(container);
            int have = current == null ? 0 : current.amount;
            int amount = Math.min(resource.amount, 1000 - have);
            if (doFill && amount > 0) {
                NBTTagCompound tag = container.stackTagCompound == null ? new NBTTagCompound()
                    : (NBTTagCompound) container.stackTagCompound.copy();
                tag.setInteger("FluidAmount", have + amount);
                container.stackTagCompound = tag;
            }
            return amount;
        }

        @Override
        public FluidStack drain(ItemStack container, int maxDrain, boolean doDrain) {
            FluidStack current = getFluid(container);
            if (current == null || maxDrain <= 0) {
                return null;
            }
            int amount = Math.min(maxDrain, current.amount);
            if (doDrain) {
                if (current.amount - amount <= 0) {
                    container.stackTagCompound = null;
                } else {
                    container.stackTagCompound = (NBTTagCompound) container.stackTagCompound.copy();
                    container.stackTagCompound.setInteger("FluidAmount", current.amount - amount);
                }
            }
            return fluidStack(fluid, amount, null);
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            return new ItemStack(this, 1, 0);
        }
    }

    static final class TestInventory implements IInventory {

        private final ItemStack[] slots;
        private final int limit;

        TestInventory(int size, int limit) {
            this.slots = new ItemStack[size];
            this.limit = limit;
        }

        void put(int slot, ItemStack stack) {
            slots[slot] = stack;
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            return slots[index];
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            ItemStack stack = slots[index];
            if (stack == null) {
                return null;
            }
            if (stack.stackSize <= count) {
                slots[index] = null;
                return stack;
            }
            ItemStack result = stack.splitStack(count);
            if (stack.stackSize <= 0) {
                slots[index] = null;
            }
            return result;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            ItemStack stack = slots[index];
            slots[index] = null;
            return stack;
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            slots[index] = stack;
        }

        @Override
        public String getInventoryName() {
            return "order-test";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return limit;
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return true;
        }
    }
}
