package io.github.miguelsilvaporto.sccport.forge;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Star Core item adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code gear/StarCoreItem.java}. Singularity is foil; the tooltip names the tier step and every
 * effect unlocked at that tier.
 */
public class StarCoreItem extends ForgeItem {

    private final SccTier tier;

    public StarCoreItem(SccTier tier) {
        super(
            "star_core_" + tier.id(),
            16,
            tier == SccTier.SINGULARITY ? EnumRarity.epic
                : (tier == SccTier.NEUTRON_STAR ? EnumRarity.rare : EnumRarity.uncommon),
            null,
            tier == SccTier.SINGULARITY);
        this.tier = tier;
    }

    public SccTier tier() {
        return tier;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> tooltip, boolean advanced) {
        int index = tier.ordinal();
        TooltipLines.add(
            tooltip,
            EnumChatFormatting.GRAY + ForgeText.trf(
                "scc.gear.core.tip",
                "Star Anvil: %s \u2192 %s",
                StellarGear.tierName(index - 1),
                StellarGear.tierName(index)));
        for (GearEffect effect : GearEffect.values()) {
            if (effect.tier == index) {
                TooltipLines.add(
                    tooltip,
                    EnumChatFormatting.DARK_GRAY + " \u25c6 "
                        + ForgeText.tr("scc.gear.core." + effect.kind.key(), effect.kind.key())
                        + ": "
                        + effect.title());
            }
        }
    }
}
