package io.github.miguelsilvaporto.sccport.terminal.fluid;

import java.util.List;

import net.minecraft.item.ItemStack;

/**
 * Fluid item containers in the 1.7.10 sense: fixed FluidContainerRegistry pairs (buckets, cells)
 * and IFluidContainerItem tanks. Tests replace it with an in-memory implementation.
 */
public interface FluidContainerAccess {

    /** One registered filled/empty container pair for a fluid. */
    final class FixedContainer {

        private final TerminalFluidKey fluid;
        private final long amount;
        private final ItemStack filled;
        private final ItemStack empty;

        public FixedContainer(TerminalFluidKey fluid, long amount, ItemStack filled, ItemStack empty) {
            this.fluid = fluid;
            this.amount = amount;
            this.filled = filled == null ? null : filled.copy();
            this.empty = empty == null ? null : empty.copy();
        }

        public TerminalFluidKey getFluid() {
            return fluid;
        }

        public long getAmount() {
            return amount;
        }

        public ItemStack getFilled() {
            return filled == null ? null : filled.copy();
        }

        public ItemStack getEmpty() {
            return empty == null ? null : empty.copy();
        }
    }

    final class ItemFluid {

        private final TerminalFluidKey key;
        private final long amount;

        public ItemFluid(TerminalFluidKey key, long amount) {
            this.key = key;
            this.amount = amount;
        }

        public TerminalFluidKey getKey() {
            return key;
        }

        public long getAmount() {
            return amount;
        }
    }

    final class FillResult {

        private final long moved;
        private final ItemStack container;

        public FillResult(long moved, ItemStack container) {
            this.moved = moved;
            this.container = container == null ? null : container.copy();
        }

        public long getMoved() {
            return moved;
        }

        public ItemStack getContainer() {
            return container == null ? null : container.copy();
        }
    }

    final class DrainResult {

        private final long moved;
        private final TerminalFluidKey key;
        private final ItemStack container;

        public DrainResult(long moved, TerminalFluidKey key, ItemStack container) {
            this.moved = moved;
            this.key = key;
            this.container = container == null ? null : container.copy();
        }

        public long getMoved() {
            return moved;
        }

        public TerminalFluidKey getKey() {
            return key;
        }

        public ItemStack getContainer() {
            return container == null ? null : container.copy();
        }
    }

    /** Registered fixed containers for the fluid, vanilla bucket/cell first. May throw. */
    List<FixedContainer> fixedContainers(TerminalFluidKey fluid);

    /** Fluid inside one container stack, or null when it holds none. */
    ItemFluid fluidOf(ItemStack stack);

    /** Whether the item is any fluid container (empty or filled, fixed or IFluidContainerItem). */
    default boolean isFluidContainer(ItemStack stack) {
        return fluidOf(stack) != null;
    }

    /** Fills a one-item copy; simulate may work on its own copy, never the caller's stack. */
    FillResult fill(ItemStack stack, TerminalFluidKey fluid, long maxAmount, boolean simulate);

    /** Drains up to maxAmount from a one-item copy. */
    DrainResult drain(ItemStack stack, long maxAmount, boolean simulate);
}
