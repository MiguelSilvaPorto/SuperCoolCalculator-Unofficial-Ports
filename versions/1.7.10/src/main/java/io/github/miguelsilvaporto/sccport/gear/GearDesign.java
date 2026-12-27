package io.github.miguelsilvaporto.sccport.gear;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/**
 * Paint designs from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), GearDesign.java.
 * Colours are kept for the study/table and for the tooltip; 1.7.10 item and armor
 * layers can use the design textures copied into textures/items/design and
 * textures/models/armor.
 */
public final class GearDesign {

    private GearDesign() {}

    public static final Map<String, Integer> COLORS = new LinkedHashMap<String, Integer>();
    public static final String[] DESIGN_IDS = { "dark", "light", "classic", "porcelain", "ivory", "champagne", "pearl",
        "ice", "mint", "rose", "sandstone", "royal_blue", "burgundy", "emerald", "copper", "terracotta", "lapis",
        "amethyst", "petrol", "jade", "black_white", "graphite", "titanium", "sky", "peach", "lavender", "signal_red" };

    static {
        COLORS.put("dark", 3883600);
        COLORS.put("light", 14673390);
        COLORS.put("classic", 4014672);
        String[] names = { "porcelain", "ivory", "champagne", "pearl", "ice", "mint", "rose", "sandstone", "royal_blue",
            "burgundy", "emerald", "copper", "terracotta", "lapis", "amethyst", "petrol", "jade", "black_white",
            "graphite", "titanium", "sky", "peach", "lavender", "signal_red" };
        int[] values = { 15330543, 15129798, 14469798, 14999786, 13427950, 13888480, 15521490, 14204818, 5996495,
            10504015, 4168308, 13206610, 13203546, 4087464, 9399488, 4098707, 9423272, 15921904, 12896978, 13419704,
            11128302, 15780264, 13155814, 16052719 };
        for (int i = 0; i < names.length; i++) {
            COLORS.put(names[i], values[i]);
        }
        COLORS.put("signal_red", 12855850);
        COLORS.put("black_white", 2763310);
    }

    public static boolean paintable(ItemStack stack) {
        return StellarGear.isGear(stack);
    }

    public static String design(ItemStack stack) {
        if (stack == null) {
            return null;
        }
        NBTTagCompound tag = StellarGear.tag(stack, false);
        if (tag == null || !tag.hasKey(StellarGear.TAG_DESIGN, 8)) {
            return null;
        }
        String id = tag.getString(StellarGear.TAG_DESIGN);
        return COLORS.containsKey(id) ? id : null;
    }

    public static int color(ItemStack stack) {
        String id = design(stack);
        return id == null ? -1 : COLORS.get(id);
    }

    public static boolean apply(ItemStack stack, String design) {
        if (!paintable(stack)) {
            return false;
        }
        if (design != null && !COLORS.containsKey(design)) {
            return false;
        }
        String current = design(stack);
        if (current == null ? design == null : current.equals(design)) {
            return false;
        }
        NBTTagCompound tag = StellarGear.tag(stack, true);
        if (design == null) {
            tag.removeTag(StellarGear.TAG_DESIGN);
        } else {
            tag.setString(StellarGear.TAG_DESIGN, design);
        }
        return true;
    }

    /** Texture suffix: "" for the default design, "_design" for a painted one. */
    public static String textureSuffix(ItemStack stack) {
        return design(stack) == null ? "" : "_design";
    }
}
