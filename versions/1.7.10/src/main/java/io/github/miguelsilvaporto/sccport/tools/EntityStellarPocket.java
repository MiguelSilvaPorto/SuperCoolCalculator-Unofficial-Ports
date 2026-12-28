/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Fire resistance and spilling of the Stellar Pocket, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/StellarPocketItem.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

/** A dropped pocket: fire and lava do not hurt it, and when something else destroys it the content falls out. */
public class EntityStellarPocket extends EntityItem {

    public EntityStellarPocket(World world) {
        super(world);
        isImmuneToFire = true;
    }

    EntityStellarPocket(World world, Entity dropped, ItemStack stack) {
        super(world, dropped.posX, dropped.posY, dropped.posZ, stack);
        isImmuneToFire = true;
        motionX = dropped.motionX;
        motionY = dropped.motionY;
        motionZ = dropped.motionZ;
        if (dropped instanceof EntityItem) {
            EntityItem item = (EntityItem) dropped;
            delayBeforeCanPickup = item.delayBeforeCanPickup;
            age = item.age;
            func_145799_b(item.func_145800_j());
            func_145797_a(item.func_145798_i());
        }
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (source.isFireDamage()) {
            return false;
        }
        boolean gone = isDead;
        boolean hurt = super.attackEntityFrom(source, amount);
        if (!gone && isDead && worldObj != null && !worldObj.isRemote) {
            for (ItemStack stack : StellarPocket.contents(getEntityItem())) {
                if (stack != null) {
                    worldObj.spawnEntityInWorld(new EntityItem(worldObj, posX, posY, posZ, stack));
                }
            }
        }
        return hurt;
    }
}
