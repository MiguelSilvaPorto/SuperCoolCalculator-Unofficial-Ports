/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Little Star item,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/LittleStarItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Facing;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

public class LittleStarItem extends Item {

    public LittleStarItem() {
        setUnlocalizedName("little_star");
        setTextureName(GravityMod.MODID + ":little_star");
        setMaxStackSize(1);
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.rare;
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (world.isRemote) {
            return true;
        }
        double sx = x + Facing.offsetsXForSide[side] + 0.5D;
        double sy = y + Facing.offsetsYForSide[side] + 0.6D;
        double sz = z + Facing.offsetsZForSide[side] + 0.5D;
        LittleStarEntity star = new LittleStarEntity(world);
        star.setLocationAndAngles(sx, sy, sz, player.rotationYaw, 0.0F);
        star.setOwner(
            player.getUniqueID()
                .toString());
        if (stack.hasDisplayName()) {
            star.setCustomNameTag(stack.getDisplayName());
        }
        if (!world.spawnEntityInWorld(star)) {
            return false;
        }
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
            PlayerItems.changed(player);
        }
        ServerSounds.playAt(world, sx, sy, sz, SccSoundEvents.AMETHYST_RESONATE, 1.0F, 1.5F);
        Sparks.burst(world, SparkKind.END_ROD, sx, sy, sz, 12, 0.2D, 0.2D, 0.2D, 0.04D);
        return true;
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        Gadgets.tipLines("little_star", lines);
    }
}
