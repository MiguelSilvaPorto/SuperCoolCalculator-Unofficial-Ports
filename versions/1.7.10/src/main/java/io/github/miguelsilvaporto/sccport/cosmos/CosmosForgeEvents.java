/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Forge-bus listeners of the cosmos package: orbit shield/magic/glow damage and light spawn gate.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;

import cpw.mods.fml.common.eventhandler.Event.Result;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Server side combat hooks of the satellite effects. */
public final class CosmosForgeEvents {

    public CosmosForgeEvents() {}

    @SubscribeEvent
    public void onAttack(LivingAttackEvent event) {
        if (event == null || event.isCanceled()
            || !(event.entityLiving instanceof EntityPlayer)
            || event.source == null) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.entityLiving;
        if (player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        Entity source = event.source.getSourceOfDamage();
        if (source == null) {
            source = event.source.getEntity();
        }
        if (!(source instanceof EntityArrow || source instanceof EntityThrowable || source instanceof EntityFireball)) {
            return;
        }
        if (OrbitTicker.tryShield(player, source)) {
            if (source instanceof EntityArrow) {
                source.setDead();
            }
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onHurt(LivingHurtEvent event) {
        if (event == null || event.isCanceled() || event.entityLiving == null || event.source == null) {
            return;
        }
        if (event.entityLiving instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) event.entityLiving;
            if (player.worldObj != null && !player.worldObj.isRemote && OrbitTicker.isMagic(event.source)) {
                double resist = OrbitTicker.tryMagicResist(player);
                if (resist > 0.0D) {
                    event.ammount = (float) (event.ammount * (1.0D - resist));
                }
            }
        }
        Entity attacker = event.source.getEntity();
        if (attacker instanceof EntityPlayer && !attacker.worldObj.isRemote) {
            float bonus = OrbitTicker.lightDamageBonus((EntityPlayer) attacker, event.entityLiving);
            if (bonus > 0.0F) {
                event.ammount *= 1.0F + bonus;
            }
        }
    }

    @SubscribeEvent
    public void onCheckSpawn(LivingSpawnEvent.CheckSpawn event) {
        if (event == null || event.entityLiving == null || event.world == null || event.world.isRemote) {
            return;
        }
        if (event.entityLiving instanceof net.minecraft.entity.monster.IMob
            || event.entityLiving instanceof net.minecraft.entity.boss.EntityDragon
            || event.entityLiving instanceof net.minecraft.entity.boss.EntityWither) {
            if (OrbitTicker.blocksSpawn(event.world, event.x, event.y, event.z)) {
                event.setResult(Result.DENY);
            }
        }
    }
}
