package io.github.miguelsilvaporto.sccport.gear;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * Exo armour runtime adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * ExoEvents.java: star hull, plasma shield, core heat, gravity boots, night
 * vision, solar skin. Flight, wings and event horizon are study-only in this port.
 */
public class ExoEvents {

    public static final int FE_NIGHT_VISION = 20;
    public static final int NV_DURATION = 400;
    private static final Map<UUID, Integer> SHIELD_TIMER = new HashMap<UUID, Integer>();

    public static ItemStack worn(EntityPlayer player, GearEffect.Kind kind) {
        if (player == null || kind == null || !kind.exo()) {
            return null;
        }
        int index;
        switch (kind) {
            case EXO_HELMET:
                index = 3;
                break;
            case EXO_CHEST:
                index = 2;
                break;
            case EXO_LEGS:
                index = 1;
                break;
            case EXO_BOOTS:
                index = 0;
                break;
            default:
                return null;
        }
        ItemStack stack = player.inventory.armorInventory[index];
        if (stack != null && stack.getItem() instanceof StellarExoItem
            && ((StellarExoItem) stack.getItem()).kind() == kind) {
            return stack;
        }
        return null;
    }

    public static ItemStack wornActive(EntityPlayer player, GearEffect effect, int minEnergy) {
        if (effect == null || !effect.kind.exo()) {
            return null;
        }
        ItemStack stack = worn(player, effect.kind);
        if (stack != null && StellarGear.active(stack, effect) && StellarGear.energy(stack) >= Math.max(1, minEnergy)) {
            return stack;
        }
        return null;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onHurt(LivingHurtEvent event) {
        if (!(event.entityLiving instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.entityLiving;
        if (player.worldObj.isRemote || event.source == null) {
            return;
        }
        DamageSource source = event.source;
        ItemStack chest = worn(player, GearEffect.Kind.EXO_CHEST);
        if (chest != null && StellarGear.active(chest, GearEffect.PLASMA_SHIELD)
            && StellarGear.shield(chest) > 0
            && event.ammount > 0.0F
            && GearProtection.shieldable(source)
            && player.hurtResistantTime <= 10
            && !player.capabilities.disableDamage) {
            StellarGear.setShield(chest, StellarGear.shield(chest) - 1);
            SHIELD_TIMER.remove(player.getUniqueID());
            player.hurtResistantTime = 20;
            event.setCanceled(true);
            flash(player);
            return;
        }
        boolean unblockable = source.isUnblockable() || source == DamageSource.outOfWorld || source.canHarmInCreative();
        if (!unblockable && event.ammount > 0.0F) {
            GearProtection.HullResult plan = GearProtection
                .planHull(event.ammount, player.inventory.armorInventory, true, player.capabilities.isCreativeMode);
            if (!plan.fullyBlocked && plan.absorbed > 0.0F) {
                float absorbed = 0.0F;
                for (int i = 0; i < 4; i++) {
                    if (!plan.used[i]) {
                        continue;
                    }
                    ItemStack piece = player.inventory.armorInventory[i];
                    if (piece != null && StellarGear.use(piece, plan.rawCost[i], player)) {
                        absorbed += plan.pieceAbsorbed[i];
                    }
                }
                absorbed = Math.min(event.ammount, Math.max(0.0F, absorbed));
                float remaining = event.ammount - absorbed;
                if (remaining <= GearProtection.CANCEL_THRESHOLD) {
                    if (absorbed > 0.0F) {
                        event.setCanceled(true);
                    }
                    return;
                }
                if (absorbed > 0.0F) {
                    event.ammount = remaining;
                }
            } else if (plan.fullyBlocked) {
                for (int i = 0; i < 4; i++) {
                    if (plan.used[i]) {
                        ItemStack piece = player.inventory.armorInventory[i];
                        if (piece != null) {
                            StellarGear.use(piece, plan.rawCost[i], player);
                        }
                    }
                }
                event.setCanceled(true);
                return;
            }
        }
        ItemStack legs = worn(player, GearEffect.Kind.EXO_LEGS);
        if (legs != null && StellarGear.active(legs, GearEffect.CORE_HEAT)
            && StellarGear.energy(legs) > 0
            && source.isFireDamage()) {
            event.ammount *= StellarGear.HEAT_FIRE_FACTOR;
            StellarGear.use(legs, StellarGear.FE_HEAT, player);
        }
    }

    private static void flash(EntityPlayer player) {
        if (player instanceof EntityPlayerMP && player.worldObj instanceof WorldServer) {
            WorldServer world = (WorldServer) player.worldObj;
            for (int i = 0; i < 20; i++) {
                double angle = world.rand.nextDouble() * Math.PI * 2.0D;
                double radius = 0.4D + world.rand.nextDouble() * 0.5D;
                world.spawnParticle(
                    "portal",
                    player.posX + Math.cos(angle) * radius,
                    player.posY + player.getEyeHeight() * 0.7D + world.rand.nextDouble() * 0.4D,
                    player.posZ + Math.sin(angle) * radius,
                    0.0D,
                    0.0D,
                    0.0D);
            }
            world.playSoundEffect(player.posX, player.posY, player.posZ, "random.break", 0.8F, 1.4F);
        }
    }

    @SubscribeEvent
    public void onFall(LivingFallEvent event) {
        if (!(event.entityLiving instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.entityLiving;
        if (player.worldObj.isRemote || event.distance <= 3.0F) {
            return;
        }
        ItemStack boots = worn(player, GearEffect.Kind.EXO_BOOTS);
        if (boots != null && StellarGear.active(boots, GearEffect.GRAVITY_BOOTS) && StellarGear.energy(boots) >= 100) {
            StellarGear.use(boots, StellarGear.FE_FALL, player);
            event.setCanceled(true);
            if (player.worldObj instanceof WorldServer) {
                WorldServer world = (WorldServer) player.worldObj;
                for (int i = 0; i < 12; i++) {
                    world.spawnParticle(
                        "portal",
                        player.posX + (world.rand.nextDouble() - 0.5D) * 0.8D,
                        player.posY + 0.1D,
                        player.posZ + (world.rand.nextDouble() - 0.5D) * 0.8D,
                        0.0D,
                        0.0D,
                        0.0D);
                }
            }
        }
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayer player = event.player;
        if (player.worldObj.isRemote || !player.isEntityAlive()) {
            return;
        }
        if (player.ticksExisted % 20 == 0) {
            nightVision(player);
            solar(player);
        }
        shieldRecharge(player);
    }

    static void nightVision(EntityPlayer player) {
        ItemStack helmet = worn(player, GearEffect.Kind.EXO_HELMET);
        if (helmet != null && StellarGear.active(helmet, GearEffect.NIGHT_VISION)
            && StellarGear.hasEnergy(helmet, FE_NIGHT_VISION)
            && StellarGear.use(helmet, FE_NIGHT_VISION, player)) {
            PotionEffect active = player.getActivePotionEffect(Potion.nightVision);
            if (active == null || active.getDuration() <= NV_DURATION) {
                player.addPotionEffect(new PotionEffect(Potion.nightVision.id, NV_DURATION, 0, true));
            }
        }
    }

    static void solar(EntityPlayer player) {
        ItemStack helmet = worn(player, GearEffect.Kind.EXO_HELMET);
        if (helmet == null || !StellarGear.active(helmet, GearEffect.SOLAR_SKIN)) {
            return;
        }
        if (!GearEvents.sunny(player)) {
            return;
        }
        int budget = StellarGear.SOLAR_RATE[StellarGear.tier(helmet)] * 20;
        if (budget <= 0) {
            return;
        }
        List<ItemStack> gear = new ArrayList<ItemStack>();
        for (int i = 0; i < player.inventory.armorInventory.length; i++) {
            ItemStack stack = player.inventory.armorInventory[i];
            if (usableCharger(stack)) {
                gear.add(stack);
            }
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (usableCharger(held) && !containsSame(gear, held)) {
            gear.add(held);
        }
        while (budget > 0 && !gear.isEmpty()) {
            int share = Math.max(1, budget / gear.size());
            Iterator<ItemStack> iterator = gear.iterator();
            while (iterator.hasNext() && budget > 0) {
                ItemStack stack = iterator.next();
                int room = StellarGear.capacity(stack) - StellarGear.energy(stack);
                int add = Math.min(Math.min(room, share), budget);
                if (add > 0) {
                    StellarGear.setEnergy(stack, StellarGear.energy(stack) + add);
                    budget -= add;
                }
                if (StellarGear.energy(stack) >= StellarGear.capacity(stack)) {
                    iterator.remove();
                }
            }
        }
    }

    private static boolean usableCharger(ItemStack stack) {
        return StellarGear.isGear(stack) && stack.stackSize == 1
            && StellarGear.energy(stack) < StellarGear.capacity(stack);
    }

    private static boolean containsSame(List<ItemStack> list, ItemStack stack) {
        for (ItemStack other : list) {
            if (other == stack) {
                return true;
            }
        }
        return false;
    }

    private static void shieldRecharge(EntityPlayer player) {
        ItemStack chest = worn(player, GearEffect.Kind.EXO_CHEST);
        if (chest == null || !StellarGear.active(chest, GearEffect.PLASMA_SHIELD)
            || StellarGear.shield(chest) >= StellarGear.SHIELD_MAX) {
            SHIELD_TIMER.remove(player.getUniqueID());
            return;
        }
        Integer count = SHIELD_TIMER.get(player.getUniqueID());
        int next = (count == null ? 0 : count) + 1;
        SHIELD_TIMER.put(player.getUniqueID(), next);
        if (next >= StellarGear.SHIELD_RECHARGE) {
            if (StellarGear.use(chest, StellarGear.FE_SHIELD, player)) {
                StellarGear.setShield(chest, StellarGear.shield(chest) + 1);
                SHIELD_TIMER.remove(player.getUniqueID());
                if (player.worldObj instanceof WorldServer) {
                    WorldServer world = (WorldServer) player.worldObj;
                    world.playSoundEffect(player.posX, player.posY, player.posZ, "random.orb", 0.25F, 1.8F);
                }
            }
        }
    }
}
