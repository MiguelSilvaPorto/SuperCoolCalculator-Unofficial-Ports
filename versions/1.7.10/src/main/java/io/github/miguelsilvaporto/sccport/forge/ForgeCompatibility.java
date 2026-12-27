package io.github.miguelsilvaporto.sccport.forge;

import java.util.Arrays;
import java.util.List;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraftforge.oredict.OreDictionary;

/**
 * The single table of 1.7.10 / GTNH substitutes for items Super Cool Calculator 1.7.3 expects
 * from modern Minecraft. The user decides the final replacements later; until then each method
 * returns the closest available item and the port marks it in docs/research/star-forge.md §4.3.
 */
public final class ForgeCompatibility {

    public static final String ORE_NETHERITE = "ingotNetherite";
    public static final String ORE_AMETHYST = "gemAmethyst";
    public static final String ORE_COPPER = "ingotCopper";
    public static final String ORE_STONE = "stone";
    public static final String ORE_SCRAP = "scrapDebris";

    /** GregTech's own material ore-dictionary names, which our star materials must never take. */
    public static final List<String> FORBIDDEN_ORE_NAMES = Arrays.asList(
        "ingotNeutronium",
        "dustNeutronium",
        "plateNeutronium",
        "nuggetNeutronium",
        "ingotDarkMatter",
        "dustDarkMatter",
        "plateDarkMatter",
        "ingotStellarSteel",
        "dustStellarSteel",
        "ingotBluePlasma",
        "ingotRedDwarfEmber",
        "ingotSunCore");

    private ForgeCompatibility() {}

    private static Item lookup(String... names) {
        for (String name : names) {
            try {
                Object object = Item.itemRegistry.getObject(name);
                if (object instanceof Item) {
                    return (Item) object;
                }
            } catch (Throwable ignored) {
                // No registry (unit tests) or another mod failed to register its item.
            }
        }
        return null;
    }

    public static String resolveName(String... names) {
        for (String name : names) {
            if (lookup(name) != null) {
                return name;
            }
        }
        return null;
    }

    /** `ingotNetherite` when an ore entry exists, else the fallback item. */
    public static Object oreOr(String oreName, Item fallback) {
        try {
            if (!OreDictionary.getOres(oreName)
                .isEmpty()) {
                return oreName;
            }
        } catch (Throwable ignored) {
            // fall through to the closest item
        }
        return fallback;
    }

    public static Item dragonBreath() {
        Item item = lookup("minecraft:dragon_breath", "etfuturum:dragon_breath");
        return item == null ? Items.ghast_tear : item;
    }

    public static Item echoShard() {
        Item item = lookup("minecraft:echo_shard", "etfuturum:echo_shard");
        return item == null ? Items.nether_star : item;
    }

    public static Item elytra() {
        Item item = lookup("minecraft:elytra", "etfuturum:elytra");
        return item == null ? Items.feather : item;
    }

    public static Item blastFurnace() {
        Item item = lookup("minecraft:blast_furnace", "etfuturum:blast_furnace");
        return item == null ? Item.getItemFromBlock(net.minecraft.init.Blocks.furnace) : item;
    }

    public static Item netheriteIngot() {
        Item item = lookup("minecraft:netherite_ingot", "etfuturum:netherite_ingot");
        return item == null ? Items.diamond : item;
    }

    public static Item netheriteScrap() {
        Item item = lookup("minecraft:netherite_scrap", "etfuturum:netherite_scrap");
        return item == null ? Items.quartz : item;
    }

    public static Item netheriteTool(String kind, Item fallback) {
        Item item = lookup("etfuturum:netherite_" + kind, "minecraft:netherite_" + kind);
        return item == null ? fallback : item;
    }

    public static Item amethystShard() {
        Item item = lookup("minecraft:amethyst_shard", "etfuturum:amethyst_shard");
        return item == null ? Items.quartz : item;
    }

    public static Item lightningRod() {
        return Items.gold_ingot;
    }
}
