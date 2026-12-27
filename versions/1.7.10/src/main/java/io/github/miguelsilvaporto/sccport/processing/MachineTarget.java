/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Machine slot roles for rules 1-6 (never consume tools, result only from the output slot,
 * no insertion while pressing) adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ProcessingCalculatorBlockEntity.java and compat/ae2/Ae2Inscribers.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.List;
import java.util.Map;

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
