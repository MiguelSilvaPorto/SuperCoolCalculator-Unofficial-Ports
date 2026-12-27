package io.github.miguelsilvaporto.sccport.forge;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.GearModules;
import io.github.miguelsilvaporto.sccport.gear.StellarBladeItem;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.gear.StellarExoItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;
import io.github.miguelsilvaporto.sccport.gear.StellarModuleItem;
import io.github.miguelsilvaporto.sccport.tier.OmniMiningUpgradeItem;
import io.github.miguelsilvaporto.sccport.tier.StarAnvilUpgrade;

/**
 * Pure rules of the Star Anvil, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code gear/StarAnvilMenu.java} and {@code gear/StellarGear.java}. Every method keeps the gear
 * stack's NBT (enchantments, name, energy, switches, modules) intact and only touches the
 * fields an operation is allowed to change.
 */
public final class AnvilLogic {

    public enum UpgradeKind {
        NONE,
        WINGS,
        OMNI,
        TIER,
        MODULE
    }

    private AnvilLogic() {}

    public static boolean isElytra(ItemStack stack) {
        return stack != null && stack.getItem() == ForgeCompatibility.elytra();
    }

    /** Slot 1 accepts Star Cores, the wings stand-in, Omni Mining and Stellar Modules. */
    public static boolean isAddon(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) {
            return false;
        }
        Item item = stack.getItem();
        return item instanceof StarCoreItem || item instanceof OmniMiningUpgradeItem
            || item instanceof StellarModuleItem
            || isElytra(stack);
    }

    public static boolean canInstallWings(ItemStack tool, ItemStack addon) {
        if (tool == null || addon == null || !(tool.getItem() instanceof StellarExoItem)) {
            return false;
        }
        StellarExoItem exo = (StellarExoItem) tool.getItem();
        return exo.kind() == GearEffect.Kind.EXO_CHEST && StellarGear.tier(tool) >= 5
            && !StellarGear.hasWings(tool)
            && isElytra(addon);
    }

    public static boolean canInstallOmni(ItemStack tool, ItemStack addon) {
        return tool != null && addon != null
            && tool.getItem() instanceof StellarDrillItem
            && !StellarGear.hasOmni(tool)
            && addon.getItem() instanceof OmniMiningUpgradeItem;
    }

    public static boolean canUpgrade(ItemStack tool, ItemStack addon) {
        if (tool == null || addon == null || tool.stackSize <= 0 || addon.stackSize <= 0) {
            return false;
        }
        if (canInstallWings(tool, addon) || canInstallOmni(tool, addon)) {
            return true;
        }
        if (addon.getItem() instanceof StellarModuleItem) {
            return GearModules.canInstall(tool, ((StellarModuleItem) addon.getItem()).module());
        }
        if (StellarGear.isGear(tool) && addon.getItem() instanceof StarCoreItem) {
            int tier = StellarGear.tier(tool);
            return tier < StellarGear.MAX_TIER && ((StarCoreItem) addon.getItem()).tier()
                .ordinal() == tier + 1;
        }
        return false;
    }

    /**
     * Runs the action 100 operation in the original order (wings, Omni Mining, tier core; the port
     * also installs one module level). Consumes exactly one addon on success.
     */
    public static UpgradeKind applyUpgrade(ItemStack tool, ItemStack addon) {
        if (tool == null || addon == null || tool.stackSize <= 0 || addon.stackSize <= 0) {
            return UpgradeKind.NONE;
        }
        if (canInstallWings(tool, addon)) {
            StellarGear.setMode(tool, StellarGear.mode(tool) | StellarGear.MODE_WINGS | StellarGear.MODE_WINGS_ELYTRA);
            addon.stackSize--;
            return UpgradeKind.WINGS;
        }
        if (canInstallOmni(tool, addon)) {
            StellarGear.installOmni(tool);
            addon.stackSize--;
            return UpgradeKind.OMNI;
        }
        if (addon.getItem() instanceof StellarModuleItem) {
            StellarModule module = ((StellarModuleItem) addon.getItem()).module();
            if (GearModules.canInstall(tool, module)) {
                GearModules.install(tool, module);
                addon.stackSize--;
                return UpgradeKind.MODULE;
            }
            return UpgradeKind.NONE;
        }
        if (StellarGear.isGear(tool) && addon.getItem() instanceof StarCoreItem) {
            int tier = StellarGear.tier(tool);
            if (tier < StellarGear.MAX_TIER && ((StarCoreItem) addon.getItem()).tier()
                .ordinal() == tier + 1) {
                StellarGear.setTier(tool, tier + 1);
                addon.stackSize--;
                return UpgradeKind.TIER;
            }
        }
        return UpgradeKind.NONE;
    }

    public static boolean canResonate(ItemStack tool) {
        if (tool == null || !(tool.getItem() instanceof StellarBladeItem)) {
            return false;
        }
        return StarAnvilUpgrade.canResonate(StellarGear.resonance(tool), ForgeConfig.resonanceCap());
    }

    public static int resonanceCost(ItemStack tool) {
        return StarAnvilUpgrade.resonanceCost(tool == null ? 0 : StellarGear.resonance(tool));
    }

    public static int countChronon(ItemStack[] inventory) {
        return count(inventory, ForgeMaterials.CHRONON);
    }

    public static int count(ItemStack[] inventory, Item item) {
        if (inventory == null || item == null) {
            return 0;
        }
        int total = 0;
        for (ItemStack stack : inventory) {
            if (stack != null && stack.getItem() == item) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    /** Pays {@code amount} Chronon from main inventory slots if all of it is there. */
    public static boolean payChronon(ItemStack[] mainInventory, int amount, boolean creative) {
        if (creative || amount <= 0) {
            return true;
        }
        if (count(mainInventory, ForgeMaterials.CHRONON) < amount) {
            return false;
        }
        int left = amount;
        for (int i = 0; i < mainInventory.length && left > 0; i++) {
            ItemStack stack = mainInventory[i];
            if (stack == null || stack.getItem() != ForgeMaterials.CHRONON) {
                continue;
            }
            int take = Math.min(left, stack.stackSize);
            stack.stackSize -= take;
            left -= take;
            if (stack.stackSize <= 0) {
                mainInventory[i] = null;
            }
        }
        return left <= 0;
    }

    /**
     * Removes one module level from the tool and returns the module item stack, or null when the
     * tool has none or the module item cannot be resolved (in which case the tool is untouched).
     */
    public static ItemStack takeModule(ItemStack tool, StellarModule module) {
        if (tool == null || module == null || !StellarGear.isGear(tool) || GearModules.count(tool, module) <= 0) {
            return null;
        }
        Item item = moduleItem(module);
        if (item == null) {
            return null;
        }
        if (!GearModules.remove(tool, module)) {
            return null;
        }
        return new ItemStack(item, 1, 0);
    }

    public static Item moduleItem(StellarModule module) {
        if (module == null) {
            return null;
        }
        Item item = GearModules.item(module);
        if (item != null) {
            return item;
        }
        try {
            Object registered = Item.itemRegistry.getObject("scc_unofficial:stellar_module_" + module.id);
            return registered instanceof Item ? (Item) registered : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Adds {@code stack} to the main inventory array, stacking up to the item's maximum first.
     * Returns the part that did not fit, or null when everything fit.
     */
    public static ItemStack giveToMain(ItemStack[] mainInventory, ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || mainInventory == null) {
            return stack;
        }
        int max = Math.min(stack.getMaxStackSize(), 64);
        for (int i = 0; i < mainInventory.length && stack.stackSize > 0; i++) {
            ItemStack existing = mainInventory[i];
            if (existing != null && canStack(existing, stack) && existing.stackSize < max) {
                int add = Math.min(stack.stackSize, max - existing.stackSize);
                existing.stackSize += add;
                stack.stackSize -= add;
            }
        }
        for (int i = 0; i < mainInventory.length && stack.stackSize > 0; i++) {
            if (mainInventory[i] == null) {
                int add = Math.min(stack.stackSize, max);
                ItemStack copy = stack.copy();
                copy.stackSize = add;
                mainInventory[i] = copy;
                stack.stackSize -= add;
            }
        }
        if (stack.stackSize <= 0) {
            return null;
        }
        ItemStack leftover = stack.copy();
        return leftover.stackSize > 0 ? leftover : null;
    }

    private static boolean canStack(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && a.getItemDamage() == b.getItemDamage()
            && ItemStack.areItemStackTagsEqual(a, b);
    }
}
