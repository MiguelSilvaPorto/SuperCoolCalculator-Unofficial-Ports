/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Players hiding their orbit animation from others,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/OrbitHide.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

/** Server-side hidden players and the client-side mirror of that list. */
public final class OrbitHide {

    private static final Set<UUID> HIDDEN = ConcurrentHashMap.newKeySet();
    public static final Set<UUID> CLIENT = ConcurrentHashMap.newKeySet();

    private OrbitHide() {}

    public static void set(UUID player, boolean hide) {
        if (player == null) {
            return;
        }
        boolean changed = hide ? HIDDEN.add(player) : HIDDEN.remove(player);
        if (!changed) {
            return;
        }
        List<UUID> ids = new ArrayList<UUID>(1);
        ids.add(player);
        OrbitNetwork.sendHiddenToAll(false, hide, ids);
        logHidden(player, hide);
    }

    private static void logHidden(UUID player, boolean hide) {
        try {
            io.github.miguelsilvaporto.sccport.SccPort.LOG
                .info("[SCC] orbit animation of {} is now {} for others", player, hide ? "hidden" : "shown");
        } catch (Throwable ignored) {
            // Logging must never break the game or tests.
        }
    }

    public static void onPlayerJoin(EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP)) {
            return;
        }
        List<UUID> ids = new ArrayList<UUID>(hiddenCopy());
        OrbitNetwork.sendTo((EntityPlayerMP) player, new OrbitHiddenMessage(true, true, ids));
    }

    public static void onLogout(EntityPlayer player) {
        if (player != null) {
            set(player.getUniqueID(), false);
        }
    }

    public static void handleSync(OrbitHiddenMessage message) {
        if (message == null) {
            return;
        }
        if (message.full()) {
            CLIENT.clear();
        }
        if (message.hidden()) {
            CLIENT.addAll(message.ids());
        } else {
            CLIENT.removeAll(message.ids());
        }
    }

    public static void sendMine(boolean hide) {
        OrbitNetwork.sendHide(hide);
    }

    public static void clear() {
        HIDDEN.clear();
        CLIENT.clear();
    }

    public static Set<UUID> hiddenCopy() {
        return new HashSet<UUID>(HIDDEN);
    }
}
