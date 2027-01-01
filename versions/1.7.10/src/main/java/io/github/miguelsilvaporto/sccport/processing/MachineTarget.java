/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Machine slot roles for rules 1-6 (never consume tools, result only from the output slot,
 * no insertion while pressing) adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ProcessingCalculatorBlockEntity.java and compat/ae2/Ae2Inscribers.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.Collections;
import java.util.LinkedHashMap;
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

    /**
     * Identity of the physical machine behind this target. Two calculators facing the same
     * tile entity return equal identities even when their {@link #id()} differs.
     */
    default Object machineIdentity() {
        return id();
    }

    /**
     * Rough number of ticks one run of {@code recipe} takes on this machine, used to prefer
     * the machine that finishes first. Never used as proof of progress.
     */
    default int estimatedTicks(TaughtRecipe recipe) {
        int progressMax = maxProgress();
        if (progressMax > 0) {
            return progressMax;
        }
        if (recipe != null && recipe.gtDuration() > 0) {
            return recipe.gtDuration();
        }
        return 20;
    }

    /** Machine type key (block id or category) matched against {@link TaughtRecipe#machineType()}. */
    String machineType();

    /** Manual machine picker override, or null when the detected type stands. */
    default String typeOverride() {
        return null;
    }

    /** Sets the manual machine picker override on this fresh adapter. */
    default void setTypeOverride(String value) {}

    /** False when the block/chunk is gone or the machine is broken. */
    boolean available();

    /** True while an Inscriber is pressing or another machine must not be touched (rule 5). */
    boolean busy();

    /** True while the machine is working on a recipe (progress/wait state). */
    boolean running();

    /** Current recipe progress, or -1 when the target does not expose it. */
    default int progress() {
        return -1;
    }

    /** Current recipe duration/progress maximum, or -1 when unknown. */
    default int maxProgress() {
        return -1;
    }

    /**
     * Player-facing reason the machine is stopped or blocked right now, or null when it can
     * work. Unlike {@link #refusal(TaughtRecipe)}, a non-null answer while a run is already
     * loaded must not fail the order: the order waits with the reason and resumes by itself
     * when the machine is repaired.
     */
    default String stallReason(TaughtRecipe recipe) {
        try {
            return refusal(recipe);
        } catch (Throwable ignored) {
            return null;
        }
    }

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

    /** Tools a planner may count as already held (defaults to {@link #heldTools()}). */
    default List<ItemKey> plannerTools() {
        return heldTools();
    }

    int countTool(ItemKey key);

    /** Inserts up to {@code count} (the engine only ever offers 1); returns how many fit. */
    int insertTool(ItemKey key, int count);

    /** Takes up to {@code count} of a tool from tool slots; returns how many were removed. */
    int takeTool(ItemKey key, int count);

    int countIngredient(ItemKey key);

    /** Inserts up to {@code count} of a consumed ingredient; returns how many fit. */
    int insertIngredient(ItemKey key, int count);

    /**
     * Inserts into one explicit inventory slot when the target supports slot routing, as the
     * own-recipe Ingredient slot option asks. Returns -1 when the target has no slot routing,
     * 0 when the slot does not exist or does not take the item.
     */
    default int insertIngredientAt(int slot, ItemKey key, int count) {
        return -1;
    }

    /** Removes up to {@code count} of an ingredient from input slots; returns how many were removed. */
    int takeIngredient(ItemKey key, int count);

    /** Contents of the output slots only, keyed by identity. */
    Map<ItemKey, Integer> outputContents();

    /**
     * O(1)-friendly emptiness probe for {@link #storedItemContents()}. The default asks the
     * snapshot methods; adapters that can inspect slots directly should override this so the
     * engine does not allocate snapshots for empty machines every tick.
     */
    default boolean hasStoredItemContents() {
        Map<ItemKey, Integer> inputs = inputContents();
        if (inputs != null && !inputs.isEmpty()) {
            return true;
        }
        List<ItemKey> tools = heldTools();
        return tools != null && !tools.isEmpty();
    }

    /** O(1)-friendly emptiness probe for {@link #inputFluids()}. */
    default boolean hasInputFluidContents() {
        Map<FluidKey, Integer> fluids = inputFluids();
        return fluids != null && !fluids.isEmpty();
    }

    /** O(1)-friendly emptiness probe for {@link #outputContents()}. */
    default boolean hasOutputItemContents() {
        Map<ItemKey, Integer> outputs = outputContents();
        return outputs != null && !outputs.isEmpty();
    }

    /** O(1)-friendly emptiness probe for {@link #outputFluids()}. */
    default boolean hasOutputFluidContents() {
        Map<FluidKey, Integer> fluids = outputFluids();
        return fluids != null && !fluids.isEmpty();
    }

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

    /** Items sitting in ordinary input slots, including stale leftovers. */
    default Map<ItemKey, Integer> inputContents() {
        return Collections.emptyMap();
    }

    /**
     * Aggregated items in input and tool slots, counted once per slot. Used by the engine's
     * ownership ledger to tell what it put there from foreign hand/pipe items. Targets with
     * overlapping input/tool slot views should override this so slots are not counted twice.
     */
    default Map<ItemKey, Integer> storedItemContents() {
        Map<ItemKey, Integer> inputs = inputContents();
        List<ItemKey> tools = heldTools();
        if ((inputs == null || inputs.isEmpty()) && (tools == null || tools.isEmpty())) {
            return Collections.emptyMap();
        }
        Map<ItemKey, Integer> result = new LinkedHashMap<ItemKey, Integer>();
        if (inputs != null) {
            for (Map.Entry<ItemKey, Integer> entry : inputs.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .intValue() > 0) {
                    addContent(
                        result,
                        entry.getKey(),
                        entry.getValue()
                            .intValue());
                }
            }
        }
        if (tools != null) {
            for (ItemKey key : tools) {
                if (key == null) {
                    continue;
                }
                int count = countTool(key);
                if (count > 0) {
                    addContent(result, key, count);
                }
            }
        }
        return result;
    }

    static void addContent(Map<ItemKey, Integer> map, ItemKey key, int amount) {
        if (key == null || amount <= 0) {
            return;
        }
        Integer current = map.get(key);
        map.put(key, Integer.valueOf((current == null ? 0 : current.intValue()) + amount));
    }

    static void addContentFluid(Map<FluidKey, Integer> map, FluidKey key, int amount) {
        if (key == null || amount <= 0) {
            return;
        }
        Integer current = map.get(key);
        map.put(key, Integer.valueOf((current == null ? 0 : current.intValue()) + amount));
    }

    /** True when the target can clear arbitrary leftovers from its input slots/fluids. */
    default boolean clearsLeftovers() {
        return false;
    }

    /** True when the target can drain its input tanks/handlers to insert exact amounts. */
    default boolean clearsInputFluids() {
        return false;
    }

    /**
     * Prepares the target for a recipe (for example choosing the input bus of a multiblock).
     * Returns null when ready, or a reason the recipe cannot be prepared.
     */
    default String beginRecipe(TaughtRecipe recipe) {
        return null;
    }

    /** True when this target has a GregTech-style selectable ghost circuit slot. */
    default boolean selectableCircuit() {
        return false;
    }

    /** Key currently selected in the ghost circuit slot, or null when empty. */
    default ItemKey selectedCircuit() {
        return null;
    }

    /** True when the ghost circuit slot accepts this circuit key. */
    default boolean acceptsGhostCircuit(ItemKey key) {
        return false;
    }

    /** Sets (or with null clears) the ghost circuit slot; true when applied. */
    default boolean selectGhostCircuit(ItemKey key) {
        return false;
    }

    /** True when this target has a dedicated special slot (mould/lens/...). */
    default boolean hasSpecialSlot() {
        return false;
    }

    /** Key in the special slot, or null. */
    default ItemKey specialSlotItem() {
        return null;
    }

    /** Inserts up to {@code count} into the special slot; returns how many fit. */
    default int insertSpecialItem(ItemKey key, int count) {
        return 0;
    }

    /** Removes up to {@code count} from the special slot; returns how many were removed. */
    default int takeSpecialItem(ItemKey key, int count) {
        return 0;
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

    /** Takes out what is left of a burnt fuel, such as the bucket of lava; null when there is nothing. */
    default net.minecraft.item.ItemStack takeEmptyFuel(ItemKey fuel) {
        return null;
    }

    /** Fuel that neither the machine nor the network takes ends up here, next to the machine. */
    default void dropFuel(net.minecraft.item.ItemStack stack) {}

    default int insertFuelItem(ItemKey key, int count) {
        return 0;
    }

    /** Reservation owner, null when free. */
    Object owner();

    /** Reserves the machine for one engine; true when free or already owned by {@code owner}. */
    boolean claim(Object owner);

    /** Releases the reservation if held by {@code owner}. */
    void release(Object owner);

    /** What {@link MachineClaims} knows this machine by, or null when no second task may wait behind the first. */
    default Object sharedClaim() {
        return null;
    }

    /** The tile entity behind this view; another one at the same place means the chunk was loaded again. */
    default Object machineObject() {
        return this;
    }

    /**
     * True for a machine this mod knows, whose finished results may be collected without being asked. False
     * for a chest or an unknown machine, where the same slot may hold what the player put there.
     */
    default boolean recognised() {
        return true;
    }

    /**
     * Whether items still visible on an unavailable target may be taken back. Real tile
     * entities that were removed already dropped their contents, so taking them again would
     * duplicate items; invented/world-free targets admit salvage (report 182 / rule 4).
     */
    default boolean salvageAfterGone() {
        return true;
    }
}
