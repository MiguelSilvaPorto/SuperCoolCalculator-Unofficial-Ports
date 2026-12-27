package io.github.miguelsilvaporto.sccport.gear;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Client icon tables for the six gear tiers (default and painted design). */
@SideOnly(Side.CLIENT)
public final class GearIcons {

    private GearIcons() {}

    public static IIcon[] register(IIconRegister register, String name) {
        IIcon[] icons = new IIcon[StellarGear.MAX_TIER + 1];
        for (int tier = 0; tier <= StellarGear.MAX_TIER; tier++) {
            icons[tier] = register.registerIcon(StellarGear.MODID + ":" + name + "_" + StellarGear.tierId(tier));
        }
        return icons;
    }

    public static IIcon[] registerDesign(IIconRegister register, String name) {
        IIcon[] icons = new IIcon[StellarGear.MAX_TIER + 1];
        for (int tier = 0; tier <= StellarGear.MAX_TIER; tier++) {
            icons[tier] = register.registerIcon(StellarGear.MODID + ":design/" + name + "_" + StellarGear.tierId(tier));
        }
        return icons;
    }

    public static IIcon pick(IIcon[] normal, IIcon[] design, ItemStack stack) {
        int tier = StellarGear.tier(stack);
        if (design != null && GearDesign.design(stack) != null && design[tier] != null) {
            return design[tier];
        }
        return normal == null ? null : normal[tier];
    }
}
