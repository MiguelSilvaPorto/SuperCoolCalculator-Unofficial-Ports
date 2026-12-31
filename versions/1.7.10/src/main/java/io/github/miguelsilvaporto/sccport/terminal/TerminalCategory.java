/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Categories adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/TerminalCategory.java, translated to 1.7.10 item and ore dictionary means.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockFlower;
import net.minecraft.block.BlockLog;
import net.minecraft.block.BlockSapling;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemBucket;
import net.minecraft.item.ItemBucketMilk;
import net.minecraft.item.ItemEnchantedBook;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemReed;
import net.minecraft.item.ItemSeedFood;
import net.minecraft.item.ItemSeeds;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** The categories of the original terminal rail, decided with 1.7.10 means. */
public enum TerminalCategory {

    ALL("all"),
    ORES("ores"),
    MATERIALS("materials"),
    BLOCKS("blocks"),
    GEAR("gear"),
    FOOD("food"),
    PLANTS("plants"),
    MAGIC("magic"),
    FLUIDS("fluids");

    private static final String[] ORE_PREFIXES = { "ore" };
    private static final String[] MATERIAL_PREFIXES = { "ingot", "gem", "dust", "nugget", "plate", "gear", "rod" };
    private static final String[] GEAR_PREFIXES = { "tool", "armor" };
    private static final String[] PLANT_PREFIXES = { "seed", "crop" };

    /** Source of ore dictionary names; replaced in tests so matching does not need the game. */
    interface OreNameSource {

        List<String> namesOf(ItemStack stack);
    }

    private static final OreNameSource DEFAULT_ORE_NAMES = new OreNameSource() {

        @Override
        public List<String> namesOf(ItemStack stack) {
            try {
                int[] ids = OreDictionary.getOreIDs(stack);
                if (ids == null || ids.length == 0) {
                    return Collections.emptyList();
                }
                List<String> names = new ArrayList<String>(ids.length);
                for (int id : ids) {
                    String name = OreDictionary.getOreName(id);
                    if (name != null) {
                        names.add(name);
                    }
                }
                return names;
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.TERMINAL,
                    "Terminal category item failed",
                    ignored);
                return Collections.emptyList();
            }
        }
    };

    private static volatile OreNameSource oreNameSource = DEFAULT_ORE_NAMES;

    private final String id;
    private static final int CACHE_LIMIT = 100000;
    private final Map<ItemKey, Boolean> plainCache = new HashMap<ItemKey, Boolean>();

    TerminalCategory(String id) {
        this.id = id;
    }

    static void setOreNameSource(OreNameSource source) {
        oreNameSource = source == null ? DEFAULT_ORE_NAMES : source;
        clearCaches();
    }

    public String id() {
        return id;
    }

    public String labelKey() {
        return "scc.gui.terminal.category." + id;
    }

    /** Returns the category for a saved id, or null when it is unknown. */
    public static TerminalCategory byId(String id) {
        if (id == null) {
            return null;
        }
        for (TerminalCategory category : values()) {
            if (category.id.equals(id)) {
                return category;
            }
        }
        return null;
    }

    public boolean matches(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return false;
        }
        if (this == ALL) {
            return true;
        }
        if (isPlainCategory()) {
            Boolean cached = plainCache.get(key);
            if (cached == null) {
                cached = Boolean.valueOf(safeMatches(key.toStack(1)));
                if (plainCache.size() >= CACHE_LIMIT) {
                    plainCache.clear();
                }
                plainCache.put(key, cached);
            }
            return cached.booleanValue();
        }
        return safeMatches(key.toStack(1));
    }

    public boolean matches(ItemStack stack) {
        if (this == ALL) {
            return true;
        }
        return stack != null && stack.getItem() != null && safeMatches(stack);
    }

    private boolean isPlainCategory() {
        return this == ORES || this == MATERIALS || this == BLOCKS || this == FOOD || this == PLANTS || this == FLUIDS;
    }

    private boolean safeMatches(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        try {
            Item item = stack.getItem();
            switch (this) {
                case ORES:
                    return hasOrePrefix(stack, ORE_PREFIXES);
                case MATERIALS:
                    return hasOrePrefix(stack, MATERIAL_PREFIXES);
                case BLOCKS:
                    return item instanceof ItemBlock;
                case GEAR:
                    return stack.isItemStackDamageable() || hasOrePrefix(stack, GEAR_PREFIXES);
                case FOOD:
                    return item instanceof ItemFood;
                case PLANTS:
                    return isPlant(item, stack);
                case MAGIC:
                    return item instanceof ItemEnchantedBook || item instanceof ItemPotion || stack.isItemEnchanted();
                case FLUIDS:
                    return item instanceof ItemBucket || item instanceof ItemBucketMilk;
                default:
                    return true;
            }
        } catch (RuntimeException e) {
            return false;
        } catch (LinkageError e) {
            return false;
        }
    }

    private static boolean isPlant(Item item, ItemStack stack) {
        if (item instanceof ItemSeeds || item instanceof ItemSeedFood || item instanceof ItemReed) {
            return true;
        }
        if (item instanceof ItemBlock) {
            Block block = ((ItemBlock) item).field_150939_a;
            if (block instanceof BlockSapling || block instanceof BlockFlower
                || block instanceof BlockDoublePlant
                || block instanceof BlockLog) {
                return true;
            }
        }
        return hasOrePrefix(stack, PLANT_PREFIXES);
    }

    private static boolean hasOrePrefix(ItemStack stack, String[] prefixes) {
        List<String> names = oreNameSource.namesOf(stack);
        if (names == null || names.isEmpty()) {
            return false;
        }
        for (String name : names) {
            if (name == null || name.isEmpty()) {
                continue;
            }
            String lower = name.toLowerCase(Locale.ROOT);
            for (String prefix : prefixes) {
                if (lower.startsWith(prefix)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static void clearCaches() {
        for (TerminalCategory category : values()) {
            category.plainCache.clear();
        }
    }
}
