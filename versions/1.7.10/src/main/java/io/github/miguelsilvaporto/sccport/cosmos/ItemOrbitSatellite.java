/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Orbit satellite item adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/OrbitSatelliteItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

/** One satellite type per OrbitRole; stack size 16, uncommon. */
public class ItemOrbitSatellite extends Item {

    private final OrbitRole role;

    public ItemOrbitSatellite(OrbitRole role) {
        this.role = role;
        setMaxStackSize(16);
        setUnlocalizedName("orbit_satellite_" + role.id());
        setTextureName(CosmosMod.MODID + ":orbit_satellite_" + role.id());
    }

    public OrbitRole role() {
        return role;
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.uncommon;
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        lines.add(EnumChatFormatting.GRAY + CosmosText.tr(role.descKey(), CosmosText.tr(role.titleKey(), role.id())));
        lines.add(EnumChatFormatting.DARK_GRAY + CosmosText.tr("scc.orbit.satellite.tip", ""));
    }
}
