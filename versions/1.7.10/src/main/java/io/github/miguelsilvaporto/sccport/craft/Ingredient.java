package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Immutable list of accepted item stacks for one ingredient slot. */
public final class Ingredient {

    private final ArrayList<ItemStack> accepted;

    private Ingredient(List<ItemStack> accepted) {
        if (accepted == null || accepted.isEmpty()) {
            throw new IllegalArgumentException("ingredient needs at least one accepted item");
        }
        ArrayList<ItemStack> copies = new ArrayList<ItemStack>(accepted.size());
        for (ItemStack stack : accepted) {
            if (!ToolLogic.isValid(stack)) {
                throw new IllegalArgumentException("accepted item must be a non-empty item stack");
            }
            ItemStack copy = stack.copy();
            copy.stackSize = 1;
            copies.add(copy);
        }
        this.accepted = copies;
    }

    public static Ingredient of(ItemStack... accepted) {
        return new Ingredient(Arrays.asList(accepted));
    }

    public static Ingredient of(List<ItemStack> accepted) {
        return new Ingredient(accepted);
    }

    /** Read-only view for trusted planner code; callers must not mutate the stacks. */
    List<ItemStack> accepted() {
        return accepted;
    }

    /** Returns copies of every accepted item stack. */
    public List<ItemStack> getAccepted() {
        List<ItemStack> copies = new ArrayList<ItemStack>(accepted.size());
        for (int i = 0; i < accepted.size(); i++) {
            copies.add(
                accepted.get(i)
                    .copy());
        }
        return copies;
    }

    /** True when this item is the only one the slot takes, so nothing else can stand in for it. */
    public boolean takesOnly(ItemKey key) {
        if (key == null) {
            return false;
        }
        for (ItemStack stack : accepted) {
            if (!key.equals(ItemKey.of(stack))) {
                return false;
            }
        }
        return true;
    }

    public boolean matches(ItemStack stack) {
        if (!ToolLogic.isValid(stack)) {
            return false;
        }
        for (int i = 0; i < accepted.size(); i++) {
            if (ToolLogic.templateMatches(accepted.get(i), stack)) {
                return true;
            }
        }
        return false;
    }

    /** True when this slot is a tool that can be paid by wear instead of a consumed item. */
    public boolean isToolTemplate() {
        for (int i = 0; i < accepted.size(); i++) {
            if (ToolLogic.isToolStack(accepted.get(i))) {
                return true;
            }
        }
        return false;
    }
}
