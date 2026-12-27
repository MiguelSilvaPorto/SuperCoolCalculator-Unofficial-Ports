package io.github.miguelsilvaporto.sccport.gear;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/**
 * Temporary vanilla Looting boost for the Looting module, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), StellarBladeItem/StellarBowItem.getEnchantmentLevel and GearModules.looting.
 *
 * <p>
 * 1.7.10 computes mob drops in {@code EntityLivingBase.onDeath} from the held item's vanilla
 * Looting enchantment, with no per-item hook before the drop roll. The module therefore raises
 * the held stack's "ench" Looting entry for the duration of that one death (from LivingDeathEvent
 * until LivingDropsEvent) and restores the exact original NBT afterwards. The original tag is
 * copied, so no module data, name, enchantment or energy is changed on the real item.
 * </p>
 */
public final class GearLooting {

    private GearLooting() {}

    public static final class Boost {

        private final ItemStack stack;
        private final NBTTagCompound original;

        private Boost(ItemStack stack, NBTTagCompound original) {
            this.stack = stack;
            this.original = original;
        }

        public ItemStack stack() {
            return stack;
        }

    }

    public static int vanilla(ItemStack stack) {
        if (stack == null) {
            return 0;
        }
        return EnchantmentHelper.getEnchantmentLevel(Enchantment.looting.effectId, stack);
    }

    /** Looting level the original item hook would report for this weapon. */
    public static int desired(ItemStack weapon, GearEffect bonusEffect) {
        if (weapon == null) {
            return 0;
        }
        boolean bonus = bonusEffect != null && StellarGear.energy(weapon) > 0
            && StellarGear.active(weapon, bonusEffect);
        return GearModules.looting(weapon, vanilla(weapon), bonus);
    }

    /**
     * Raises the stack's vanilla Looting to {@code desired} when it is higher than the current
     * value. Returns null when no change is needed.
     */
    public static Boost raise(ItemStack stack, int desired) {
        if (stack == null || desired <= vanilla(stack)) {
            return null;
        }
        NBTTagCompound original = stack.getTagCompound() == null ? null
            : (NBTTagCompound) stack.getTagCompound()
                .copy();
        setLooting(stack, desired);
        return new Boost(stack, original);
    }

    public static void restore(Boost boost) {
        if (boost == null || boost.stack == null) {
            return;
        }
        boost.stack.setTagCompound(boost.original == null ? null : (NBTTagCompound) boost.original.copy());
    }

    private static void setLooting(ItemStack stack, int level) {
        NBTTagCompound root = stack.getTagCompound();
        if (root == null) {
            root = new NBTTagCompound();
            stack.setTagCompound(root);
        }
        NBTTagList ench = root.getTagList("ench", 10);
        boolean found = false;
        for (int i = 0; i < ench.tagCount(); i++) {
            NBTTagCompound entry = ench.getCompoundTagAt(i);
            if (entry.getShort("id") == Enchantment.looting.effectId) {
                entry.setShort("lvl", (short) level);
                found = true;
                break;
            }
        }
        if (!found) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setShort("id", (short) Enchantment.looting.effectId);
            entry.setShort("lvl", (short) level);
            ench.appendTag(entry);
        }
        root.setTag("ench", ench);
    }
}
