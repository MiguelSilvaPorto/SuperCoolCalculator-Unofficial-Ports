/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Gravity Grenade item,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/GravityGrenadeItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;

public class GravityGrenadeItem extends Item {

    public GravityGrenadeItem() {
        setUnlocalizedName("gravity_grenade");
        setTextureName(GravityMod.MODID + ":gravity_grenade");
        setMaxStackSize(16);
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.uncommon;
    }

    /** Only the server counts: with its cooldown the client would take away a grenade that was never thrown. */
    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world.isRemote) {
            player.swingItem();
            return stack;
        }
        if (stack.stackSize <= 0 || Gadgets.cooling(player, this)
            || !world.spawnEntityInWorld(new GravityGrenadeEntity(world, player))) {
            return stack;
        }
        ServerSounds
            .playAt(world, player.posX, player.boundingBox.minY, player.posZ, SccSoundEvents.VANILLA_BOW, 0.5F, 0.6F);
        Gadgets.cool(player, this, Gadgets.CD_GRENADE);
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
            PlayerItems.changed(player);
        }
        return stack;
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        Gadgets.tipLines("gravity_grenade", lines);
    }
}
