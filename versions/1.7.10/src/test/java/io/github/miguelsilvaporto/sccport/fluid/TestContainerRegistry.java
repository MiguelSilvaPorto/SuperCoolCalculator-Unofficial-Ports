package io.github.miguelsilvaporto.sccport.fluid;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

/** In-memory FluidContainerRegistry stand-in with the same fixed-amount/registry-key rules. */
final class TestContainerRegistry implements FluidContainerRegistryAccess {

    private static final class Key {

        final Item item;
        final int damage;
        final Fluid fluid;

        Key(Item item, int damage, Fluid fluid) {
            this.item = item;
            this.damage = damage;
            this.fluid = fluid;
        }

        @Override
        public boolean equals(Object obj) {
            if (!(obj instanceof Key)) {
                return false;
            }
            Key other = (Key) obj;
            return item == other.item && damage == other.damage && fluid == other.fluid;
        }

        @Override
        public int hashCode() {
            return 31 * (31 * System.identityHashCode(item) + damage) + System.identityHashCode(fluid);
        }
    }

    private static final class Registration {

        final FluidStack fluid;
        final ItemStack filled;
        final ItemStack empty;

        Registration(FluidStack fluid, ItemStack filled, ItemStack empty) {
            this.fluid = TestFluids.stack(fluid.getFluid(), fluid.amount, fluid.tag);
            this.filled = filled.copy();
            this.empty = empty == null ? null : empty.copy();
        }
    }

    private final List<Registration> byFilled = new ArrayList<Registration>();
    private final List<Key> emptyKeys = new ArrayList<Key>();
    private final List<Registration> byEmptyFluid = new ArrayList<Registration>();
    private final List<Key> emptyFluidKeys = new ArrayList<Key>();
    private final ItemStack sentinel;

    TestContainerRegistry(Item sentinelItem) {
        this.sentinel = sentinelItem == null ? null : new ItemStack(sentinelItem, 1);
    }

    boolean register(FluidStack fluid, ItemStack filled, ItemStack empty) {
        Registration data = new Registration(fluid, filled, empty);
        byFilled.add(data);
        if (empty != null) {
            emptyKeys.add(new Key(empty.getItem(), empty.getItemDamage(), null));
            byEmptyFluid.add(data);
            emptyFluidKeys.add(new Key(empty.getItem(), empty.getItemDamage(), fluid.getFluid()));
        }
        return true;
    }

    @Override
    public boolean isEmptyContainer(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        for (Key key : emptyKeys) {
            if (key.item == stack.getItem() && key.damage == stack.getItemDamage()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public int getContainerCapacity(FluidStack fluid, ItemStack container) {
        if (fluid == null || container == null || container.getItem() == null) {
            return 0;
        }
        Key key = new Key(container.getItem(), container.getItemDamage(), fluid.getFluid());
        for (int i = 0; i < byEmptyFluid.size(); i++) {
            if (emptyFluidKeys.get(i)
                .equals(key)) {
                return byEmptyFluid.get(i).fluid.amount;
            }
        }
        return 0;
    }

    @Override
    public ItemStack fillFluidContainer(FluidStack fluid, ItemStack container) {
        if (fluid == null || container == null || container.getItem() == null) {
            return null;
        }
        Key key = new Key(container.getItem(), container.getItemDamage(), fluid.getFluid());
        for (int i = 0; i < byEmptyFluid.size(); i++) {
            if (emptyFluidKeys.get(i)
                .equals(key) && fluid.amount >= byEmptyFluid.get(i).fluid.amount) {
                return byEmptyFluid.get(i).filled.copy();
            }
        }
        return null;
    }

    @Override
    public ItemStack drainFluidContainer(ItemStack container) {
        if (container == null || container.getItem() == null) {
            return null;
        }
        for (Registration data : byFilled) {
            if (data.filled.getItem() == container.getItem()
                && data.filled.getItemDamage() == container.getItemDamage()) {
                return data.empty == null ? sentinel == null ? null : sentinel.copy() : data.empty.copy();
            }
        }
        return null;
    }

    @Override
    public FluidStack getFluidForFilledItem(ItemStack container) {
        if (container == null || container.getItem() == null) {
            return null;
        }
        for (Registration data : byFilled) {
            if (data.filled.getItem() == container.getItem()
                && data.filled.getItemDamage() == container.getItemDamage()) {
                return TestFluids.stack(data.fluid.getFluid(), data.fluid.amount, data.fluid.tag);
            }
        }
        return null;
    }
}
