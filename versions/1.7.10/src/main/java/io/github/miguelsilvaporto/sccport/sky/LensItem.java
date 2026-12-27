/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files de/scc/calculator/star/LensItem.java and data/scc/scc_balance/lens/*.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Harvester lens. The tier decides how many objects are reached, speed, FE/t and photons/t. */
public class LensItem extends Item {

    private final SccTier tier;

    public LensItem(SccTier tier) {
        this.tier = tier == null ? SccTier.BASIC : tier;
        setUnlocalizedName("lens_" + this.tier.id());
        setTextureName(SccPort.MODID + ":lens_" + this.tier.id());
        setMaxStackSize(1);
    }

    public SccTier tier() {
        return tier;
    }

    public int objects() {
        return LensStats.objects(tier);
    }

    public double speed() {
        return LensStats.speed(tier);
    }

    public int energyPerTick() {
        return LensStats.energyPerTick(tier);
    }

    public long energyPerTickScaled() {
        if (!SkyConfig.power()) {
            return 0L;
        }
        return (long) energyPerTick() * SkyConfig.harvestEnergy() / 100L;
    }

    public int photonPerTick() {
        return LensStats.photonPerTick(tier);
    }

    public boolean reaches(SkyObject object) {
        return object != null && object.ordinal() < objects();
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return tier == SccTier.SINGULARITY ? EnumRarity.epic : EnumRarity.common;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        TooltipLines.add(
            tooltip,
            EnumChatFormatting.GRAY
                + SkyText.trf("scc.lens.objects", "Reaches %s of the five sky objects:", objects()));
        for (SkyObject object : SkyObject.values()) {
            boolean reached = reaches(object);
            TooltipLines.add(
                tooltip,
                (reached ? EnumChatFormatting.AQUA + "  + " : EnumChatFormatting.DARK_GRAY + "  - ")
                    + SkyText.tr(object.nameKey(), object.id()));
        }
        if (speed() > 1.0D) {
            TooltipLines.add(
                tooltip,
                EnumChatFormatting.GOLD
                    + SkyText.trf("scc.lens.speed", "Harvests %sx as fast", LensStats.speedText(speed())));
        }
        TooltipLines.add(
            tooltip,
            EnumChatFormatting.RED + SkyText.trf(
                "scc.lens.energy",
                "Uses %s FE/t while harvesting",
                String.format(java.util.Locale.ROOT, "%,d", energyPerTick())));
        TooltipLines.add(
            tooltip,
            EnumChatFormatting.YELLOW + SkyText.trf(
                "scc.lens.photons",
                "Makes %s FE/t in photon mode",
                String.format(java.util.Locale.ROOT, "%,d", photonPerTick())));
    }
}
