/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Drill spin and whir loop adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/gear/GearLook.java (spinFrame, whirs, DrillLoop).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.lwjgl.input.Mouse;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.itemmodel.DrillSpinState;
import io.github.miguelsilvaporto.sccport.sound.LoopRules;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.github.miguelsilvaporto.sccport.sound.client.LoopSound;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalClientConfig;

/**
 * Client state of the Stellar Drill: the turning head, heat and the positional drill_whir loop.
 * One loop per holding player entity; every client hears nearby players' drills. The loop stops
 * at once when the drill is put away, the player dies or leaves, or the sound setting is off.
 */
@SideOnly(Side.CLIENT)
public final class GearLook {

    private static final Map<Integer, DrillSpinState> SPINS = new HashMap<Integer, DrillSpinState>();
    private static final Map<Integer, DrillLoop> WHIRS = new HashMap<Integer, DrillLoop>();

    private GearLook() {}

    /** Value of the original scc:spin item property (frame / 8.0F). */
    public static float spinValue(ItemStack stack, EntityLivingBase entity) {
        if (stack == null || entity == null
            || entity.getHeldItem() != stack
            || !(stack.getItem() instanceof StellarDrillItem)) {
            return 0.0F;
        }
        DrillSpinState state = SPINS.get(Integer.valueOf(entity.getEntityId()));
        if (state == null) {
            state = new DrillSpinState();
            SPINS.put(Integer.valueOf(entity.getEntityId()), state);
        }
        boolean active = activeUse(entity, Minecraft.getMinecraft());
        return state.property(System.currentTimeMillis(), active);
    }

    private static boolean activeUse(EntityLivingBase entity, Minecraft mc) {
        if (entity == null || mc == null) {
            return false;
        }
        boolean local = entity == mc.thePlayer;
        boolean use = local ? mc.currentScreen == null && isPlayerMining(mc) : entity.isSwingInProgress;
        boolean holding = holdingDrill(entity);
        return LoopRules.drillSpinning(holding, use);
    }

    private static boolean isPlayerMining(Minecraft mc) {
        if (mc == null || mc.thePlayer == null || mc.objectMouseOver == null) {
            return false;
        }
        if (mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return false;
        }
        try {
            return Mouse.isButtonDown(0);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean holdingDrill(EntityLivingBase entity) {
        if (entity == null || entity.isDead) {
            return false;
        }
        ItemStack held = entity.getHeldItem();
        return held != null && held.getItem() instanceof StellarDrillItem;
    }

    private static boolean settingsOn() {
        try {
            TerminalPreferences preferences = TerminalClientConfig.get();
            return LoopRules.drillWhirSetting(preferences.isSounds(), preferences.isMuted("drill_whir"));
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void tickClient(Minecraft mc) {
        if (mc == null) {
            stopAll();
            return;
        }
        World world = mc.theWorld;
        EntityPlayer local = mc.thePlayer;
        if (world == null || local == null) {
            stopAll();
            return;
        }
        boolean settings = settingsOn();
        if (!settings) {
            haltAll();
        }
        removeFinished();
        long now = System.currentTimeMillis();
        List<?> players = world.playerEntities;
        List<EntityLivingBase> holders = new ArrayList<EntityLivingBase>();
        for (int i = 0; i < players.size(); i++) {
            Object value = players.get(i);
            if (!(value instanceof EntityPlayer)) {
                continue;
            }
            EntityPlayer player = (EntityPlayer) value;
            int id = player.getEntityId();
            if (!holdingDrill(player)) {
                DrillLoop removed = WHIRS.remove(Integer.valueOf(id));
                if (removed != null) {
                    removed.halt();
                }
                SPINS.remove(Integer.valueOf(id));
                continue;
            }
            DrillSpinState state = SPINS.get(Integer.valueOf(id));
            if (state == null) {
                state = new DrillSpinState();
                SPINS.put(Integer.valueOf(id), state);
            }
            state.update(now, activeUse(player, mc));
            holders.add(player);
        }
        if (!settings) {
            return;
        }
        for (EntityLivingBase holder : holders) {
            int id = holder.getEntityId();
            DrillSpinState state = SPINS.get(Integer.valueOf(id));
            DrillLoop loop = WHIRS.get(Integer.valueOf(id));
            if (loop != null && loop.isDonePlaying()) {
                WHIRS.remove(Integer.valueOf(id));
                loop = null;
            }
            if (state == null || loop != null) {
                continue;
            }
            double distanceSq = holder.getDistanceSqToEntity(local);
            if (!LoopRules.drillLoopStartable(true, holdingDrill(holder), state.speed, false, distanceSq)) {
                continue;
            }
            DrillLoop created = new DrillLoop(id, holder);
            WHIRS.put(Integer.valueOf(id), created);
            mc.getSoundHandler()
                .playSound(created);
        }
        pruneEntities(world);
    }

    private static void removeFinished() {
        Iterator<Map.Entry<Integer, DrillLoop>> iterator = WHIRS.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, DrillLoop> entry = iterator.next();
            if (entry.getValue()
                .isDonePlaying()) {
                iterator.remove();
            }
        }
    }

    private static void pruneEntities(World world) {
        Iterator<Map.Entry<Integer, DrillSpinState>> iterator = SPINS.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, DrillSpinState> entry = iterator.next();
            Entity entity = world.getEntityByID(
                entry.getKey()
                    .intValue());
            if (entity == null || entity.isDead) {
                DrillLoop loop = WHIRS.remove(entry.getKey());
                if (loop != null) {
                    loop.halt();
                }
                iterator.remove();
            }
        }
    }

    private static void haltAll() {
        for (DrillLoop loop : WHIRS.values()) {
            loop.halt();
        }
        WHIRS.clear();
    }

    /** Stops every drill loop (world left or client shutdown). */
    public static void stopAll() {
        haltAll();
        SPINS.clear();
    }

    public static void reset() {
        stopAll();
    }

    private static final class DrillLoop extends LoopSound {

        private final int entityId;
        private final EntityLivingBase entity;

        DrillLoop(int entityId, EntityLivingBase entity) {
            super(new ResourceLocation(SccPort.MODID, "drill_whir"));
            this.entityId = entityId;
            this.entity = entity;
            moveTo((float) entity.posX, (float) (entity.posY + 1.0D), (float) entity.posZ);
            tune(SoundCues.DRILL_WHIR_START.volume, SoundCues.DRILL_WHIR_START.pitch);
        }

        @Override
        protected void tick() {
            DrillSpinState state = SPINS.get(Integer.valueOf(entityId));
            boolean alive = !entity.isDead && entity.worldObj != null;
            float speed = state == null ? 0.0F : state.speed;
            if (!LoopRules.drillLoopContinues(settingsOn(), holdingDrill(entity), speed, alive)) {
                halt();
                return;
            }
            moveTo((float) entity.posX, (float) (entity.posY + 1.0D), (float) entity.posZ);
            tune(LoopRules.drillVolume(speed), LoopRules.drillPitch(speed, state.heat));
        }
    }
}
