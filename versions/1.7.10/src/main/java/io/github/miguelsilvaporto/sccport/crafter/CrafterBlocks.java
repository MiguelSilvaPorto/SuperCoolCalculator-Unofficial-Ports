package io.github.miguelsilvaporto.sccport.crafter;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** The 20 crafter blocks (6 calculation, 6 big, 6 huge, lattice and spire). */
public final class CrafterBlocks {

    public static final Map<SccTier, BlockCalculationCrafter> CALCULATION = new EnumMap<SccTier, BlockCalculationCrafter>(
        SccTier.class);
    public static final Map<SccTier, BlockGreatCrafter> BIG = new EnumMap<SccTier, BlockGreatCrafter>(SccTier.class);
    public static final Map<SccTier, BlockGreatCrafter> HUGE = new EnumMap<SccTier, BlockGreatCrafter>(SccTier.class);
    public static BlockCrafterLattice LATTICE;
    public static BlockCrafterSpire SPIRE;

    private static boolean registered;

    private CrafterBlocks() {}

    /** 6 + 6 + 6 + 2 = 20 blocks. */
    public static int count() {
        return 20;
    }

    public static synchronized void registerAll() {
        if (registered) {
            return;
        }
        registered = true;
        for (SccTier tier : SccTier.values()) {
            if (CALCULATION.containsKey(tier)) {
                continue;
            }
            BlockCalculationCrafter calc = new BlockCalculationCrafter(tier);
            CALCULATION.put(tier, calc);
            GameRegistry.registerBlock(calc, ItemCrafterBlock.class, CrafterNames.calculation(tier));

            BlockGreatCrafter big = new BlockGreatCrafter(tier, BlockGreatCrafter.BIG_SIZE);
            BIG.put(tier, big);
            GameRegistry.registerBlock(big, ItemCrafterBlock.class, CrafterNames.big(tier));

            BlockGreatCrafter huge = new BlockGreatCrafter(tier, BlockGreatCrafter.HUGE_SIZE);
            HUGE.put(tier, huge);
            GameRegistry.registerBlock(huge, ItemCrafterBlock.class, CrafterNames.huge(tier));
        }
        if (LATTICE == null) {
            LATTICE = new BlockCrafterLattice();
            GameRegistry.registerBlock(LATTICE, ItemCrafterBlock.class, "crafter_lattice");
        }
        if (SPIRE == null) {
            SPIRE = new BlockCrafterSpire();
            GameRegistry.registerBlock(SPIRE, ItemCrafterBlock.class, "crafter_spire");
        }
        GameRegistry.registerTileEntity(TileEntityCalculationCrafter.class, CrafterMod.MODID + ":calculation_crafter");
        GameRegistry.registerTileEntity(TileEntityGreatCrafter.class, CrafterMod.MODID + ":great_crafter");
        io.github.miguelsilvaporto.sccport.forge.ForgeRecipes.resetForgeCache();
    }

    public static List<BlockCalculationCrafter> cores() {
        List<BlockCalculationCrafter> list = new ArrayList<BlockCalculationCrafter>();
        list.addAll(CALCULATION.values());
        list.addAll(BIG.values());
        list.addAll(HUGE.values());
        return list;
    }

    public static boolean isCrafterCore(net.minecraft.block.Block block) {
        return block instanceof BlockCalculationCrafter;
    }
}
