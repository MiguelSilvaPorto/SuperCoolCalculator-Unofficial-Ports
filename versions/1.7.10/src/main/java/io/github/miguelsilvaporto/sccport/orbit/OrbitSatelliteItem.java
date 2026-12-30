/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Orbit satellite items,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/OrbitSatelliteItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

public class OrbitSatelliteItem extends Item {

    private final OrbitRole role;

    public OrbitSatelliteItem(OrbitRole role) {
        this.role = role;
        setUnlocalizedName("orbit_satellite_" + role.id);
        setTextureName(OrbitMod.MODID + ":orbit_satellite_" + role.id);
        setMaxStackSize(16);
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
        if (lines == null) {
            return;
        }
        String description = OrbitText.tr("scc.orbit.role." + role.id + ".desc");
        OrbitText.add(lines, OrbitText.chatColor(role.color), description);
        OrbitText.add(lines, EnumChatFormatting.DARK_GRAY, OrbitText.tr("scc.orbit.satellite.tip"));
    }
}
