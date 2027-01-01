/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Multiblock machines are placed as one structured round: all ingredients and fluids are
 * checked and placed into exact buses/hatches (or controller slots) with all-or-nothing
 * rollback, and a persisted ledger remembers what lies where.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Machine target whose input parts and placement rules are exposed to the engine. */
public interface StructuredTarget extends MachineTarget {

    /** Part of a structure where an item or fluid is placed. */
    final class PartRef {

        public final MultiblockStructure.Role role;
        public final int number;
        public final int x;
        public final int y;
        public final int z;
        public final Object meta;

        public PartRef(MultiblockStructure.Role role, int number, int x, int y, int z, Object meta) {
            this.role = role;
            this.number = number;
            this.x = x;
            this.y = y;
            this.z = z;
            this.meta = meta;
        }

        public static PartRef of(MultiblockStructure.Part part) {
            if (part == null) {
                return null;
            }
            return new PartRef(part.role, part.number, part.x, part.y, part.z, part.meta);
        }

        public String id() {
            return role.id() + ":" + number;
        }
    }

    /** One item slot/group to put into the machine for this round. */
    final class ItemRequest {

        public final PartRef part;
        public final boolean firstStack;
        public final boolean tool;
        public final List<ItemKey> acceptable;
        public final Map<ItemKey, Integer> perRun;

        public ItemRequest(PartRef part, boolean firstStack, boolean tool, List<ItemKey> acceptable,
            Map<ItemKey, Integer> perRun) {
            this.part = part;
            this.firstStack = firstStack;
            this.tool = tool;
            List<ItemKey> keys = new ArrayList<ItemKey>();
            Map<ItemKey, Integer> counts = new LinkedHashMap<ItemKey, Integer>();
            if (acceptable != null) {
                for (ItemKey key : acceptable) {
                    if (key != null && !keys.contains(key)) {
                        keys.add(key);
                        Integer count = perRun == null ? null : perRun.get(key);
                        counts.put(key, Integer.valueOf(count == null ? 1 : count.intValue()));
                    }
                }
            }
            this.acceptable = Collections.unmodifiableList(keys);
            this.perRun = Collections.unmodifiableMap(counts);
        }

        public int countFor(ItemKey key) {
            Integer value = perRun.get(key);
            return value == null ? 0 : value.intValue();
        }
    }

    /** One fluid hatch to fill for this round. */
    final class FluidRequest {

        public final PartRef part;
        public final FluidKey fluid;
        /** Amount for the whole round, all runs together. */
        public final int amount;

        public FluidRequest(PartRef part, FluidKey fluid, int amount) {
            this.part = part;
            this.fluid = fluid;
            this.amount = Math.max(0, amount);
        }
    }

    /** Result of planning a round before anything is taken from network storage. */
    final class RoundPlan {

        public final int runs;
        public final String refusal;
        public final boolean structural;
        public final boolean ordered;
        public final boolean ghostCircuit;
        public final int busNumber;
        public final List<ItemRequest> items;
        public final List<FluidRequest> fluids;

        public RoundPlan(int runs, String refusal, boolean structural, boolean ordered, boolean ghostCircuit,
            int busNumber, List<ItemRequest> items, List<FluidRequest> fluids) {
            this.runs = runs;
            this.refusal = refusal;
            this.structural = structural;
            this.ordered = ordered;
            this.ghostCircuit = ghostCircuit;
            this.busNumber = busNumber;
            this.items = items == null ? Collections.<ItemRequest>emptyList() : Collections.unmodifiableList(items);
            this.fluids = fluids == null ? Collections.<FluidRequest>emptyList() : Collections.unmodifiableList(fluids);
        }

        public static RoundPlan refused(String reason, boolean structural) {
            return new RoundPlan(0, reason, structural, false, false, -1, null, null);
        }
    }

    /** One concrete item placement chosen by the engine. */
    final class ItemPlacement {

        public final ItemRequest request;
        public final ItemKey key;
        public final int amount;

        public ItemPlacement(ItemRequest request, ItemKey key, int amount) {
            this.request = request;
            this.key = key;
            this.amount = amount;
        }
    }

    /** One concrete fluid placement chosen by the engine. */
    final class FluidPlacement {

        public final FluidRequest request;
        public final FluidKey key;
        public final int amount;

        public FluidPlacement(FluidRequest request, FluidKey key, int amount) {
            this.request = request;
            this.key = key;
            this.amount = amount;
        }
    }

    /** One entry of the persisted ownership ledger: what lies in which bus/hatch. */
    final class LedgerEntry {

        public final MultiblockStructure.Role role;
        public final int number;
        public final int x;
        public final int y;
        public final int z;
        public final ItemKey item;
        public final FluidKey fluid;
        public final boolean tool;
        public long amount;

        public LedgerEntry(MultiblockStructure.Role role, int number, int x, int y, int z, ItemKey item, FluidKey fluid,
            boolean tool, long amount) {
            this.role = role;
            this.number = number;
            this.x = x;
            this.y = y;
            this.z = z;
            this.item = item;
            this.fluid = fluid;
            this.tool = tool;
            this.amount = amount;
        }

        public String partId() {
            return role.id() + ":" + number;
        }

        public boolean isFluid() {
            return fluid != null;
        }
    }

    /** All ledger entries owned by one engine for this structured machine. */
    final class StructuredLedger {

        public final List<LedgerEntry> entries = new ArrayList<LedgerEntry>();

        public boolean isEmpty() {
            return entries.isEmpty();
        }

        public void clear() {
            entries.clear();
        }
    }

    /** What is known about the place where a ledger entry lies. */
    enum Presence {
        /** The bus, hatch or controller is there and can be looked into. */
        HERE,
        /** Its chunk is not loaded or its place is not known now: the entry must be kept. */
        UNKNOWN,
        /** The block is gone, its content dropped with it: nothing can be taken any more. */
        GONE
    }

    /** Whether the part of this entry can be looked into now. Works without a formed structure. */
    Presence ledgerPresence(LedgerEntry entry);

    /** True when a chunk reload put another tile entity object in the place of this machine. */
    boolean replaced();

    /** True when the controller and all its parts are in loaded chunks. */
    boolean fullyLoaded();

    /** False when this target is a detached part and no live controller is behind it. */
    default boolean hasController() {
        return true;
    }

    /** True when the chunk of this world position is loaded (or no world is attached). */
    default boolean chunkLoadedAt(int x, int y, int z) {
        return true;
    }

    /** Recipe types this machine runs now or after a change of its mode, the present one first. */
    List<String> machineTypes();

    /** All recipe types of any target; a plain machine has exactly one. */
    static List<String> typesOf(MachineTarget target) {
        if (target == null) {
            return Collections.singletonList("");
        }
        String override = target.typeOverride();
        if (override != null && !override.trim()
            .isEmpty()) {
            return Collections.singletonList(override);
        }
        if (target instanceof StructuredTarget) {
            return ((StructuredTarget) target).machineTypes();
        }
        String type = target.machineType();
        return Collections.singletonList(type == null ? "" : type);
    }

    static boolean matches(TaughtRecipe recipe, MachineTarget target) {
        for (String type : typesOf(target)) {
            if (recipe.matchesMachine(type)) {
                return true;
            }
        }
        return false;
    }

    /** Real parallel capacity from GregTech getTrueParallel/buffer limits, at least 1. */
    int structuredParallel(TaughtRecipe recipe);

    /**
     * Checks the structure, outputs and capacities without touching network storage. Returns
     * the number of runs that can be placed (never more than requestedRuns) and the exact
     * placement requests, or a localized refusal.
     */
    RoundPlan planStructured(TaughtRecipe recipe, int requestedRuns, boolean ghostCircuit, Set<ItemKey> requiredTools);

    /**
     * Places all chosen items/fluids into the exact parts. Returns null on success and records
     * accepted amounts in the ledger; on any failure takes back everything it placed and
     * returns a localized reason. What cannot be taken back again stays in the ledger, so that
     * the caller does not return it to storage as well.
     */
    String placeStructured(RoundPlan plan, List<ItemPlacement> items, List<FluidPlacement> fluids,
        StructuredLedger ledger);

    /** Amount of this ledger entry still present in its own part (for ownership reconciliation). */
    int ledgerItemPresent(LedgerEntry entry);

    int ledgerFluidPresent(LedgerEntry entry);

    /** Takes up to max of this ledger entry's key from its own part only. */
    int takeLedgerItem(LedgerEntry entry, int max);

    int takeLedgerFluid(LedgerEntry entry, int max);

    /** One line of the structure map shown by the window's Info tab. */
    final class StructureLine {

        public final MultiblockStructure.Role role;
        public final int number;
        public final int x;
        public final int y;
        public final int z;
        public final boolean usable;
        public final boolean me;
        public final boolean voided;
        public final boolean crafting;

        public StructureLine(MultiblockStructure.Role role, int number, int x, int y, int z, boolean usable, boolean me,
            boolean voided, boolean crafting) {
            this.role = role;
            this.number = number;
            this.x = x;
            this.y = y;
            this.z = z;
            this.usable = usable;
            this.me = me;
            this.voided = voided;
            this.crafting = crafting;
        }

        public static StructureLine of(MultiblockStructure.Part part) {
            if (part == null) {
                return null;
            }
            return new StructureLine(
                part.role,
                part.number,
                part.x,
                part.y,
                part.z,
                part.usable,
                part.me,
                part.voided,
                part.crafting);
        }
    }

    /** Registry id of the controller block, or empty when unknown. */
    String structureBlockName();

    /** Localization key describing the structure state (formed, not formed, missing, ...). */
    String structureStateKey();

    /** Ordered structure parts for the Info tab (empty when the structure is not resolved). */
    List<StructureLine> structureLines();

    /** Mode helpers for machines that switch recipe map by machine mode. */
    int currentMachineMode();

    /** Required machine mode for this recipe, or -1 when every mode works / unknown. */
    int requiredMachineMode(TaughtRecipe recipe);

    boolean supportsMachineModeSwitch();

    boolean applyMachineMode(int mode);

    String machineModeName(int mode);

    /** True for ordered (assembly line) machines. */
    boolean orderedInputs();
}
