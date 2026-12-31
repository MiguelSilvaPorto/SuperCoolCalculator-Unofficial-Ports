/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Meteorite loot adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * cosmos/MeteorLoot.java and x/data/scc/loot_table/meteorite/ores.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Meteorite and Sky Harvester catch loot. The original weights and counts are kept; 1.21 raw
 * ores are replaced by the matching GTNH crushed ores (see docs/research/sky-events.md §9).
 */
public final class MeteorLoot {

    public static final float BONUS_CHANCE = 0.35F;

    /** Builds one loot stack for a named ore entry; tests inject their own. */
    public interface Resolver {

        ItemStack create(String key, int count);
    }

    public static final class OreEntry {

        public final String key;
        public final int weight;
        public final int min;
        public final int max;

        OreEntry(String key, int weight, int min, int max) {
            this.key = key;
            this.weight = weight;
            this.min = min;
            this.max = max;
        }
    }

    /** meteorite/ores.json order, weights and uniform counts. */
    public static final OreEntry[] ORES = { new OreEntry("iron", 30, 1, 3), new OreEntry("copper", 22, 2, 4),
        new OreEntry("gold", 14, 1, 2), new OreEntry("redstone", 12, 2, 5), new OreEntry("lapis", 10, 2, 4),
        new OreEntry("quartz", 8, 1, 3), new OreEntry("amethyst", 8, 1, 3), new OreEntry("emerald", 3, 1, 1),
        new OreEntry("diamond", 3, 1, 1) };

    private static final int TOTAL_WEIGHT;

    static {
        int total = 0;
        for (OreEntry entry : ORES) {
            total += entry.weight;
        }
        TOTAL_WEIGHT = total;
    }

    private static final String[] EXCLUDED_PARTS = { "ancient_debris", "ancientdebris", "netherite", "allthemodium",
        "vibranium", "unobtainium", "draconium", "awakened", "inferium", "prosperity", "soulium", "neutronium",
        "dark_matter", "darkmatter", "singularity", "infinity", "cosmic", "chaotic", "endgame", "creative" };

    /** Default resolver on a live game: OreDictionary first, vanilla fallback. */
    public static final Resolver DEFAULT = new Resolver() {

        @Override
        public ItemStack create(String key, int count) {
            ItemStack stack;
            if ("iron".equals(key)) {
                stack = firstOre("crushedIron", "dustIron", "ingotIron");
                if (stack == null) {
                    stack = vanilla(Items.iron_ingot, 0);
                }
            } else if ("copper".equals(key)) {
                stack = firstOre("crushedCopper", "dustCopper", "ingotCopper");
                if (stack == null) {
                    // Vanilla 1.7.10 has no copper; GTNH always provides crushedCopper/ingotCopper.
                    stack = vanilla(Items.iron_ingot, 0);
                }
            } else if ("gold".equals(key)) {
                stack = firstOre("crushedGold", "dustGold", "ingotGold");
                if (stack == null) {
                    stack = vanilla(Items.gold_ingot, 0);
                }
            } else if ("redstone".equals(key)) {
                stack = vanilla(Items.redstone, 0);
            } else if ("lapis".equals(key)) {
                stack = vanilla(Items.dye, 4);
            } else if ("quartz".equals(key)) {
                stack = vanilla(Items.quartz, 0);
            } else if ("amethyst".equals(key)) {
                stack = firstOre("gemAmethyst");
                if (stack == null) {
                    stack = vanilla(Items.quartz, 0);
                }
            } else if ("emerald".equals(key)) {
                stack = vanilla(Items.emerald, 0);
            } else if ("diamond".equals(key)) {
                stack = vanilla(Items.diamond, 0);
            } else {
                return null;
            }
            if (stack == null || stack.getItem() == null) {
                return null;
            }
            stack.stackSize = Math.max(1, count);
            return stack;
        }
    };

    private MeteorLoot() {}

    private static ItemStack vanilla(Item item, int meta) {
        if (item == null) {
            return null;
        }
        return new ItemStack(item, 1, meta);
    }

    public static ItemStack firstOre(String... names) {
        if (names == null) {
            return null;
        }
        for (String name : names) {
            if (name == null) {
                continue;
            }
            List<ItemStack> stacks;
            try {
                stacks = OreDictionary.getOres(name);
            } catch (Throwable ignored) {
                stacks = null;
            }
            if (stacks == null || stacks.isEmpty()) {
                continue;
            }
            for (ItemStack stack : stacks) {
                if (stack != null && stack.getItem() != null) {
                    ItemStack copy = stack.copy();
                    copy.stackSize = 1;
                    return copy;
                }
            }
        }
        return null;
    }

    public static List<ItemStack> roll(Random random) {
        return roll(random, DEFAULT);
    }

    public static List<ItemStack> roll(Random random, Resolver resolver) {
        List<ItemStack> result = new ArrayList<ItemStack>(3);
        if (random == null || resolver == null) {
            return result;
        }
        int rolls = 2 + random.nextInt(2);
        for (int i = 0; i < rolls; i++) {
            int pick = random.nextInt(TOTAL_WEIGHT);
            int seen = 0;
            OreEntry chosen = ORES[ORES.length - 1];
            for (OreEntry entry : ORES) {
                seen += entry.weight;
                if (pick < seen) {
                    chosen = entry;
                    break;
                }
            }
            int count = chosen.min + random.nextInt(chosen.max - chosen.min + 1);
            ItemStack stack = resolver.create(chosen.key, count);
            if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
                result.add(stack);
            }
        }
        return result;
    }

    public static List<ItemStack> bonus(Random random) {
        if (random == null || random.nextFloat() >= BONUS_CHANCE) {
            return new ArrayList<ItemStack>();
        }
        return pickBonus(random, candidates());
    }

    /** The pick itself without touching a world, so tests can supply their own candidates. */
    public static List<ItemStack> bonus(Random random, List<ItemStack> candidates) {
        if (random == null || random.nextFloat() >= BONUS_CHANCE) {
            return new ArrayList<ItemStack>();
        }
        return pickBonus(random, candidates);
    }

    private static List<ItemStack> pickBonus(Random random, List<ItemStack> candidates) {
        List<ItemStack> result = new ArrayList<ItemStack>(1);
        if (candidates == null || candidates.isEmpty()) {
            return result;
        }
        ItemStack pick = candidates.get(random.nextInt(candidates.size()));
        if (pick == null || pick.getItem() == null) {
            return result;
        }
        ItemStack copy = pick.copy();
        copy.stackSize = 1 + random.nextInt(2);
        result.add(copy);
        return result;
    }

    /** OreDictionary ore blocks and crushed/raw material items, filtered like MeteorLoot.allowed. */
    public static List<ItemStack> candidates() {
        LinkedHashSet<String> seen = new LinkedHashSet<String>();
        List<ItemStack> result = new ArrayList<ItemStack>();
        String[] names;
        try {
            names = OreDictionary.getOreNames();
        } catch (Throwable ignored) {
            names = null;
        }
        if (names == null) {
            return result;
        }
        for (String name : names) {
            if (name == null) {
                continue;
            }
            String lower = name.toLowerCase(Locale.ROOT);
            if (!(lower.startsWith("ore") || lower.startsWith("crushed") || lower.startsWith("raw"))) {
                continue;
            }
            List<ItemStack> stacks;
            try {
                stacks = OreDictionary.getOres(name);
            } catch (Throwable ignored) {
                continue;
            }
            for (ItemStack stack : stacks) {
                if (!allowed(stack)) {
                    continue;
                }
                String id = stack.getItem()
                    .getUnlocalizedName(stack) + "#"
                    + stack.getItemDamage();
                if (seen.add(id)) {
                    ItemStack copy = stack.copy();
                    copy.stackSize = 1;
                    result.add(copy);
                }
                break;
            }
        }
        return result;
    }

    /** Allowed bonus pick: no endgame/excluded item, COMMON rarity only, not our own namespace. */
    public static boolean allowed(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        Item item = stack.getItem();
        String registry = "";
        try {
            Object name = Item.itemRegistry.getNameForObject(item);
            registry = name == null ? ""
                : String.valueOf(name)
                    .toLowerCase(Locale.ROOT);
        } catch (Throwable ignored) {
            registry = "";
        }
        int colon = registry.indexOf(':');
        String namespace = colon >= 0 ? registry.substring(0, colon) : registry;
        if ("scc".equals(namespace) || namespace.startsWith("scc_")) {
            return false;
        }
        String haystack = (registry + " " + item.getUnlocalizedName(stack)).toLowerCase(Locale.ROOT);
        for (String part : EXCLUDED_PARTS) {
            if (haystack.contains(part)) {
                return false;
            }
        }
        if (item == Items.blaze_rod || item == Items.nether_star
            || item == Item.getItemFromBlock(Blocks.dragon_egg)
            || item == Items.blaze_powder
            || item == Items.fire_charge
            || item == Items.magma_cream) {
            return false;
        }
        EnumRarity rarity;
        try {
            rarity = item.getRarity(stack);
        } catch (Throwable ignored) {
            rarity = EnumRarity.common;
        }
        if (rarity != null && rarity != EnumRarity.common) {
            return false;
        }
        return true;
    }

    public static List<ItemStack> caught(World world, SccTier tier, Random random) {
        List<ItemStack> result = roll(random);
        result.addAll(bonus(random));
        addMatter(result, tier, random, ForgeMaterials.STAR_SHARD, null);
        return result;
    }

    /**
     * Add 1..3 star matter of the lens tier (or 2..4 Star Shards for a Basic/null lens) to the
     * caught loot. Split out so the count rule can be tested without Bootstrap.
     */
    public static void addMatter(List<ItemStack> result, SccTier tier, Random random, Item starShard, Item[] matter) {
        if (result == null || random == null) {
            return;
        }
        ItemStack stack = null;
        if (tier != null && tier != SccTier.BASIC && matter != null) {
            int index = tier.ordinal() - 1;
            if (index >= 0 && index < matter.length && matter[index] != null) {
                stack = new ItemStack(matter[index], 1 + random.nextInt(3));
            }
        }
        if (stack == null && tier != null && tier != SccTier.BASIC) {
            SkyObject object = SkyObject.values()[Math.max(0, Math.min(4, tier.ordinal() - 1))];
            Item item = object.matterItem();
            if (item != null) {
                stack = new ItemStack(item, 1 + random.nextInt(3));
            }
        }
        if (stack == null) {
            if (starShard == null) {
                return;
            }
            stack = new ItemStack(starShard, 2 + random.nextInt(3));
        }
        result.add(stack);
    }

    /** Silk Touch keeps the meteorite block; otherwise shards, ores and the 35 % bonus. */
    public static List<ItemStack> meteoriteDrops(World world, boolean silkTouch, Random random, Item blockItem) {
        List<ItemStack> drops = new ArrayList<ItemStack>();
        if (silkTouch) {
            if (blockItem != null) {
                drops.add(new ItemStack(blockItem, 1));
            }
            return drops;
        }
        drops.addAll(roll(random));
        drops.addAll(bonus(random));
        if (random != null) {
            if (ForgeMaterials.STAR_SHARD != null) {
                drops.add(new ItemStack(ForgeMaterials.STAR_SHARD, 1 + random.nextInt(3)));
            }
        }
        return drops;
    }

    /** Set of item names excluded by the original tag for quick unit checks. */
    public static Set<String> excludedWords() {
        Set<String> words = new HashSet<String>();
        for (String part : EXCLUDED_PARTS) {
            words.add(part);
        }
        return words;
    }

    /** 1.7.10 block guard used by the tag-style rules. */
    static boolean isAirOrNull(Block block) {
        return block == null || block == Blocks.air;
    }
}
