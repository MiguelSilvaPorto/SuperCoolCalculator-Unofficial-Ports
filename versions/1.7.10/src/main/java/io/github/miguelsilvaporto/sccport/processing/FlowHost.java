/*
 * Part of Super Cool Calculator (Unofficial Port).
 * World side of the own-recipe flow options (linked ports, redstone output, machine energy
 * and time), so the processing engine stays testable without a world.
 */
package io.github.miguelsilvaporto.sccport.processing;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** World access needed by recipe flow options; {@link #NONE} has no ports and no world. */
public interface FlowHost {

    FlowHost NONE = new FlowHost() {

        @Override
        public int portCount() {
            return 0;
        }

        @Override
        public boolean portEmpty(int port) {
            return false;
        }

        @Override
        public boolean portAcceptsItems(int port) {
            return false;
        }

        @Override
        public int insertPortItem(int port, int slot, ItemKey key, int count, boolean simulate) {
            return 0;
        }

        @Override
        public ItemStackHolder extractPortItem(int port, ItemKey key, int max, boolean simulate) {
            return ItemStackHolder.EMPTY;
        }

        @Override
        public int countPortItem(int port, ItemKey key) {
            return 0;
        }

        @Override
        public int fillPortFluid(int port, FluidKey fluid, int amount, boolean simulate) {
            return 0;
        }

        @Override
        public int drainPortFluid(int port, FluidKey fluid, int amount, boolean simulate) {
            return 0;
        }

        @Override
        public int countPortFluid(int port, FluidKey fluid) {
            return 0;
        }

        @Override
        public long machineEnergyStored() {
            return -1L;
        }

        @Override
        public boolean neighborRedstone() {
            return false;
        }

        @Override
        public long worldTime() {
            return 0L;
        }

        @Override
        public void setFlowPower(int power) {}
    };

    /** Small stack holder so this interface does not expose a mutable stack to callers. */
    final class ItemStackHolder {

        public static final ItemStackHolder EMPTY = new ItemStackHolder(null);

        public final net.minecraft.item.ItemStack stack;

        public ItemStackHolder(net.minecraft.item.ItemStack stack) {
            this.stack = stack;
        }

        public int count() {
            return stack == null ? 0 : stack.stackSize;
        }
    }

    int portCount();

    boolean portEmpty(int port);

    boolean portAcceptsItems(int port);

    /** Inserts up to {@code count} into a port/slot (-1 any); returns how many were accepted. */
    int insertPortItem(int port, int slot, ItemKey key, int count, boolean simulate);

    /** Takes up to {@code max} of {@code key} out of a port; empty when nothing matched. */
    ItemStackHolder extractPortItem(int port, ItemKey key, int max, boolean simulate);

    int countPortItem(int port, ItemKey key);

    /** Fills up to {@code amount} mB of fluid into a port tank; returns how much was accepted. */
    int fillPortFluid(int port, FluidKey fluid, int amount, boolean simulate);

    /** Takes up to {@code amount} mB of fluid out of a port tank; returns how much was taken. */
    int drainPortFluid(int port, FluidKey fluid, int amount, boolean simulate);

    int countPortFluid(int port, FluidKey fluid);

    /** Energy stored in the machine in front in FE, or -1 when it exposes none. */
    long machineEnergyStored();

    /** True when a redstone signal reaches the calculator block. */
    boolean neighborRedstone();

    long worldTime();

    /** Sets the redstone output power 0..15 of the calculator block. */
    void setFlowPower(int power);
}
