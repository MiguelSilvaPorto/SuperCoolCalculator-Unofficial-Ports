/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Numbers and shared rules of the gadgets,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/StarGadgets.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityOwnable;
import net.minecraft.entity.boss.IBossDisplayData;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.gear.BladeAbilities;
import io.github.miguelsilvaporto.sccport.gear.ExoEvents;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

public final class Gadgets {

    public static final double GAUNTLET_REACH = 6.0D;
    public static final double GAUNTLET_HOLD = 2.6D;
    /** How far away a block in flight can be caught again. */
    public static final double GAUNTLET_CATCH = 16.0D;
    /** A throw aimed higher than this (about 15 degrees off straight up) goes straight up. */
    public static final double GAUNTLET_UPRIGHT = 0.966D;
    public static final int FE_LIFT = 500;
    public static final int FE_HOLD = 5;
    public static final int FE_PULL = 1000;
    public static final int HOLD_MAX = 200;
    public static final int CD_THROW = 20;
    public static final int CD_PULL = 40;
    public static final double PULL_RADIUS = 10.0D;
    public static final float LIFT_MAX_HEALTH = 100.0F;
    public static final float LIFT_MAX_HARDNESS = 0.6F;
    public static final int FE_CATCH = 1000;
    public static final int FE_CATCH_HOSTILE = 5000;
    public static final int CD_LASSO = 20;
    public static final float CATCH_MAX_HEALTH = 100.0F;
    public static final float CATCH_HOSTILE_MAX_HEALTH = 40.0F;
    public static final float CATCH_HOSTILE_HEALTH_SHARE = 0.5F;
    public static final double GRENADE_RADIUS = 5.0D;
    public static final int GRENADE_TICKS = 60;
    public static final int CD_GRENADE = 10;
    public static final double STAR_COLLECT_RADIUS = 6.0D;
    public static final double STAR_GIVE_RANGE = 24.0D;
    public static final double STAR_TELEPORT = 20.0D;

    private static final Map<UUID, Map<Item, Long>> READY = new HashMap<UUID, Map<Item, Long>>();

    private Gadgets() {}

    /** The gadget pays first, then a worn Stellar Exo chestplate. */
    static boolean pay(EntityPlayer player, ItemStack gadget, int cost) {
        if (player.capabilities.isCreativeMode || cost <= 0 || StellarGear.use(gadget, cost, player)) {
            return true;
        }
        ItemStack chest = ExoEvents.worn(player, GearEffect.Kind.EXO_CHEST);
        return chest != null && StellarGear.use(chest, cost, player);
    }

    static boolean canPay(EntityPlayer player, ItemStack gadget, int cost) {
        if (player.capabilities.isCreativeMode || StellarGear.hasEnergy(gadget, cost)) {
            return true;
        }
        ItemStack chest = ExoEvents.worn(player, GearEffect.Kind.EXO_CHEST);
        return chest != null && StellarGear.hasEnergy(chest, cost);
    }

    static boolean cooling(EntityPlayer player, Item item) {
        Map<Item, Long> mine = READY.get(player.getUniqueID());
        Long ready = mine == null ? null : mine.get(item);
        long left = ready == null ? 0L : ready.longValue() - player.worldObj.getTotalWorldTime();
        // A new world starts its clock again: an old entry must not lock the item.
        return left > 0L && left <= CD_PULL;
    }

    static void cool(EntityPlayer player, Item item, int ticks) {
        Map<Item, Long> mine = READY.get(player.getUniqueID());
        if (mine == null) {
            mine = new HashMap<Item, Long>();
            READY.put(player.getUniqueID(), mine);
        }
        mine.put(item, Long.valueOf(player.worldObj.getTotalWorldTime() + ticks));
    }

    static void clear() {
        READY.clear();
    }

    /** Also the bosses of other mods: whoever has a boss bar. */
    static boolean isBoss(EntityLivingBase entity) {
        return BladeAbilities.isBoss(entity) || entity instanceof IBossDisplayData;
    }

    /** The armour stands of other mods are creatures for the game, but only furniture for the player. */
    static boolean isArmourStand(Entity entity) {
        for (Class<?> type = entity.getClass(); type != null && type != Entity.class; type = type.getSuperclass()) {
            String name = type.getSimpleName();
            if (name.endsWith("ArmourStand") || name.endsWith("ArmorStand")) {
                return true;
            }
        }
        return false;
    }

    /** Owner of a tame animal as the game stores him, or null. */
    static String owner(Entity entity) {
        String owner = entity instanceof EntityHorse ? ((EntityHorse) entity).func_152119_ch()
            : entity instanceof IEntityOwnable ? ((IEntityOwnable) entity).func_152113_b() : null;
        return owner == null || owner.isEmpty() ? null : owner;
    }

    static boolean ownedByOther(EntityPlayer player, Entity entity) {
        String owner = owner(entity);
        return owner != null && !owner.equals(
            player.getUniqueID()
                .toString())
            && !owner.equalsIgnoreCase(player.getCommandSenderName());
    }

    static void energyLine(ItemStack stack, List<String> lines) {
        int energy = StellarGear.energy(stack);
        lines.add(
            (energy > 0 ? EnumChatFormatting.AQUA : EnumChatFormatting.RED) + StatCollector.translateToLocalFormatted(
                "scc.gear.tip.energy",
                StellarGear.fe(energy),
                StellarGear.fe(StellarGear.capacity(stack))));
    }

    static void tipLines(String gadget, List<String> lines) {
        for (int i = 1; i <= 6; i++) {
            String key = "scc.gadget." + gadget + ".tip" + i;
            if (!StatCollector.canTranslate(key)) {
                break;
            }
            lines.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal(key));
        }
    }
}
