/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.transfer;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * One of the two 27-slot filter lists of the Transfer Calculator. This ports the item-filter
 * rules of SCC 1.7.3 {@code TransferCalculatorBlockEntity}: non-exact entries match by item,
 * exact entries by item, damage and NBT, deny entries veto matching positives (or re-allow them
 * in an import blacklist), and tag entries use the 1.7.10 Ore Dictionary instead of modern tags.
 * Empty import list accepts everything; empty export list exports nothing.
 */
public final class FilterList {

    public static final int SLOTS = 27;
    public static final int KEEP_MAX = 9999;

    private final ItemStack[] filters = new ItemStack[SLOTS];
    private final String[] tags = new String[SLOTS];
    private final boolean[] exact = new boolean[SLOTS];
    private final boolean[] fluid = new boolean[SLOTS];
    private final boolean[] deny = new boolean[SLOTS];
    /** Entries saved before filters looked at the damage; they keep meaning every damage of their item. */
    private final boolean[] anyDamage = new boolean[SLOTS];
    private final int[] keep = new int[SLOTS];
    private int denyCount;
    private OreLookup oreLookup = DEFAULT_ORE_LOOKUP;

    /** Resolves the Ore Dictionary names of a stack; the default reads Forge's OreDictionary. */
    interface OreLookup {

        List<String> namesOf(ItemStack stack);
    }

    private static final OreLookup DEFAULT_ORE_LOOKUP = new OreLookup() {

        @Override
        public List<String> namesOf(ItemStack stack) {
            List<String> names = new ArrayList<String>();
            try {
                int[] ids = OreDictionary.getOreIDs(stack);
                for (int id : ids) {
                    names.add(OreDictionary.getOreName(id));
                }
            } catch (Throwable ignored) {
                // A broken ore entry must not break transfer matching.
            }
            return names;
        }
    };

    public FilterList() {}

    /** Returns a copy of the icon at the slot, or null when the slot is empty. */
    public ItemStack getFilter(int slot) {
        if (!validSlot(slot) || filters[slot] == null) {
            return null;
        }
        return filters[slot].copy();
    }

    public String getTag(int slot) {
        return validSlot(slot) ? tags[slot] : null;
    }

    public boolean isExact(int slot) {
        return validSlot(slot) && exact[slot];
    }

    /** True when this slot filters the fluid inside its container icon instead of the item. */
    public boolean isFluid(int slot) {
        return validSlot(slot) && fluid[slot];
    }

    /** True for an old entry that means every damage of its item. */
    public boolean matchesAnyDamage(int slot) {
        return validSlot(slot) && anyDamage[slot];
    }

    void setAnyDamage(int slot, boolean value) {
        if (validSlot(slot) && filters[slot] != null) {
            anyDamage[slot] = value;
        }
    }

    public boolean isDenied(int slot) {
        return validSlot(slot) && deny[slot];
    }

    public int getKeep(int slot) {
        return validSlot(slot) ? keep[slot] : 0;
    }

    /**
     * Sets or clears a filter slot. Mirrors the original: an empty stack clears the slot and its
     * keep/deny/exact/tag state; a non-empty stack is stored with count 1 and refuses a second
     * slot with the same item identity unless the existing slot is a tag entry.
     */
    public boolean setFilter(int slot, ItemStack stack) {
        if (!validSlot(slot)) {
            return false;
        }
        if (!isNonEmpty(stack)) {
            anyDamage[slot] = false;
            filters[slot] = null;
            tags[slot] = null;
            exact[slot] = false;
            fluid[slot] = false;
            keep[slot] = 0;
            if (deny[slot]) {
                deny[slot] = false;
                denyCount--;
            }
            return true;
        }
        ItemStack one = stack.copy();
        one.stackSize = 1;
        if (indexOfSameFilter(one) >= 0) {
            return false;
        }
        filters[slot] = one;
        anyDamage[slot] = false;
        tags[slot] = null;
        exact[slot] = false;
        fluid[slot] = false;
        return true;
    }

    /** Sets an Ore Dictionary name or glob pattern on an occupied slot (null/blank clears it). */
    public boolean setTag(int slot, String tag) {
        if (!validSlot(slot) || filters[slot] == null) {
            return false;
        }
        String value = tag == null || tag.trim()
            .isEmpty() ? null : tag;
        tags[slot] = value;
        if (value != null) {
            exact[slot] = false;
            fluid[slot] = false;
        }
        return true;
    }

    public boolean setExact(int slot, boolean value) {
        if (!validSlot(slot) || filters[slot] == null || tags[slot] != null || fluid[slot]) {
            return false;
        }
        exact[slot] = value;
        return true;
    }

    /**
     * Sets the fluid mode of a slot directly (used by NBT loading and tests). A slot marked as
     * fluid no longer matches items; the fluid comes from the container icon.
     */
    public boolean setFluid(int slot, boolean value) {
        if (!validSlot(slot) || filters[slot] == null || tags[slot] != null) {
            return false;
        }
        fluid[slot] = value;
        if (value) {
            exact[slot] = false;
        }
        return true;
    }

    /**
     * Right-click behaviour of a filter slot: switches between filtering the container item and
     * the fluid inside it. Slots whose icon holds no fluid refuse the toggle.
     */
    public boolean toggleFluid(int slot) {
        if (!validSlot(slot) || filters[slot] == null || tags[slot] != null) {
            return false;
        }
        if (FilterFluids.fluidOf(filters[slot]) == null) {
            fluid[slot] = false;
            return false;
        }
        fluid[slot] = !fluid[slot];
        if (fluid[slot]) {
            exact[slot] = false;
        }
        return true;
    }

    public boolean toggleExact(int slot) {
        if (!validSlot(slot)) {
            return false;
        }
        return setExact(slot, !exact[slot]);
    }

    public boolean setDeny(int slot, boolean value) {
        if (!validSlot(slot) || filters[slot] == null) {
            return false;
        }
        if (deny[slot] != value) {
            deny[slot] = value;
            denyCount += value ? 1 : -1;
        }
        return true;
    }

    public boolean toggleDeny(int slot) {
        if (!validSlot(slot)) {
            return false;
        }
        return setDeny(slot, !deny[slot]);
    }

    public void setKeep(int slot, int value) {
        if (validSlot(slot)) {
            keep[slot] = Math.max(0, Math.min(KEEP_MAX, value));
        }
    }

    public void clear() {
        for (int i = 0; i < SLOTS; i++) {
            filters[i] = null;
            anyDamage[i] = false;
            tags[i] = null;
            exact[i] = false;
            fluid[i] = false;
            deny[i] = false;
            keep[i] = 0;
        }
        denyCount = 0;
    }

    public boolean isEmpty() {
        for (ItemStack stack : filters) {
            if (stack != null) {
                return false;
            }
        }
        return true;
    }

    /** True when at least one non-deny entry exists (the original's hasPositive semantics). */
    public boolean hasPositive() {
        for (int i = 0; i < SLOTS; i++) {
            if (filters[i] != null && !deny[i] && !fluid[i]) {
                return true;
            }
        }
        return false;
    }

    public boolean hits(int slot, ItemStack stack) {
        if (!validSlot(slot) || filters[slot] == null || fluid[slot] || stack == null || stack.stackSize <= 0) {
            return false;
        }
        if (tags[slot] != null) {
            return matchesTag(stack, tags[slot]);
        }
        if (exact[slot]) {
            ItemKey expected = ItemKey.of(filters[slot]);
            ItemKey actual = ItemKey.of(stack);
            return expected != null && expected.equals(actual);
        }
        if (filters[slot].getItem() != stack.getItem()) {
            return false;
        }
        return anyDamage[slot] || !filters[slot].getItem()
            .getHasSubtypes() || filters[slot].getItemDamage() == stack.getItemDamage();
    }

    public boolean vetoed(ItemStack stack) {
        for (int i = 0; i < SLOTS; i++) {
            if (deny[i] && hits(i, stack)) {
                return true;
            }
        }
        return false;
    }

    /** Mirrors the per-slot {@code matches()}: positive entry, hits, and not denied. */
    public boolean matchesSlot(int slot, ItemStack stack) {
        if (!validSlot(slot) || filters[slot] == null || deny[slot]) {
            return false;
        }
        if (!hits(slot, stack)) {
            return false;
        }
        return denyCount <= 0 || !vetoed(stack);
    }

    public boolean matchesAny(ItemStack stack) {
        if (!isNonEmpty(stack)) {
            return false;
        }
        for (int i = 0; i < SLOTS; i++) {
            if (matchesSlot(i, stack)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Import rule of the original {@code allowed()}: whitelist (blacklist false) accepts positives
     * minus denies, or everything except denies when there are no positives; blacklist inverts
     * that, with a deny entry acting as an exception. An empty list accepts everything.
     */
    public boolean accepts(ItemStack stack, boolean blacklist) {
        if (!isNonEmpty(stack)) {
            return false;
        }
        if (denyCount > 0 && vetoed(stack)) {
            return blacklist;
        }
        boolean hasPositive = false;
        for (int i = 0; i < SLOTS; i++) {
            if (filters[i] != null && !deny[i] && !fluid[i]) {
                hasPositive = true;
                if (hits(i, stack)) {
                    return !blacklist;
                }
            }
        }
        if (!hasPositive) {
            return true;
        }
        return blacklist;
    }

    public int firstMatchingSlot(ItemStack stack) {
        if (!isNonEmpty(stack)) {
            return -1;
        }
        for (int i = 0; i < SLOTS; i++) {
            if (matchesSlot(i, stack)) {
                return i;
            }
        }
        return -1;
    }

    /** Largest non-zero keep among the positive export rules matching this stack (0 = no limit). */
    public int maxKeepFor(ItemStack stack) {
        int result = 0;
        if (!isNonEmpty(stack)) {
            return 0;
        }
        for (int i = 0; i < SLOTS; i++) {
            if (matchesSlot(i, stack) && keep[i] > result) {
                result = keep[i];
            }
        }
        return result;
    }

    public void copyFrom(FilterList other) {
        for (int i = 0; i < SLOTS; i++) {
            ItemStack stack = other.filters[i];
            filters[i] = stack == null ? null : stack.copy();
            anyDamage[i] = other.anyDamage[i];
            tags[i] = other.tags[i];
            exact[i] = other.exact[i];
            fluid[i] = other.fluid[i];
            deny[i] = other.deny[i];
            keep[i] = other.keep[i];
        }
        denyCount = other.denyCount;
    }

    ItemStack rawFilter(int slot) {
        return validSlot(slot) ? filters[slot] : null;
    }

    /** Used only by NBT loading; sets the slot directly so duplicates in saved data are kept. */
    boolean loadEntry(int slot, ItemStack stack, String tag, boolean isExact, boolean isDeny, int keepValue) {
        return loadEntry(slot, stack, tag, isExact, isDeny, keepValue, false);
    }

    boolean loadEntry(int slot, ItemStack stack, String tag, boolean isExact, boolean isDeny, int keepValue,
        boolean isFluid) {
        if (!validSlot(slot) || !isNonEmpty(stack)) {
            return false;
        }
        ItemStack one = stack.copy();
        one.stackSize = 1;
        filters[slot] = one;
        anyDamage[slot] = false;
        tags[slot] = tag == null || tag.trim()
            .isEmpty() ? null : tag;
        exact[slot] = isExact && !isFluid;
        fluid[slot] = isFluid;
        deny[slot] = isDeny;
        keep[slot] = Math.max(0, Math.min(KEEP_MAX, keepValue));
        return true;
    }

    void recountDeny() {
        int count = 0;
        for (boolean value : deny) {
            if (value) {
                count++;
            }
        }
        denyCount = count;
    }

    private int indexOfSameFilter(ItemStack stack) {
        if (!isNonEmpty(stack)) {
            return -1;
        }
        ItemKey key = ItemKey.of(stack);
        if (key == null) {
            return -1;
        }
        for (int i = 0; i < SLOTS; i++) {
            if (filters[i] == null || tags[i] != null || fluid[i]) {
                continue;
            }
            ItemKey other = ItemKey.of(filters[i]);
            if (key.equals(other)) {
                return i;
            }
        }
        return -1;
    }

    private boolean matchesTag(ItemStack stack, String pattern) {
        if (stack == null || stack.getItem() == null || pattern == null || pattern.isEmpty()) {
            return false;
        }
        for (String name : oreLookup.namesOf(stack)) {
            if (globMatches(pattern, name)) {
                return true;
            }
        }
        return false;
    }

    /** Test hook: the real game uses the default OreDictionary lookup. */
    void setOreLookup(OreLookup lookup) {
        this.oreLookup = lookup == null ? DEFAULT_ORE_LOOKUP : lookup;
    }

    /**
     * Import fluid rule of the original {@code fluidAllowed()}: whitelist accepts matching fluid
     * entries, blacklist accepts unlisted fluids; a deny entry vetoes the whitelist or re-allows
     * the fluid in a blacklist. With no fluid entries, an empty import list accepts everything and
     * a list holding only item entries refuses every fluid, as in the original.
     */
    public boolean acceptsFluid(io.github.miguelsilvaporto.sccport.fluid.FluidKey fluidKey, boolean blacklist) {
        if (fluidKey == null) {
            return false;
        }
        boolean anyFluidEntry = false;
        boolean anyEntry = false;
        boolean matchedPositive = false;
        boolean matchedDeny = false;
        for (int i = 0; i < SLOTS; i++) {
            if (filters[i] == null) {
                continue;
            }
            anyEntry = true;
            if (!fluid[i]) {
                continue;
            }
            anyFluidEntry = true;
            io.github.miguelsilvaporto.sccport.fluid.FluidKey icon = FilterFluids.fluidOf(filters[i]);
            if (icon == null || !icon.equals(fluidKey)) {
                continue;
            }
            if (deny[i]) {
                matchedDeny = true;
            } else {
                matchedPositive = true;
            }
        }
        if (matchedDeny) {
            return blacklist;
        }
        if (anyFluidEntry) {
            if (matchedPositive) {
                return !blacklist;
            }
            return blacklist;
        }
        return !anyEntry;
    }

    /** True when this slot is a positive fluid entry matching the fluid. */
    public boolean matchesFluidSlot(int slot, io.github.miguelsilvaporto.sccport.fluid.FluidKey fluidKey) {
        if (!validSlot(slot) || filters[slot] == null || !fluid[slot] || deny[slot] || fluidKey == null) {
            return false;
        }
        io.github.miguelsilvaporto.sccport.fluid.FluidKey icon = FilterFluids.fluidOf(filters[slot]);
        return icon != null && icon.equals(fluidKey);
    }

    /** True when at least one positive (not denied) fluid entry names the fluid. */
    public boolean fluidNamed(io.github.miguelsilvaporto.sccport.fluid.FluidKey fluidKey) {
        for (int i = 0; i < SLOTS; i++) {
            if (matchesFluidSlot(i, fluidKey)) {
                return true;
            }
        }
        return false;
    }

    /** True when a positive fluid entry exists at all (the original hasFluidEntries check). */
    public boolean hasPositiveFluid() {
        for (int i = 0; i < SLOTS; i++) {
            if (filters[i] != null && fluid[i] && !deny[i]) {
                return true;
            }
        }
        return false;
    }

    static boolean globMatches(String pattern, String value) {
        if (pattern == null || value == null) {
            return false;
        }
        if (pattern.indexOf('*') < 0) {
            return pattern.equals(value);
        }
        String[] parts = pattern.split("\\*", -1);
        StringBuilder regex = new StringBuilder();
        if (!parts[0].isEmpty()) {
            regex.append(Pattern.quote(parts[0]));
        }
        for (int i = 1; i < parts.length - 1; i++) {
            if (!parts[i].isEmpty()) {
                regex.append("(?>.*?")
                    .append(Pattern.quote(parts[i]))
                    .append(')');
            }
        }
        regex.append(".*");
        String last = parts[parts.length - 1];
        if (!last.isEmpty()) {
            regex.append(Pattern.quote(last));
        }
        try {
            return Pattern.compile(regex.toString(), Pattern.DOTALL)
                .matcher(value)
                .matches();
        } catch (PatternSyntaxException ignored) {
            return false;
        }
    }

    private static boolean validSlot(int slot) {
        return slot >= 0 && slot < SLOTS;
    }

    private static boolean isNonEmpty(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && stack.getItem() != null;
    }
}
