package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.ItemStack;

/** Immutable list of accepted item stacks for one ingredient slot. */
public final class Ingredient {

    private final List<ItemStack> accepted;

    private Ingredient(List<ItemStack> accepted) {
        if (accepted == null || accepted.isEmpty()) {
            throw new IllegalArgumentException("ingredient needs at least one accepted item");
        }
        List<ItemStack> copies = new ArrayList<ItemStack>(accepted.size());
        for (ItemStack stack : accepted) {
            if (!ToolLogic.isValid(stack)) {
                throw new IllegalArgumentException("accepted item must be a non-empty item stack");
            }
            ItemStack copy = stack.copy();
            copy.stackSize = 1;
            copies.add(copy);
        }
        this.accepted = Collections.unmodifiableList(copies);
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
        for (ItemStack stack : accepted) {
            copies.add(stack.copy());
        }
        return copies;
    }

    public boolean matches(ItemStack stack) {
        if (!ToolLogic.isValid(stack)) {
            return false;
        }
        for (ItemStack template : accepted) {
            if (ToolLogic.templateMatches(template, stack)) {
                return true;
            }
        }
        return false;
    }

    /** True when this slot is a tool that can be paid by wear instead of a consumed item. */
    public boolean isToolTemplate() {
        for (ItemStack template : accepted) {
            if (ToolLogic.isToolStack(template)) {
                return true;
            }
        }
        return false;
    }
}
