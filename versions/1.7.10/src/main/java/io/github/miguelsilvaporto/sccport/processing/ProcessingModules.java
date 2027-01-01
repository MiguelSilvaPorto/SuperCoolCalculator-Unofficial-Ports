/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The three Processing Calculator modules, their installation/removal and inventory handling,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/ProcessorModules.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Module items and the rules to install/remove them from a player's inventory. */
public final class ProcessingModules {

    public static final int ROUTING = ProcessingSettings.MODULE_ROUTING;
    public static final int SUPPLY = ProcessingSettings.MODULE_SUPPLY;
    public static final int PATTERN = ProcessingSettings.MODULE_PATTERN;

    public static final ProcessingModuleItem PATTERN_MODULE;
    public static final ProcessingModuleItem ROUTING_MODULE;
    public static final ProcessingModuleItem SUPPLY_MODULE;

    private static final ProcessingModuleItem[] ALL;
    private static final boolean[] REGISTERED_BITS = new boolean[8];

    static {
        PATTERN_MODULE = new ProcessingModuleItem(PATTERN, "pattern_module", "pattern_module");
        ROUTING_MODULE = new ProcessingModuleItem(ROUTING, "routing_module", "routing_module");
        SUPPLY_MODULE = new ProcessingModuleItem(SUPPLY, "supply_module", "supply_module");
        ALL = new ProcessingModuleItem[] { ROUTING_MODULE, SUPPLY_MODULE, PATTERN_MODULE };
    }

    private ProcessingModules() {}

    public static ProcessingModuleItem[] all() {
        return ALL.clone();
    }

    public static ProcessingModuleItem item(int bit) {
        if (bit == ROUTING) {
            return ROUTING_MODULE;
        }
        if (bit == SUPPLY) {
            return SUPPLY_MODULE;
        }
        if (bit == PATTERN) {
            return PATTERN_MODULE;
        }
        return null;
    }

    public static String id(int bit) {
        ProcessingModuleItem item = item(bit);
        return item == null ? "" : item.moduleId();
    }

    public static boolean isRegistered(int bit) {
        return bit > 0 && bit < REGISTERED_BITS.length && REGISTERED_BITS[bit];
    }

    public static int bitOf(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return 0;
        }
        for (ProcessingModuleItem item : ALL) {
            if (stack.getItem() == item) {
                return item.bit();
            }
        }
        return 0;
    }

    /** Registers the three items; called from the mod pre-initialisation handler. */
    public static void register(CreativeTabs tab) {
        for (ProcessingModuleItem item : ALL) {
            if (tab != null) {
                item.setCreativeTab(tab);
            }
            GameRegistry.registerItem(item, item.moduleId());
            REGISTERED_BITS[item.bit()] = true;
        }
    }

    /** Registers the crafting-table recipes (pattern recipe follows the 1.7.3 data file). */
    public static void registerRecipes() {
        GameRegistry.addRecipe(
            new ItemStack(PATTERN_MODULE, 1),
            " R ",
            "IWI",
            " G ",
            'R',
            net.minecraft.init.Items.redstone,
            'I',
            net.minecraft.init.Items.iron_ingot,
            'W',
            net.minecraft.init.Items.writable_book,
            'G',
            net.minecraft.init.Items.gold_ingot);
        GameRegistry.addRecipe(
            new ItemStack(ROUTING_MODULE, 1),
            " R ",
            "ICI",
            " G ",
            'R',
            net.minecraft.init.Items.redstone,
            'I',
            net.minecraft.init.Items.iron_ingot,
            'C',
            net.minecraft.init.Blocks.chest,
            'G',
            net.minecraft.init.Items.gold_ingot);
        GameRegistry.addRecipe(
            new ItemStack(SUPPLY_MODULE, 1),
            " R ",
            "IFI",
            " G ",
            'R',
            net.minecraft.init.Items.redstone,
            'I',
            net.minecraft.init.Items.iron_ingot,
            'F',
            net.minecraft.init.Items.coal,
            'G',
            net.minecraft.init.Items.gold_ingot);
    }

    /**
     * Removes one matching module from the carried stack or the player's inventory. Creative
     * players without the item may still install it, like the original creative shortcut.
     */
    public static boolean takeFromPlayer(EntityPlayer player, int bit) {
        if (player == null) {
            return false;
        }
        ProcessingModuleItem wanted = item(bit);
        if (wanted == null || !isRegistered(bit)) {
            return false;
        }
        ItemStack carried = player.inventory.getItemStack();
        if (carried != null && carried.getItem() == wanted && carried.stackSize > 0) {
            carried.stackSize--;
            player.inventory.setItemStack(carried.stackSize <= 0 ? null : carried);
            PlayerItems.changed(player);
            return true;
        }
        ItemStack[] main = player.inventory.mainInventory;
        for (int i = 0; i < main.length; i++) {
            ItemStack stack = main[i];
            if (stack != null && stack.getItem() == wanted && stack.stackSize > 0) {
                stack.stackSize--;
                if (stack.stackSize <= 0) {
                    main[i] = null;
                }
                PlayerItems.changed(player);
                return true;
            }
        }
        return player.capabilities != null && player.capabilities.isCreativeMode;
    }

    /** Takes one module out of the storage when the player carries none. */
    public static boolean takeFromNetwork(io.github.miguelsilvaporto.sccport.storage.NetworkView view, int bit) {
        ProcessingModuleItem wanted = item(bit);
        if (view == null || wanted == null || !isRegistered(bit)) {
            return false;
        }
        ItemStack got = view
            .extract(io.github.miguelsilvaporto.sccport.storage.ItemKey.of(new ItemStack(wanted, 1)), 1, false);
        return got != null && got.stackSize > 0;
    }

    /** Gives a removed module back to the player, dropping it when the inventory is full. */
    /**
     * Puts one module of this stack into the calculator, by Shift-click or by clicking the block with it; the stack is
     * the player's own and is made smaller here. False when the module is there already or the player may not build.
     */
    static boolean installFrom(EntityPlayer player, TileEntityProcessingCalculator tile, ItemStack stack) {
        int bit = stack == null || stack.stackSize <= 0 ? 0 : bitOf(stack);
        if (bit == 0 || !isRegistered(bit)
            || tile.settings()
                .hasModule(bit)
            || !SccSecurity
                .check(player, tile.getWorldObj(), tile.xCoord, tile.yCoord, tile.zCoord, SccSecurity.Right.BUILD)
            || !tile.installModule(bit)) {
            return false;
        }
        stack.stackSize--;
        PlayerItems.changed(player);
        return true;
    }

    public static void giveToPlayer(EntityPlayer player, int bit) {
        if (player == null) {
            return;
        }
        ProcessingModuleItem module = item(bit);
        if (module == null) {
            return;
        }
        PlayerItems.give(player, new ItemStack(module, 1));
    }

    /** True for a valid tier id (used by tests and diagnostics). */
    public static boolean validTier(SccTier tier) {
        return tier != null;
    }
}
