package io.github.miguelsilvaporto.sccport.craft;

import java.util.regex.Pattern;

import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * How well a player can do something about an item that a plan lacks. A plan that cannot be carried
 * out is chosen so that it lacks things from the front of this list.
 */
public enum MissingKind {

    /** Raw material that is dug, grown or smelted: ore, ingot, dust, gem, log. */
    RAW(1.0D),
    /** Made by a recipe that this network cannot run, for example because it has no such machine. */
    MADE_ELSEWHERE(1.0e3D),
    /** Nothing makes it and nothing says where it comes from. */
    UNKNOWN(1.0e6D),
    /** Symbol that stands for "any circuit of this tier" and exists only in recipes. */
    SYMBOL(1.0e9D);

    private static final String[] RAW_NAMES = { "ore", "crushed", "ingot", "dust", "gem", "log", "crop", "sand",
        "gravel", "cobblestone", "stone" };

    /** For example dreamcraft:CircuitLV, shown as "Any LV Circuit". */
    private static final Pattern SYMBOL_NAME = Pattern.compile(
        "circuit[^a-z]*(ulv|lv|mv|hv|ev|iv|luv|zpm|uv|uhv|uev|uiv|umv|uxv|max)([^a-z]|$)|\\bany [a-z]+ circuit",
        Pattern.CASE_INSENSITIVE);

    /** What one missing piece weighs when two ways are compared. */
    final double weight;

    MissingKind(double weight) {
        this.weight = weight;
    }

    /** Kind by the names of the item alone; null when they say nothing. */
    static MissingKind byName(ItemKey key) {
        if (isSymbol(key)) {
            return SYMBOL;
        }
        return isRaw(key) ? RAW : null;
    }

    /** True for the ore dictionary names of raw material, such as ingotCopper or logWood. */
    static boolean isRawName(String oreName) {
        if (oreName == null || oreName.startsWith("dustSmall") || oreName.startsWith("dustTiny")) {
            // Parts of a dust, not something to gather.
            return false;
        }
        for (String prefix : RAW_NAMES) {
            if (oreName.startsWith(prefix)
                && (oreName.length() == prefix.length() || !Character.isLowerCase(oreName.charAt(prefix.length())))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isRaw(ItemKey key) {
        if (!gameStarted()) {
            return false;
        }
        try {
            for (int id : OreDictionary.getOreIDs(key.toStack(1))) {
                if (isRawName(OreDictionary.getOreName(id))) {
                    return true;
                }
            }
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
        return false;
    }

    /** The ore dictionary cannot be used before the blocks of the game exist. */
    private static boolean gameStarted() {
        try {
            return Blocks.water != null;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static boolean isSymbol(ItemKey key) {
        StringBuilder names = new StringBuilder();
        ItemStack stack = key.toStack(1);
        try {
            names.append(Item.itemRegistry.getNameForObject(key.getItem()));
        } catch (RuntimeException ignored) {
            // keep the other names
        }
        try {
            names.append(' ')
                .append(
                    key.getItem()
                        .getUnlocalizedName());
        } catch (RuntimeException ignored) {
            // keep the other names
        }
        if (names.indexOf("ircuit") < 0) {
            return false;
        }
        try {
            names.append(' ')
                .append(stack.getDisplayName());
        } catch (RuntimeException ignored) {
            // keep the other names
        }
        return SYMBOL_NAME.matcher(names)
            .find();
    }
}
