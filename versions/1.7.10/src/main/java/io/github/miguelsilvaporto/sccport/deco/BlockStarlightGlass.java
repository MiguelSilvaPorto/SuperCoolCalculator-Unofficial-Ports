/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Starlight Glass block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * cosmos/Cosmos.java (STARLIGHT_GLASS) and x/assets/scc/models/block/starlight_glass_*.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.deco;

import net.minecraft.block.BlockBreakable;
import net.minecraft.block.material.Material;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Transparent glowing glass: light level 15, no occlusion, translucent render pass, 0.4 strength. */
public class BlockStarlightGlass extends BlockBreakable {

    private final SccTier tier;

    public BlockStarlightGlass(SccTier tier) {
        super(SccPort.MODID + ":" + Starlight.glassName(tier), Material.glass, false);
        if (tier == null) {
            throw new IllegalArgumentException("tier");
        }
        this.tier = tier;
        setHardness(0.4F);
        setResistance(0.6666667F); // 1.7.10 explosion resistance 0.4
        setStepSound(soundTypeGlass);
        setLightLevel(1.0F);
        setLightOpacity(0);
        setBlockName(Starlight.glassName(tier));
        setBlockTextureName(SccPort.MODID + ":" + Starlight.glassName(tier));
    }

    public SccTier tier() {
        return tier;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getRenderBlockPass() {
        return 1;
    }

    @Override
    protected boolean canSilkHarvest() {
        return true;
    }
}
