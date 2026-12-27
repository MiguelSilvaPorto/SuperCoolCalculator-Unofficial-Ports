package io.github.miguelsilvaporto.sccport.forge;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.GearInventory;
import io.github.miguelsilvaporto.sccport.gear.GearModules;
import io.github.miguelsilvaporto.sccport.gear.StellarBladeItem;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.gear.StellarExoItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;
import io.github.miguelsilvaporto.sccport.gear.StellarModuleItem;
import io.github.miguelsilvaporto.sccport.tier.OmniMiningUpgradeItem;
import io.github.miguelsilvaporto.sccport.tier.StarAnvilUpgrade;
import io.github.miguelsilvaporto.sccport.tools.StellarPocket;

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
        MODULE,
        POCKET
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

    /** Pocket upgrade stand-in for the 1.7.10-absent smithing table: pocket + shard + ingot. */
    public static boolean isPocketAddon(ItemStack tool, ItemStack addon) {
        if (!StellarPocket.isPocket(tool) || nextPocketSize(tool) < 0) {
            return false;
        }
        if (addon == null || addon.stackSize <= 0) {
            return false;
        }
        return addon.getItem() == ForgeMaterials.STAR_SHARD
            || addon.getItem() == ForgeMaterials.STELLAR_STEEL_INGOT;
    }

    /** 9 -> 18 -> 27, or -1 for a pocket that cannot be upgraded. */
    public static int nextPocketSize(ItemStack pocket) {
        if (!StellarPocket.isPocket(pocket)) {
            return -1;
        }
        int size = StellarPocket.size(pocket);
        return size == 9 ? 18 : (size == 18 ? 27 : -1);
    }

    /**
     * Pocket upgrade checks: one of Star Shard / Stellar Steel Ingot in the addon slot and the
     * other in the main inventory (creative mode does not require the inventory material).
     */
    public static boolean canPocketUpgrade(ItemStack tool, ItemStack addon, ItemStack[] mainInventory,
        boolean creative) {
        if (!isPocketAddon(tool, addon)) {
            return false;
        }
        if (addon.getItem() == ForgeMaterials.STAR_SHARD) {
            return creative || count(mainInventory, ForgeMaterials.STELLAR_STEEL_INGOT) >= 1;
        }
        return creative || count(mainInventory, ForgeMaterials.STAR_SHARD) >= 1;
    }

    public static boolean canUpgrade(ItemStack tool, ItemStack addon, ItemStack[] mainInventory, boolean creative) {
        if (StellarPocket.isPocket(tool)) {
            return canPocketUpgrade(tool, addon, mainInventory, creative);
        }
        return canUpgrade(tool, addon);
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

    /** Overload adding the pocket upgrade; gear upgrades keep their existing 2-argument rules. */
    public static UpgradeKind applyUpgrade(ItemStack tool, ItemStack addon, ItemStack[] mainInventory,
        boolean creative) {
        if (StellarPocket.isPocket(tool)) {
            if (!canPocketUpgrade(tool, addon, mainInventory, creative)) {
                return UpgradeKind.NONE;
            }
            int next = nextPocketSize(tool);
            boolean slotShard = addon.getItem() == ForgeMaterials.STAR_SHARD;
            if (!slotShard && !creative && count(mainInventory, ForgeMaterials.STAR_SHARD) < 1) {
                return UpgradeKind.NONE;
            }
            if (!StellarPocket.setSlots(tool, next)) {
                return UpgradeKind.NONE;
            }
            if (slotShard) {
                if (!creative && !consumeOne(mainInventory, ForgeMaterials.STELLAR_STEEL_INGOT)) {
                    return UpgradeKind.NONE;
                }
            } else {
                addon.stackSize--;
            }
            return UpgradeKind.POCKET;
        }
        return applyUpgrade(tool, addon);
    }

    private static boolean consumeOne(ItemStack[] mainInventory, Item item) {
        if (mainInventory == null || item == null) {
            return false;
        }
        for (int i = 0; i < mainInventory.length; i++) {
            ItemStack stack = mainInventory[i];
            if (stack != null && stack.getItem() == item && stack.stackSize > 0) {
                stack.stackSize--;
                if (stack.stackSize <= 0) {
                    mainInventory[i] = null;
                }
                return true;
            }
        }
        return false;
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
        return GearInventory.giveToMain(mainInventory, stack);
    }
}
