/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Swatch colours and design list adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/DesignBrushScreen.java and client/SccDesigns.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Pure design swatch table (base, edge) and list used by the brush screen and item tint. */
public final class BrushDesigns {

    public static final int STANDARD_BASE = 12107464;
    public static final int STANDARD_EDGE = 3818064;
    public static final int DARK_BASE = 2239032;
    public static final int DARK_EDGE = 790293;
    public static final int LIGHT_BASE = 12898011;
    public static final int LIGHT_EDGE = 5200491;
    public static final int FALLBACK_BASE = 8421504;
    public static final int FALLBACK_EDGE = 2105376;

    private static final Map<String, int[]> SWATCHES = new LinkedHashMap<String, int[]>();
    private static final List<String> ENTRIES;

    static {
        SWATCHES.put("dark", new int[] { DARK_BASE, DARK_EDGE });
        SWATCHES.put("light", new int[] { LIGHT_BASE, LIGHT_EDGE });
        SWATCHES.put("classic", new int[] { 2436665, 461582 });
        SWATCHES.put("porcelain", new int[] { 15330543, 1844016 });
        SWATCHES.put("ivory", new int[] { 15129798, 4864034 });
        SWATCHES.put("champagne", new int[] { 14469798, 4863256 });
        SWATCHES.put("pearl", new int[] { 14999786, 3814482 });
        SWATCHES.put("ice", new int[] { 13427950, 1523538 });
        SWATCHES.put("mint", new int[] { 13888480, 2050620 });
        SWATCHES.put("rose", new int[] { 15521490, 5910316 });
        SWATCHES.put("sandstone", new int[] { 14204818, 5914656 });
        SWATCHES.put("royal_blue", new int[] { 5996495, 1320274 });
        SWATCHES.put("burgundy", new int[] { 10504015, 3804950 });
        SWATCHES.put("emerald", new int[] { 4168308, 996134 });
        SWATCHES.put("copper", new int[] { 13206610, 4858896 });
        SWATCHES.put("terracotta", new int[] { 13203546, 5055510 });
        SWATCHES.put("lapis", new int[] { 4087464, 990533 });
        SWATCHES.put("amethyst", new int[] { 9399488, 2890314 });
        SWATCHES.put("petrol", new int[] { 4098707, 930102 });
        SWATCHES.put("jade", new int[] { 9423272, 1919541 });
        SWATCHES.put("black_white", new int[] { 15921904, 855312 });
        SWATCHES.put("graphite", new int[] { 12896978, 4475991 });
        SWATCHES.put("titanium", new int[] { 13419704, 6445646 });
        SWATCHES.put("sky", new int[] { 11128302, 1785187 });
        SWATCHES.put("peach", new int[] { 15780264, 6173720 });
        SWATCHES.put("lavender", new int[] { 13155814, 3813212 });
        SWATCHES.put("signal_red", new int[] { 16052719, 8000532 });
        List<String> list = new ArrayList<String>(SWATCHES.size() + 1);
        list.add("");
        list.addAll(SWATCHES.keySet());
        ENTRIES = Collections.unmodifiableList(list);
    }

    private BrushDesigns() {}

    public static List<String> entries() {
        return ENTRIES;
    }

    /** Base and edge colours of a design (standard null/empty is the first entry). */
    public static int[] swatch(String design) {
        if (design == null || design.isEmpty()) {
            return new int[] { STANDARD_BASE, STANDARD_EDGE };
        }
        int[] value = SWATCHES.get(design);
        return value == null ? new int[] { FALLBACK_BASE, FALLBACK_EDGE } : new int[] { value[0], value[1] };
    }

    /** Base colour used to tint the brush bristles (standard uses STANDARD_BASE). */
    public static int color(String design) {
        return swatch(design)[0];
    }

    public static boolean known(String design) {
        return design == null || design.isEmpty() || SWATCHES.containsKey(design);
    }
}
