package io.github.miguelsilvaporto.sccport.storage;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/**
 * Immutable identity of an item stack: item, damage and NBT. The hash is computed once at
 * construction and unequal keys answer before their NBT is compared. Equal live kinds share one
 * instance through a weak table: as long as a key is held (for example by a vault index or a
 * snapshot) a lookup of the same kind reuses it without copying the NBT; when nothing holds it
 * anymore it is collected, so the table cannot grow without bound.
 */
public final class ItemKey {

    private static final Map<ItemKey, WeakReference<ItemKey>> SHARED = new WeakHashMap<ItemKey, WeakReference<ItemKey>>();

    private final Item item;
    private final int damage;
    private final NBTTagCompound tag;
    private final int tagHash;
    private final int hash;

    private ItemKey(Item item, int damage, NBTTagCompound tag, int hash) {
        this.item = item;
        this.damage = damage;
        this.tag = tag;
        this.tagHash = tag == null ? 0 : tag.hashCode();
        this.hash = hash;
    }

    public static ItemKey of(ItemStack stack) {
        if (stack == null) {
            return null;
        }
        Item item = stack.getItem();
        if (item == null) {
            return null;
        }
        int damage = stack.getItemDamage();
        NBTTagCompound raw = stack.stackTagCompound;
        int hash = computeHash(item, damage, raw);
        synchronized (SHARED) {
            ItemKey probe = new ItemKey(item, damage, raw, hash);
            WeakReference<ItemKey> reference = SHARED.get(probe);
            ItemKey existing = reference == null ? null : reference.get();
            if (existing != null) {
                return existing;
            }
            NBTTagCompound owned = raw == null ? null : (NBTTagCompound) raw.copy();
            ItemKey key = new ItemKey(item, damage, owned, hash);
            SHARED.put(key, new WeakReference<ItemKey>(key));
            return key;
        }
    }

    /**
     * Builds a key taking ownership of {@code tag}. The caller must not keep or change the tag
     * afterwards; used when loading freshly parsed NBT so the parsed tag is not copied again.
     */
    public static ItemKey adopt(Item item, int damage, NBTTagCompound tag) {
        if (item == null) {
            return null;
        }
        int hash = computeHash(item, damage, tag);
        synchronized (SHARED) {
            ItemKey probe = new ItemKey(item, damage, tag, hash);
            WeakReference<ItemKey> reference = SHARED.get(probe);
            ItemKey existing = reference == null ? null : reference.get();
            if (existing != null) {
                return existing;
            }
            ItemKey key = new ItemKey(item, damage, tag, hash);
            SHARED.put(key, new WeakReference<ItemKey>(key));
            return key;
        }
    }

    private static int computeHash(Item item, int damage, NBTTagCompound tag) {
        int result = System.identityHashCode(item);
        result = 31 * result + damage;
        result = 31 * result + (tag == null ? 0 : tag.hashCode());
        return result;
    }

    /** The stored tag itself for package-local readers; never mutate or expose it. */
    NBTTagCompound rawTag() {
        return tag;
    }

    /** Identifies a stack for immediate lookups only; the tag is not copied, so never store the result. */
    public static ItemKey lookup(ItemStack stack) {
        if (stack == null) {
            return null;
        }
        Item item = stack.getItem();
        if (item == null) {
            return null;
        }
        int damage = stack.getItemDamage();
        NBTTagCompound tag = stack.stackTagCompound;
        return new ItemKey(item, damage, tag, computeHash(item, damage, tag));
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

    /** True when this key carries NBT data. */
    public boolean hasTag() {
        return tag != null;
    }

    /** Hash of the stored tag, computed once; zero without NBT. */
    public int tagHash() {
        return tagHash;
    }

    /** Compares the stored NBT with another tag without copying it. */
    public boolean sameTag(NBTTagCompound other) {
        return tag == other || tag != null && tag.equals(other);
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

    /** Writes the stack NBT of this key (count 1) without building an ItemStack or copying the tag. */
    public void writeToNBTTag(NBTTagCompound target, int count) {
        target.setShort("id", (short) Item.getIdFromItem(item));
        target.setByte("Count", (byte) count);
        target.setShort("Damage", (short) damage);
        if (tag != null) {
            target.setTag("tag", tag);
        } else {
            target.removeTag("tag");
        }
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
        if (hash != other.hash || item != other.item || damage != other.damage) {
            return false;
        }
        if (tag == other.tag) {
            return true;
        }
        return tag != null && other.tag != null && tag.equals(other.tag);
    }

    @Override
    public int hashCode() {
        return hash;
    }
}
