/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Registration of the fifteen starlight blocks adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), cosmos/Cosmos.java (STARLIGHT_LAMPS, STARLIGHT_GLASS, STARLIGHT_PATHS).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.deco;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;

import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** The five lamps, glasses and path slabs (plus the hidden double path blocks of 1.7.10). */
public final class DecoBlocks {

    private static final Map<SccTier, BlockStarlightLamp> LAMPS = new EnumMap<SccTier, BlockStarlightLamp>(
        SccTier.class);
    private static final Map<SccTier, BlockStarlightGlass> GLASS = new EnumMap<SccTier, BlockStarlightGlass>(
        SccTier.class);
    private static final Map<SccTier, BlockStarlightPath> PATHS = new EnumMap<SccTier, BlockStarlightPath>(
        SccTier.class);
    private static final Map<SccTier, BlockStarlightPath> PATH_DOUBLES = new EnumMap<SccTier, BlockStarlightPath>(
        SccTier.class);

    static {
        for (SccTier tier : Starlight.TIERS) {
            LAMPS.put(tier, new BlockStarlightLamp(tier));
            GLASS.put(tier, new BlockStarlightGlass(tier));
            PATHS.put(tier, new BlockStarlightPath(tier, false));
            PATH_DOUBLES.put(tier, new BlockStarlightPath(tier, true));
        }
    }

    private static boolean registered;

    private DecoBlocks() {}

    public static BlockStarlightLamp lamp(SccTier tier) {
        return LAMPS.get(tier);
    }

    public static BlockStarlightGlass glass(SccTier tier) {
        return GLASS.get(tier);
    }

    public static BlockStarlightPath path(SccTier tier) {
        return PATHS.get(tier);
    }

    public static BlockStarlightPath pathDouble(SccTier tier) {
        return PATH_DOUBLES.get(tier);
    }

    public static Map<SccTier, BlockStarlightLamp> lamps() {
        return LAMPS;
    }

    public static Map<SccTier, BlockStarlightGlass> glasses() {
        return GLASS;
    }

    public static Map<SccTier, BlockStarlightPath> paths() {
        return PATHS;
    }

    public static Block blockFor(SccTier tier, String family) {
        if ("lamp".equals(family)) {
            return lamp(tier);
        }
        if ("glass".equals(family)) {
            return glass(tier);
        }
        if ("path".equals(family)) {
            return path(tier);
        }
        return null;
    }

    public static synchronized void register(CreativeTabs tab) {
        if (registered) {
            return;
        }
        registered = true;
        for (SccTier tier : Starlight.TIERS) {
            BlockStarlightLamp lamp = lamp(tier);
            BlockStarlightGlass glass = glass(tier);
            BlockStarlightPath path = path(tier);
            BlockStarlightPath doublePath = pathDouble(tier);
            lamp.setCreativeTab(tab);
            glass.setCreativeTab(tab);
            path.setCreativeTab(tab);
            GameRegistry.registerBlock(lamp, ItemStarlightBlock.class, Starlight.lampName(tier));
            GameRegistry.registerBlock(glass, ItemStarlightBlock.class, Starlight.glassName(tier));
            GameRegistry.registerBlock(path, ItemStarlightPath.class, Starlight.pathName(tier));
            GameRegistry.registerBlock(doublePath, null, Starlight.pathName(tier) + "_double");
        }
    }
}
