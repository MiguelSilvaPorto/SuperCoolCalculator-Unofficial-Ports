/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Starlight Lamp block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * cosmos/Cosmos.java (STARLIGHT_LAMPS) and x/assets/scc/models/block/starlight_lamp_*.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.deco;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Full-cube pulsing light block: light level 15, glass sound, hardness and resistance 0.6. */
public class BlockStarlightLamp extends Block {

    private final SccTier tier;

    public BlockStarlightLamp(SccTier tier) {
        super(Material.glass);
        if (tier == null) {
            throw new IllegalArgumentException("tier");
        }
        this.tier = tier;
        setHardness(0.6F);
        setResistance(1.0F); // 1.7.10 explosion resistance 0.6
        setStepSound(soundTypeGlass);
        setLightLevel(1.0F);
        setLightOpacity(255);
        setBlockName(Starlight.lampName(tier));
        setBlockTextureName(SccPort.MODID + ":" + Starlight.lampName(tier));
    }

    public SccTier tier() {
        return tier;
    }
}
