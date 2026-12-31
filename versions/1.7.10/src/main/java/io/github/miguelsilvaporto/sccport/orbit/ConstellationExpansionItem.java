/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Constellation Expansion items,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/ConstellationExpansionItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

public class ConstellationExpansionItem extends Item {

    private final int slots;

    public ConstellationExpansionItem(int slots, boolean rare) {
        this.slots = slots;
        setUnlocalizedName(slots >= 6 ? "constellation_expansion_ii" : "constellation_expansion_i");
        setTextureName(
            OrbitMod.MODID + ":" + (slots >= 6 ? "constellation_expansion_ii" : "constellation_expansion_i"));
        setMaxStackSize(16);
    }

    public int slots() {
        return slots;
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return slots >= 6 ? EnumRarity.rare : EnumRarity.uncommon;
    }

    @Override
    public boolean hasEffect(ItemStack stack) {
        return slots >= 6;
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        if (lines == null) {
            return;
        }
        OrbitText
            .add(lines, EnumChatFormatting.GRAY, OrbitText.tr("scc.pedestal.expansion.tip", Integer.valueOf(slots)));
        OrbitText.add(
            lines,
            EnumChatFormatting.DARK_GRAY,
            OrbitText.tr(slots > 5 ? "scc.pedestal.expansion.tip_ii" : "scc.pedestal.expansion.tip_i"));
    }
}
