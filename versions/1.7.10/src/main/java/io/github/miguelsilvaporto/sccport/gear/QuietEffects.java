package io.github.miguelsilvaporto.sccport.gear;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.PotionEffect;
import net.minecraft.potion.PotionHelper;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * Potion effects without swirls: the original gives them with visible = false. 1.7.10 has no such
 * flag, every effect colours the swirls around its holder, and in first person they hang as large
 * faint squares before the eyes. The colour is sent to the clients in two watched values; they are
 * worked out again without the quiet effects after the world tick, just before they are sent.
 */
public final class QuietEffects {

    /** EntityLivingBase: colour of the swirls (0 is none) and whether they are the faint ones. */
    static final int WATCH_COLOUR = 7;
    static final int WATCH_AMBIENT = 8;

    /** Server thread only; weak, and an entity leaves as soon as its last quiet effect is over. */
    private static final Map<EntityLivingBase, Set<Integer>> HOLDERS = new WeakHashMap<EntityLivingBase, Set<Integer>>();

    /** Gives an ambient effect that shows no swirls. */
    public static void add(EntityLivingBase entity, int potion, int duration, int amplifier) {
        entity.addPotionEffect(new PotionEffect(potion, duration, amplifier, true));
        if (entity.worldObj == null || entity.worldObj.isRemote) {
            return;
        }
        Set<Integer> ids = HOLDERS.get(entity);
        if (ids == null) {
            ids = new HashSet<Integer>();
            HOLDERS.put(entity, ids);
        }
        ids.add(Integer.valueOf(potion));
    }

    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote || HOLDERS.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<EntityLivingBase, Set<Integer>>> iterator = HOLDERS.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Map.Entry<EntityLivingBase, Set<Integer>> entry = iterator.next();
            EntityLivingBase entity = entry.getKey();
            if (entity == null || entity.worldObj != event.world) {
                continue;
            }
            if (entity.isDead || !hide(entity.getDataWatcher(), entity.getActivePotionEffects(), entry.getValue())) {
                iterator.remove();
            }
        }
    }

    /** Writes the swirls of all effects but the quiet ones; false when no quiet effect is left. */
    static boolean hide(DataWatcher watcher, Collection<PotionEffect> effects, Set<Integer> quiet) {
        List<PotionEffect> visible = new ArrayList<PotionEffect>();
        for (PotionEffect effect : effects) {
            // A potion somebody drank is not ambient and keeps its swirls.
            if (!effect.getIsAmbient() || !quiet.contains(Integer.valueOf(effect.getPotionID()))) {
                visible.add(effect);
            }
        }
        if (visible.size() == effects.size()) {
            return false;
        }
        int colour = visible.isEmpty() ? 0 : PotionHelper.calcPotionLiquidColor(visible);
        boolean ambient = !visible.isEmpty() && PotionHelper.func_82817_b(visible);
        watcher.updateObject(WATCH_COLOUR, Integer.valueOf(colour));
        watcher.updateObject(WATCH_AMBIENT, Byte.valueOf((byte) (ambient ? 1 : 0)));
        return true;
    }
}
