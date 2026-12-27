package io.github.miguelsilvaporto.sccport.storage;

import java.util.Objects;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** Immutable identity of an item stack: item, damage and NBT. */
public final class ItemKey {

    private final Item item;
    private final int damage;
    private final NBTTagCompound tag;

    private ItemKey(Item item, int damage, NBTTagCompound tag) {
        this.item = item;
        this.damage = damage;
        this.tag = tag;
    }

    public static ItemKey of(ItemStack stack) {
        if (stack == null) {
            return null;
        }
        Item item = stack.getItem();
        if (item == null) {
            return null;
        }
        NBTTagCompound tag = stack.stackTagCompound == null ? null : (NBTTagCompound) stack.stackTagCompound.copy();
        return new ItemKey(item, stack.getItemDamage(), tag);
    }

    public Item getItem() {
        return item;
    }

    public int getDamage() {
        return damage;
    }

    /** Returns a copy of the NBT tag, or null when the stack has none. */
    public NBTTagCompound getTag() {
        return tag == null ? null : (NBTTagCompound) tag.copy();
    }

    public boolean matches(ItemStack stack) {
        if (stack == null || stack.getItem() != item || stack.getItemDamage() != damage) {
            return false;
        }
        NBTTagCompound otherTag = stack.stackTagCompound;
        if (tag == null) {
            return otherTag == null;
        }
        return tag.equals(otherTag);
    }

    /** Creates a new stack with this identity and the requested size. */
    public ItemStack toStack(int count) {
        ItemStack stack = new ItemStack(item, count, damage);
        if (tag != null) {
            stack.stackTagCompound = (NBTTagCompound) tag.copy();
        }
        return stack;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof ItemKey)) {
            return false;
        }
        ItemKey other = (ItemKey) obj;
        return item == other.item && damage == other.damage && Objects.equals(tag, other.tag);
    }

    @Override
    public int hashCode() {
        int result = System.identityHashCode(item);
        result = 31 * result + damage;
        result = 31 * result + (tag == null ? 0 : tag.hashCode());
        return result;
    }
}
