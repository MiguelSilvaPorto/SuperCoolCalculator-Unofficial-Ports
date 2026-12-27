package io.github.miguelsilvaporto.sccport.craft;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** Identity of a kind of crafting tool, independent of its wear. */
public final class ToolKind {

    public enum WearMode {
        /** Wear is stored in the item damage value; the item alone identifies the kind. */
        DAMAGE_WEAR,
        /** Wear is stored in NBT; the damage value is the tool type and part of the kind. */
        NBT_WEAR,
        /** The tool has only one use left and breaks on the next container request. */
        ONE_USE,
        /** A kept tool that returns itself unchanged, such as an electric tool or a catalyst. */
        REUSABLE
    }

    private final Item item;
    private final int typeDamage;
    private final WearMode mode;
    private final ItemStack template;

    ToolKind(Item item, int typeDamage, WearMode mode, ItemStack template) {
        this.item = item;
        this.typeDamage = typeDamage;
        this.mode = mode;
        this.template = template.copy();
        this.template.stackSize = 1;
    }

    public Item getItem() {
        return item;
    }

    public int getTypeDamage() {
        return typeDamage;
    }

    public WearMode getMode() {
        return mode;
    }

    /** Returns a fresh copy of the recipe template that identified this tool kind. */
    public ItemStack getTemplate() {
        return template.copy();
    }

    boolean accepts(ItemStack stack) {
        return ToolLogic.compatible(this, stack);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof ToolKind)) {
            return false;
        }
        ToolKind other = (ToolKind) obj;
        return item == other.item && typeDamage == other.typeDamage && mode == other.mode;
    }

    @Override
    public int hashCode() {
        int result = System.identityHashCode(item);
        result = 31 * result + typeDamage;
        result = 31 * result + mode.hashCode();
        return result;
    }

    @Override
    public String toString() {
        return "ToolKind{" + item.getUnlocalizedName() + ", type=" + typeDamage + ", mode=" + mode + "}";
    }
}
