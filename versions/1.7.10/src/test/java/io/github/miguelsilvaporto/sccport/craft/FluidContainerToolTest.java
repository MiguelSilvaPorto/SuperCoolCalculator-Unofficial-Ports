package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.assertCount;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.stock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * GregTech tools extend MetaBaseItem, which implements {@link IFluidContainerItem} even though
 * they have capacity 0 and hold no fluid. A tool that implements the fluid interface must still
 * be a tool; only a real container (fluid or positive capacity) is a container.
 */
class FluidContainerToolTest {

    /** Stands in for a GT tool: NBT wear, no fluid, capacity 0, implements IFluidContainerItem. */
    private static final class ToolThatIsAlsoAFluidItem extends Item implements IFluidContainerItem {

        private static final int TOOL_DAMAGE = 12;

        ToolThatIsAlsoAFluidItem() {
            setMaxStackSize(1);
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return stack != null;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            NBTTagCompound tag = stack == null ? null : stack.stackTagCompound;
            if (tag == null || !tag.hasKey("GT.ToolStats", 10)) {
                return null;
            }
            NBTTagCompound stats = (NBTTagCompound) tag.getCompoundTag("GT.ToolStats")
                .copy();
            long max = stats.hasKey("MaxDamage") ? stats.getLong("MaxDamage") : 0L;
            long damage = (stats.hasKey("Damage") ? stats.getLong("Damage") : 0L) + 400L;
            if (max > 0L && damage >= max) {
                return null;
            }
            stats.setLong("Damage", damage);
            NBTTagCompound copy = (NBTTagCompound) tag.copy();
            copy.setTag("GT.ToolStats", stats);
            ItemStack result = new ItemStack(this, 1, stack.getItemDamage());
            result.stackTagCompound = copy;
            return result;
        }

        @Override
        public FluidStack getFluid(ItemStack container) {
            return null;
        }

        @Override
        public int getCapacity(ItemStack container) {
            return 0;
        }

        @Override
        public int fill(ItemStack container, FluidStack resource, boolean doFill) {
            return 0;
        }

        @Override
        public FluidStack drain(ItemStack container, int maxDrain, boolean doDrain) {
            return null;
        }

        ItemStack concrete(long maxDamage) {
            ItemStack stack = new ItemStack(this, 1, TOOL_DAMAGE);
            stack.stackTagCompound = new NBTTagCompound();
            NBTTagCompound stats = new NBTTagCompound();
            stats.setLong("MaxDamage", maxDamage);
            stats.setLong("Damage", 0L);
            stack.stackTagCompound.setTag("GT.ToolStats", stats);
            return stack;
        }

        ItemStack template() {
            return new ItemStack(this, 1, TOOL_DAMAGE);
        }
    }

    private static final class RealTankItem extends Item implements IFluidContainerItem {

        private final Fluid fluid;
        private final int capacity;

        RealTankItem(Fluid fluid, int capacity) {
            this.fluid = fluid;
            this.capacity = capacity;
            setMaxStackSize(1);
        }

        @Override
        public FluidStack getFluid(ItemStack container) {
            NBTTagCompound tag = container == null ? null : container.stackTagCompound;
            if (tag == null || !tag.hasKey("FluidAmount")) {
                return null;
            }
            int amount = tag.getInteger("FluidAmount");
            return amount <= 0 ? null : TestFluids.stack(fluid, amount, null);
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
            int current = getFluid(container) == null ? 0 : getFluid(container).amount;
            int amount = Math.min(resource.amount, capacity - current);
            if (amount <= 0) {
                return 0;
            }
            if (doFill) {
                NBTTagCompound tag = container.stackTagCompound == null ? new NBTTagCompound()
                    : (NBTTagCompound) container.stackTagCompound.copy();
                tag.setInteger("FluidAmount", current + amount);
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
                NBTTagCompound tag = (NBTTagCompound) container.stackTagCompound.copy();
                int left = current.amount - amount;
                if (left <= 0) {
                    tag.removeTag("FluidAmount");
                } else {
                    tag.setInteger("FluidAmount", left);
                }
                container.stackTagCompound = tag.hasNoTags() ? null : tag;
            }
            return TestFluids.stack(fluid, amount, null);
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            ItemStack copy = ToolLogic.copySingle(stack);
            drain(copy, Integer.MAX_VALUE, true);
            return copy;
        }
    }

    @Test
    void gtToolThatImplementsFluidContainerIsStillATool() {
        ToolThatIsAlsoAFluidItem tool = new ToolThatIsAlsoAFluidItem();
        ItemStack template = tool.template();
        ItemStack concrete = tool.concrete(10_000L);
        assertTrue(
            ToolLogic.isToolStack(template),
            "a material tool template must be recognized although its item implements IFluidContainerItem");
        assertNotNull(ToolLogic.describeKnown(concrete), "a concrete, usable tool must have a tool kind");
        assertEquals(
            ToolKind.WearMode.NBT_WEAR,
            ToolLogic.describeKnown(concrete)
                .getMode());

        Item material = TestItems.item();
        Item target = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        // The crafting table recipe for the concrete, material-specific tool.
        source.add(CraftRecipe.of(concrete.copy(), Ingredient.of(new ItemStack(material, 1, 0))));
        // A recipe using the placeholder tool slot, as the GT crafted tools do.
        source.add(
            CraftRecipe.of(
                new ItemStack(target, 1, 0),
                Ingredient.of(new ItemStack(material, 1, 0)),
                Ingredient.of(template)));

        CraftPlan plan = CraftPlanner
            .plan(new ItemStack(target, 1, 0), 1L, stock(new ItemStack(material, 2, 0)), source);

        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems() + " tools=" + plan.getTools());
        assertEquals(
            2,
            plan.getSteps()
                .size());
        assertEquals(
            1,
            plan.getTools()
                .size());
        ToolSummary summary = plan.getTools()
            .get(0);
        assertEquals(1L, summary.getToolsCrafted());
        assertEquals(1L, summary.getUsesNeeded());
        assertEquals(0L, summary.getToolsTaken());
        assertFalse(
            plan.getMissingItems()
                .containsKey(ItemKey.of(template)));
    }

    /** A filled container whose empty container is a different item named by the container callback. */
    private static final class SeparateEmptyContainerItem extends Item implements IFluidContainerItem {

        private final Fluid fluid;
        private final Item emptyItem;

        SeparateEmptyContainerItem(Fluid fluid, Item emptyItem) {
            this.fluid = fluid;
            this.emptyItem = emptyItem;
            setMaxStackSize(1);
        }

        @Override
        public FluidStack getFluid(ItemStack container) {
            NBTTagCompound tag = container == null ? null : container.stackTagCompound;
            return tag != null && tag.hasKey("FluidAmount")
                ? TestFluids.stack(fluid, tag.getInteger("FluidAmount"), null)
                : null;
        }

        @Override
        public int getCapacity(ItemStack container) {
            return 1000;
        }

        @Override
        public int fill(ItemStack container, FluidStack resource, boolean doFill) {
            return 0;
        }

        @Override
        public FluidStack drain(ItemStack container, int maxDrain, boolean doDrain) {
            FluidStack current = getFluid(container);
            if (current == null || maxDrain <= 0) {
                return null;
            }
            int amount = Math.min(maxDrain, current.amount);
            if (doDrain) {
                // Draining clears the fluid but cannot change the filled item into the separate empty item.
                container.stackTagCompound.removeTag("FluidAmount");
            }
            return TestFluids.stack(fluid, amount, null);
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            return new ItemStack(emptyItem, 1, 0);
        }
    }

    @Test
    void emptiedContainerReportsTheContainerCallbackEmptyItem() {
        Fluid fluid = new Fluid("fluid_container_tool_test_3");
        Item emptyItem = TestItems.item();
        SeparateEmptyContainerItem container = new SeparateEmptyContainerItem(fluid, emptyItem);
        ItemStack filled = new ItemStack(container, 1, 1);
        filled.stackTagCompound = new NBTTagCompound();
        filled.stackTagCompound.setInteger("FluidAmount", 1000);
        FluidContainerInfo info = FluidContainerInfo.of(filled);
        assertNotNull(info);
        assertEquals(1000L, info.getAmount());
        assertNotNull(info.getEmptyContainer());
        assertEquals(ItemKey.of(new ItemStack(emptyItem, 1, 0)), ItemKey.of(info.getEmptyContainer()));
        assertTrue(info.recipeReturnsEmpty());
    }

    @Test
    void realFluidContainerIsNotATool() {
        Fluid fluid = new Fluid("fluid_container_tool_test");
        RealTankItem tank = new RealTankItem(fluid, 1000);
        ItemStack stack = new ItemStack(tank, 1, 0);
        stack.stackTagCompound = new NBTTagCompound();
        stack.stackTagCompound.setInteger("FluidAmount", 500);
        assertNull(ToolLogic.describe(stack));
        assertNull(ToolLogic.describe(new ItemStack(tank, 1, 0)));
        assertFalse(ToolLogic.isToolStack(stack));
        FluidContainerInfo info = FluidContainerInfo.of(stack);
        assertNotNull(info);
        assertEquals(500L, info.getAmount());
    }

    @Test
    void tankItemThatAlsoReportsAContainerItemIsNotATool() {
        Fluid fluid = new Fluid("fluid_container_tool_test_2");
        RealTankItem tank = new RealTankItem(fluid, 1000);
        Item out = TestItems.item();
        ItemStack filled = new ItemStack(tank, 1, 0);
        filled.stackTagCompound = new NBTTagCompound();
        filled.stackTagCompound.setInteger("FluidAmount", 1000);
        TestRecipeSource source = new TestRecipeSource();
        source.add(CraftRecipe.of(new ItemStack(out, 1, 0), Ingredient.of(filled)));
        MapFluidStore store = new MapFluidStore();
        store.set(FluidKey.of(fluid, null), 1000L);
        FluidContainerInfo info = FluidContainerInfo.of(filled);
        assertNotNull(info);
        assertEquals(1000L, info.getAmount());
        assertTrue(info.recipeReturnsEmpty());

        CraftPlan plan = CraftPlanner.plan(new ItemStack(out, 1, 0), 1L, stock(), source, store, FluidOption.AUTO);
        assertTrue(
            plan.isPossible(),
            "problem=" + plan.getProblem()
                + " missing="
                + plan.getMissingItems()
                + " fluids="
                + plan.getMissingFluids()
                + " steps="
                + plan.getSteps());
        assertEquals(
            0L,
            plan.getItemsTaken()
                .getOrDefault(ItemKey.of(filled), 0L)
                .longValue());
        assertCount(plan.getItemsLeft(), new ItemStack(out, 1, 0), 1L);
    }
}
