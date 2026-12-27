/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Machine slot roles for rules 1-6 (never consume tools, result only from the output slot,
 * no insertion while pressing) adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ProcessingCalculatorBlockEntity.java and compat/ae2/Ae2Inscribers.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * World-free view of one machine the engine can drive. The input slots, tool slots and output
 * slots are separate views of the same block: the engine never looks for a result in a tool or
 * input slot, and never puts an ingredient into an output slot.
 */
public interface MachineTarget {

    /** Stable identity for status and claiming, for example "x,y,z". */
    String id();

    /** Machine type key (block id or category) matched against {@link TaughtRecipe#machineType()}. */
    String machineType();

    /** False when the block/chunk is gone or the machine is broken. */
    boolean available();

    /** True while an Inscriber is pressing or another machine must not be touched (rule 5). */
    boolean busy();

    /** True while the machine is working on a recipe (progress/wait state). */
    boolean running();

    /** Maximum EU/t the machine accepts (32 for LV, 128 for MV, ...). */
    default long voltage() {
        return 32L;
    }

    /** True when the machine has energy to run; a present machine without power cannot work now. */
    default boolean powered() {
        return true;
    }

    /** Item keys in the machine's tool slots and any tools the machine itself reports. */
    List<ItemKey> heldTools();

    int countTool(ItemKey key);

    /** Inserts up to {@code count} (the engine only ever offers 1); returns how many fit. */
    int insertTool(ItemKey key, int count);

    /** Takes up to {@code count} of a tool from tool slots; returns how many were removed. */
    int takeTool(ItemKey key, int count);

    int countIngredient(ItemKey key);

    /** Inserts up to {@code count} of a consumed ingredient; returns how many fit. */
    int insertIngredient(ItemKey key, int count);

    /** Removes up to {@code count} of an ingredient from input slots; returns how many were removed. */
    int takeIngredient(ItemKey key, int count);

    /** Contents of the output slots only, keyed by identity. */
    Map<ItemKey, Integer> outputContents();

    /** Removes up to {@code count} of {@code key} from the output slots only. */
    int takeOutput(ItemKey key, int count);

    /** Amount of a fluid in the machine's input tanks, in mB. */
    default int countFluid(FluidKey key) {
        return 0;
    }

    /** Inserts up to {@code amount} mB of a fluid into input tanks; returns how much fit. */
    default int insertFluid(FluidKey key, int amount) {
        return 0;
    }

    /** Removes up to {@code amount} mB of a fluid from input tanks; returns how much was removed. */
    default int takeFluid(FluidKey key, int amount) {
        return 0;
    }

    /** Contents of the output tanks/hatches only. */
    default Map<FluidKey, Integer> outputFluids() {
        return Collections.emptyMap();
    }

    /** Removes up to {@code amount} mB of a fluid from output tanks/hatches. */
    default int takeOutputFluid(FluidKey key, int amount) {
        return 0;
    }

    /** True when this machine has any fluid tank/hatch to receive recipe fluids. */
    default boolean acceptsFluids() {
        return false;
    }

    /**
     * Null when this target can run the recipe, otherwise a short player-facing reason it cannot.
     * Structural problems (unformed multiblock, missing bus/hatch, maintenance) belong here so
     * an impossible order is refused before anything is consumed.
     */
    default String refusal(TaughtRecipe recipe) {
        return null;
    }

    /** Contents of the machine's input tanks keyed by fluid identity. */
    default Map<FluidKey, Integer> inputFluids() {
        return Collections.emptyMap();
    }

    /** True when the machine has a dedicated fuel slot (for example a furnace). */
    default boolean hasFuelSlot() {
        return false;
    }

    default int countFuelItems() {
        return 0;
    }

    default boolean acceptsFuelItem(ItemKey key) {
        return false;
    }

    default int insertFuelItem(ItemKey key, int count) {
        return 0;
    }

    /** Reservation owner, null when free. */
    Object owner();

    /** Reserves the machine for one engine; true when free or already owned by {@code owner}. */
    boolean claim(Object owner);

    /** Releases the reservation if held by {@code owner}. */
    void release(Object owner);

    /**
     * Whether items still visible on an unavailable target may be taken back. Real tile
     * entities that were removed already dropped their contents, so taking them again would
     * duplicate items; invented/world-free targets admit salvage (report 182 / rule 4).
     */
    default boolean salvageAfterGone() {
        return true;
    }
}
