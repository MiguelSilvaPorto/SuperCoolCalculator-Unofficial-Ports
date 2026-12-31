/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Gravity Gauntlet item,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/GravityGauntletItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;

public class GravityGauntletItem extends GadgetItem {

    public GravityGauntletItem() {
        super("gravity_gauntlet");
    }

    /** Runs after a click on a creature, on a block without a use of its own and into the air. */
    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world.isRemote) {
            player.swingItem();
        } else {
            Gauntlet.use(player, stack);
            PlayerItems.changed(player);
        }
        return stack;
    }
}
