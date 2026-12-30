/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Common part of the gadgets with a charge,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/StarGadgets.java and gear/GearEnergy.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import java.util.List;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import cofh.api.energy.IEnergyContainerItem;
import cpw.mods.fml.common.Optional;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.gear.GearEnergy;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

/** 250k FE like basic Stellar Gear; every RF charger can fill it. */
@Optional.Interface(iface = "cofh.api.energy.IEnergyContainerItem", modid = "CoFHAPI|energy", striprefs = true)
public class GadgetItem extends Item implements PoweredGadget, IEnergyContainerItem {

    private final String id;

    GadgetItem(String id) {
        this.id = id;
        setUnlocalizedName(id);
        setTextureName(GravityMod.MODID + ":" + id);
        setMaxStackSize(1);
        setFull3D();
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.rare;
    }

    @Override
    public boolean showDurabilityBar(ItemStack stack) {
        return true;
    }

    @Override
    public double getDurabilityForDisplay(ItemStack stack) {
        return 1.0D - (double) StellarGear.energy(stack) / StellarGear.capacity(stack);
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        Gadgets.energyLine(stack, lines);
        Gadgets.tipLines(id, lines);
    }

    /** Empty and full, as the original shows both. */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    @SideOnly(Side.CLIENT)
    @Override
    public void getSubItems(Item item, CreativeTabs tab, List list) {
        list.add(new ItemStack(item));
        ItemStack full = new ItemStack(item);
        StellarGear.setEnergy(full, StellarGear.capacity(full));
        list.add(full);
    }

    @Override
    public int receiveEnergy(ItemStack stack, int amount, boolean simulate) {
        return GearEnergy.receiveEnergy(stack, amount, simulate);
    }

    @Override
    public int extractEnergy(ItemStack stack, int amount, boolean simulate) {
        return 0;
    }

    @Override
    public int getEnergyStored(ItemStack stack) {
        return StellarGear.energy(stack);
    }

    @Override
    public int getMaxEnergyStored(ItemStack stack) {
        return StellarGear.capacity(stack);
    }
}
