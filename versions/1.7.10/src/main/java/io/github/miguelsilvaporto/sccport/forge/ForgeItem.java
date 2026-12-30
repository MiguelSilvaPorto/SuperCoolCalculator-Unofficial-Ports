package io.github.miguelsilvaporto.sccport.forge;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;

/**
 * Generic Star Forge material item with a fixed rarity and optional one-line tooltip.
 * Rarities, stack sizes and texture names follow Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code SccRegistry.java:351-367,902-958}, {@code Cosmos.java} and {@code StellarGear.java:135-137}.
 */
public class ForgeItem extends Item {

    private final String id;
    private final EnumRarity rarity;
    private final String tooltipKey;
    private final boolean glowing;

    public ForgeItem(String id, int maxStackSize, EnumRarity rarity, String tooltipKey, boolean glowing) {
        this.id = id;
        this.rarity = rarity == null ? EnumRarity.common : rarity;
        this.tooltipKey = tooltipKey;
        this.glowing = glowing;
        setUnlocalizedName(id);
        setTextureName(SccPort.MODID + ":" + id);
        setMaxStackSize(maxStackSize);
    }

    public String id() {
        return id;
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return rarity;
    }

    @Override
    public boolean hasEffect(ItemStack stack) {
        return glowing;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> tooltip, boolean advanced) {
        if (tooltipKey != null) {
            TooltipLines.add(tooltip, EnumChatFormatting.GRAY + ForgeText.tr(tooltipKey, tooltipKey));
        }
    }
}
