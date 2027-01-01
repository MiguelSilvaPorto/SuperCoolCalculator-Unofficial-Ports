/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Statistics counters adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/StarStats.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;

/** Per-player counters shown on the Statistics tab of the Star Logbook. */
public final class StarStats {

    public static final String STORED = "stored";
    public static final String ORDERS = "orders";
    public static final String CRAFTED = "crafted";
    public static final String QUARRY = "quarry";
    public static final String WORMHOLE = "wormhole";
    public static final String METEORS = "meteors";
    public static final String SHOWERS = "showers";
    public static final String FORGED = "forged";

    public static final class Stat {

        private final String id;
        private final String icon;

        Stat(String id, String icon) {
            this.id = id;
            this.icon = icon;
        }

        public String id() {
            return id;
        }

        public String icon() {
            return icon;
        }
    }

    public static final List<Stat> ALL = Collections.unmodifiableList(
        Arrays.asList(
            new Stat(STORED, "scc_unofficial:storage_terminal"),
            new Stat(ORDERS, "scc_crafters:calculation_crafter"),
            new Stat(CRAFTED, "minecraft:crafting_table"),
            new Stat(QUARRY, "scc_unofficial:star_quarry"),
            new Stat(WORMHOLE, "scc_unofficial:wormhole_gate"),
            new Stat(METEORS, "scc_cosmos:meteorite"),
            new Stat(SHOWERS, "scc_unofficial:star_shard"),
            new Stat(FORGED, "scc_unofficial:star_forge")));

    private StarStats() {}

    /** Items that a player put into a network. */
    public static void stored(EntityPlayer player, long amount) {
        add(player, STORED, amount);
        if (amount > 0L) {
            io.github.miguelsilvaporto.sccport.achievement.SccAchievements.award(player, "stored");
        }
    }

    /** Clear hook for Star Quarry completion: counts items and awards the quarry milestone. */
    public static void quarry(EntityPlayer player, long amount) {
        add(player, QUARRY, amount);
        StarLog.award(player, "quarry");
    }

    /** Clear hook for a Wormhole jump: counts the jump and awards the wormhole milestone. */
    public static void wormhole(EntityPlayer player, long amount) {
        add(player, WORMHOLE, amount);
        StarLog.award(player, "wormhole");
    }

    /** Clear hook for the stellar-cradle joiner: awards the cradle milestone once. */
    public static void cradle(EntityPlayer player) {
        StarLog.award(player, "cradle");
    }

    /** Clear hook for the Chronon source joiner: awards the chronon milestone once. */
    public static void chronon(EntityPlayer player) {
        StarLog.award(player, "chronon");
    }

    public static void add(EntityPlayer player, String id, long amount) {
        if (!(player instanceof EntityPlayerMP) || id == null || amount <= 0L) {
            return;
        }
        try {
            StarLogStore store = StarLogStore.get(player.worldObj);
            if (store != null) {
                store.addStat(player.getUniqueID(), id, amount);
            }
        } catch (Throwable error) {
            io.github.miguelsilvaporto.sccport.SccPort.LOG
                .warn("StarStats could not count {}: {}", id, error.toString());
        }
    }

    public static void addNear(World world, int x, int y, int z, double radius, String id, long amount) {
        if (world == null || world.isRemote || radius < 0.0D || amount <= 0L) {
            return;
        }
        double radiusSq = radius * radius;
        for (Object object : world.playerEntities) {
            if (!(object instanceof EntityPlayer)) {
                continue;
            }
            EntityPlayer player = (EntityPlayer) object;
            double dx = player.posX - (x + 0.5D);
            double dy = player.posY - (y + 0.5D);
            double dz = player.posZ - (z + 0.5D);
            if (dx * dx + dy * dy + dz * dz <= radiusSq) {
                add(player, id, amount);
            }
        }
    }

    public static Map<String, Long> of(EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP)) {
            return Collections.emptyMap();
        }
        StarLogStore store = StarLogStore.get(player.worldObj);
        return store == null ? Collections.<String, Long>emptyMap() : store.stats(player.getUniqueID());
    }

    public static void send(EntityPlayerMP player) {
        if (player == null) {
            return;
        }
        StarLogStore store = StarLogStore.get(player.worldObj);
        String text = store == null ? null : store.statsText(player.getUniqueID());
        CosmosNetwork.sendStarStats(player, text);
    }

    public static void request(EntityPlayer player) {
        if (player instanceof EntityPlayerMP) {
            send((EntityPlayerMP) player);
        }
    }
}
