/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Read-only page data for the optional NEI recipe pages, adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX): compat/jei/StarForgingCategory.java,
 * compat/jei/StarAnvilCategory.java and compat/emi/StarForgingEmi.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.nei;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.forge.ForgeIngredient;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipe;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;
import io.github.miguelsilvaporto.sccport.sky.LensItem;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * One immutable recipe page. The data is independent of NEI and of the client so it can be
 * built and tested headless; the optional NEI adapter only renders it.
 */
public final class NeiPage {

    public enum Kind {

        STAR_FORGING,
        STAR_ANVIL,
        HARVESTER,
        CRADLE,
        FACADE
    }

    public enum AnvilAction {

        TIER,
        WINGS,
        OMNI,
        MODULE,
        POCKET
    }

    /** One input slot of a page. Matching ignores damage and NBT unless an ore entry demands it. */
    public static final class Slot {

        private final String label;
        private final Item item;
        private final ForgeIngredient ingredient;
        private final List<ItemStack> stacks;
        private final int count;

        Slot(String label, Item item, ForgeIngredient ingredient, List<ItemStack> stacks, int count) {
            this.label = label == null ? "" : label;
            this.item = item;
            this.ingredient = ingredient;
            this.stacks = Collections.unmodifiableList(new ArrayList<ItemStack>(stacks));
            this.count = Math.max(1, count);
        }

        public String label() {
            return label;
        }

        public int count() {
            return count;
        }

        /** Fresh copies of the accepted display stacks, all with the slot's requested count. */
        public List<ItemStack> stacks() {
            List<ItemStack> copies = new ArrayList<ItemStack>(stacks.size());
            for (ItemStack stack : stacks) {
                copies.add(stack.copy());
            }
            return copies;
        }

        public boolean matches(ItemStack target) {
            if (target == null || target.getItem() == null) {
                return false;
            }
            if (ingredient != null && ingredient.matches(target)) {
                return true;
            }
            if (item != null && item == target.getItem()) {
                return true;
            }
            for (ItemStack stack : stacks) {
                if (stack != null && stack.getItem() == target.getItem()) {
                    return true;
                }
            }
            return false;
        }
    }

    private final Kind kind;
    private final String id;
    private final String resultName;
    private final List<Slot> slots;
    private final ItemStack result;
    private final long energy;
    private final SccTier tier;
    private final ForgeRecipe.Event event;
    private final AnvilAction anvilAction;
    private final StellarModule module;
    private final SkyObject skyObject;
    private final LensItem lens;

    NeiPage(Kind kind, String id, String resultName, List<Slot> slots, ItemStack result, long energy, SccTier tier,
        ForgeRecipe.Event event, AnvilAction anvilAction, StellarModule module, SkyObject skyObject, LensItem lens) {
        this.kind = kind;
        this.id = id;
        this.resultName = resultName;
        this.slots = Collections.unmodifiableList(new ArrayList<Slot>(slots));
        this.result = result.copy();
        this.energy = energy;
        this.tier = tier == null ? SccTier.BASIC : tier;
        this.event = event == null ? ForgeRecipe.Event.NORMAL : event;
        this.anvilAction = anvilAction;
        this.module = module;
        this.skyObject = skyObject;
        this.lens = lens;
    }

    public Kind kind() {
        return kind;
    }

    public String id() {
        return id;
    }

    /** Name without a mod namespace (for example {@code stellar_drill}); used for tab coverage. */
    public String resultName() {
        return resultName;
    }

    public List<Slot> slots() {
        return slots;
    }

    public Slot slot(int index) {
        return index >= 0 && index < slots.size() ? slots.get(index) : null;
    }

    public ItemStack result() {
        return result.copy();
    }

    public long energy() {
        return energy;
    }

    public SccTier tier() {
        return tier;
    }

    public ForgeRecipe.Event event() {
        return event;
    }

    public AnvilAction anvilAction() {
        return anvilAction;
    }

    public StellarModule module() {
        return module;
    }

    public SkyObject skyObject() {
        return skyObject;
    }

    public LensItem lens() {
        return lens;
    }

    /** True when this page produces the same item as {@code target}, whatever its damage or NBT. */
    public boolean matchesResult(ItemStack target) {
        return target != null && target.getItem() != null
            && result != null
            && result.getItem() != null
            && result.getItem() == target.getItem();
    }

    /** True when {@code target} is accepted by any input slot of this page. */
    public boolean matchesIngredient(ItemStack target) {
        for (Slot slot : slots) {
            if (slot.matches(target)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String toString() {
        return id;
    }
}
