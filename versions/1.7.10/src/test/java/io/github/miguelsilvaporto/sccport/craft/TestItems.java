package io.github.miguelsilvaporto.sccport.craft;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

/** Custom test items: simple stackables, damage-wear tools, NBT-wear tools and fluid containers. */
final class TestItems {

    private TestItems() {}

    static Item item() {
        return new Item();
    }

    static Item singleItem() {
        return new Item().setMaxStackSize(1);
    }

    static ItemStack stack(Item item, int count) {
        return stack(item, count, 0);
    }

    static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    static ItemStack withTag(ItemStack stack, String key, int value) {
        NBTTagCompound tag = stack.stackTagCompound == null ? new NBTTagCompound() : stack.stackTagCompound;
        tag.setInteger(key, value);
        stack.stackTagCompound = tag;
        return stack;
    }

    static final class DamageToolItem extends Item {

        private final int maxUses;

        DamageToolItem(int maxUses) {
            this.maxUses = maxUses;
            setMaxStackSize(1);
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

    static final class NbtToolItem extends Item {

        private final int maxUses;

        NbtToolItem(int maxUses) {
            this.maxUses = maxUses;
            setMaxStackSize(1);
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            int wear = stack.stackTagCompound == null ? 0 : stack.stackTagCompound.getInteger("wear");
            if (wear + 1 >= maxUses) {
                return null;
            }
            ItemStack copy = stack.copy();
            copy.stackSize = 1;
            NBTTagCompound tag = copy.stackTagCompound == null ? new NBTTagCompound()
                : (NBTTagCompound) copy.stackTagCompound.copy();
            tag.setInteger("wear", wear + 1);
            copy.stackTagCompound = tag;
            return copy;
        }
    }

    static ItemStack wornNbtTool(NbtToolItem tool, int damage, int wear) {
        ItemStack stack = new ItemStack(tool, 1, damage);
        stack.stackTagCompound = new NBTTagCompound();
        stack.stackTagCompound.setInteger("wear", wear);
        return stack;
    }

    /**
     * Ore-dictionary style tool: a template without NBT is only a placeholder (its container
     * callback returns null), while a concrete stack carries the material NBT and wears.
     */
    static final class MaterialToolItem extends Item {

        private final int toolDamage;
        private final int maxUses;

        MaterialToolItem(int toolDamage, int maxUses) {
            this.toolDamage = toolDamage;
            this.maxUses = maxUses;
            setMaxStackSize(1);
        }

        int getToolDamage() {
            return toolDamage;
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            NBTTagCompound tag = stack.stackTagCompound;
            if (tag == null || !tag.hasKey("material")) {
                return null;
            }
            int wear = tag.getInteger("wear");
            if (wear + 1 >= maxUses) {
                return null;
            }
            ItemStack next = stack.copy();
            next.stackSize = 1;
            NBTTagCompound copy = (NBTTagCompound) tag.copy();
            copy.setInteger("wear", wear + 1);
            next.stackTagCompound = copy;
            return next;
        }
    }

    static ItemStack materialTool(MaterialToolItem tool, int material, int wear) {
        ItemStack stack = new ItemStack(tool, 1, tool.getToolDamage());
        stack.stackTagCompound = new NBTTagCompound();
        stack.stackTagCompound.setInteger("material", material);
        stack.stackTagCompound.setInteger("wear", wear);
        return stack;
    }

    /** Reusable kept tool whose container callback returns itself unchanged. */
    static final class ReusableToolItem extends Item {

        ReusableToolItem() {
            setMaxStackSize(1);
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            return stack.copy();
        }
    }

    static final class FluidTestItem extends Item implements IFluidContainerItem {

        private final Fluid fluid;
        private final int capacity;
        private final boolean returnsEmpty;

        FluidTestItem(Fluid fluid, int capacity, boolean returnsEmpty) {
            this.fluid = fluid;
            this.capacity = capacity;
            this.returnsEmpty = returnsEmpty;
            setMaxStackSize(1);
        }

        ItemStack filled(int amount, NBTTagCompound fluidTag) {
            ItemStack stack = new ItemStack(this, 1, 0);
            FluidStack fluidStack = TestFluids.stack(fluid, amount, fluidTag);
            fill(stack, fluidStack, true);
            return stack;
        }

        ItemStack emptyStack() {
            return new ItemStack(this, 1, 0);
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
            NBTTagCompound fluidTag = container.stackTagCompound.hasKey("FluidTag")
                ? (NBTTagCompound) container.stackTagCompound.getCompoundTag("FluidTag")
                    .copy()
                : null;
            return TestFluids.stack(fluid, amount, fluidTag);
        }

        @Override
        public int getCapacity(ItemStack container) {
            return capacity;
        }

        @Override
        public int fill(ItemStack container, FluidStack resource, boolean doFill) {
            if (resource == null || resource.getFluid() != fluid || resource.amount <= 0) {
                return 0;
            }
            FluidStack current = getFluid(container);
            int currentAmount = current == null ? 0 : current.amount;
            int amount = Math.min(resource.amount, capacity - currentAmount);
            if (amount <= 0) {
                return 0;
            }
            if (doFill) {
                NBTTagCompound tag = container.stackTagCompound == null ? new NBTTagCompound()
                    : (NBTTagCompound) container.stackTagCompound.copy();
                tag.setInteger("FluidAmount", currentAmount + amount);
                if (resource.tag != null) {
                    tag.setTag("FluidTag", resource.tag.copy());
                } else if (current == null || current.tag == null) {
                    tag.removeTag("FluidTag");
                }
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
            FluidStack drained = TestFluids
                .stack(fluid, amount, current.tag == null ? null : (NBTTagCompound) current.tag.copy());
            if (doDrain) {
                int left = current.amount - amount;
                if (left <= 0) {
                    container.stackTagCompound = null;
                } else {
                    NBTTagCompound tag = (NBTTagCompound) container.stackTagCompound.copy();
                    tag.setInteger("FluidAmount", left);
                    container.stackTagCompound = tag;
                }
            }
            return drained;
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return returnsEmpty;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            if (!returnsEmpty) {
                return null;
            }
            return new ItemStack(this, 1, 0);
        }
    }
}
