/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Meteor shower nights adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * cosmos/MeteorShowers.java. Day arithmetic, announcement and commands live here; the tick
 * listener in CosmosEvents calls tick().
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.sky.Conjunctions;
import io.github.miguelsilvaporto.sccport.sky.SkyWorld;

/** New moon meteor shower nights: every n-th new moon, announced at sunset. */
public final class MeteorShowers {

    public static final long SUNSET = 12000L;
    public static final long NIGHT_START = 13000L;
    public static final long NIGHT_END = 23000L;

    public interface Listener {

        void onShower(WorldServer world, long day);
    }

    private static long announcedDay = Long.MIN_VALUE;
    private static long startedDay = Long.MIN_VALUE;
    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<Listener>();

    private MeteorShowers() {}

    public static void listen(Listener listener) {
        if (listener != null) {
            LISTENERS.add(listener);
        }
    }

    public static void clear() {
        announcedDay = Long.MIN_VALUE;
        startedDay = Long.MIN_VALUE;
    }

    public static boolean enabled() {
        ControllerConfig config = ControllerConfig.get();
        return config.meteors() && config.meteorShowers();
    }

    /** day is the absolute day number (floorDiv(dayTime, 24000)). */
    public static boolean showerDay(long day) {
        if (!enabled()) {
            return false;
        }
        if (Math.floorMod(day, 8L) != 4L) {
            return false;
        }
        int every = Math.max(
            1,
            ControllerConfig.get()
                .meteorShowerEvery());
        return Math.floorMod(Math.floorDiv(day, 8L), (long) every) == 0L;
    }

    public static boolean active(long dayTime) {
        long time = Math.floorMod(dayTime, 24000L);
        return time >= NIGHT_START && time < NIGHT_END && showerDay(Math.floorDiv(dayTime, 24000L));
    }

    public static boolean active(World world) {
        return SkyWorld.isSkyWorld(world) && active(world.getWorldTime());
    }

    public static boolean tonight(long dayTime) {
        long time = Math.floorMod(dayTime, 24000L);
        return time >= SUNSET && time < NIGHT_END && showerDay(Math.floorDiv(dayTime, 24000L));
    }

    public static long nextShowerDay(long dayTime) {
        if (!enabled()) {
            return -1L;
        }
        long day = Math.floorDiv(dayTime, 24000L);
        if (Math.floorMod(dayTime, 24000L) >= NIGHT_END) {
            day++;
        }
        for (int offset = 0; offset < 808; offset++) {
            if (showerDay(day + offset)) {
                return day + offset;
            }
        }
        return -1L;
    }

    /** Called once per server tick from CosmosEvents. */
    public static void tick(MinecraftServer server) {
        if (server == null || server.worldServers == null
            || server.worldServers.length == 0
            || server.worldServers[0] == null) {
            return;
        }
        WorldServer overworld = server.worldServers[0];
        long total = overworld.getTotalWorldTime();
        if (total % 20L != 7L || !enabled()) {
            return;
        }
        long dayTime = overworld.getWorldTime();
        if (!tonight(dayTime)) {
            return;
        }
        long day = Math.floorDiv(dayTime, 24000L);
        boolean activeNow = active(dayTime);
        if (activeNow && startedDay != day) {
            startedDay = day;
            for (Object object : server.getConfigurationManager().playerEntityList) {
                if (object instanceof EntityPlayerMP) {
                    EntityPlayerMP player = (EntityPlayerMP) object;
                    if (SkyWorld.isSkyWorld(player.worldObj)) {
                        StarLog.award(player, "meteor_shower");
                        StarStats.add(player, StarStats.SHOWERS, 1L);
                    }
                }
            }
        }
        if (announcedDay != day) {
            announcedDay = day;
            ChatComponentTranslation message = new ChatComponentTranslation("scc.msg.meteor_shower.tonight");
            message.getChatStyle()
                .setColor(EnumChatFormatting.GOLD);
            for (Object object : server.getConfigurationManager().playerEntityList) {
                if (object instanceof EntityPlayerMP) {
                    EntityPlayerMP player = (EntityPlayerMP) object;
                    if (SkyWorld.isSkyWorld(player.worldObj)) {
                        player.addChatMessage(message.createCopy());
                    }
                }
            }
            SccPort.LOG.info("meteor shower announced for day {}", Long.valueOf(day));
            for (Listener listener : LISTENERS) {
                try {
                    listener.onShower(overworld, day);
                } catch (Throwable error) {
                    SccPort.LOG.warn("meteor shower listener failed: {}", error.toString());
                }
            }
        }
    }

    public static String report() {
        if (!enabled()) {
            return CosmosText.tr("scc.msg.meteor_shower.off", "Meteor showers are switched off on this server.");
        }
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || server.worldServers == null
            || server.worldServers.length == 0
            || server.worldServers[0] == null) {
            return CosmosText.tr("scc.msg.meteor_shower.off", "Meteor showers are switched off on this server.");
        }
        long dayTime = server.worldServers[0].getWorldTime();
        if (active(dayTime)) {
            return CosmosText.tr("scc.msg.meteor_shower.now", "A meteor shower is under way right now.");
        }
        long day = nextShowerDay(dayTime);
        if (day < 0L) {
            return CosmosText.tr("scc.msg.meteor_shower.off", "Meteor showers are switched off on this server.");
        }
        return CosmosText.trf(
            "scc.msg.meteor_shower.next",
            "Next meteor shower in %s",
            Conjunctions.clock(day * 24000L + 13000L - dayTime));
    }

    public static boolean jump(MinecraftServer server) {
        if (server == null || server.worldServers == null
            || server.worldServers.length == 0
            || server.worldServers[0] == null
            || !enabled()) {
            return false;
        }
        long now = server.worldServers[0].getWorldTime();
        long day = nextShowerDay(now);
        if (day < 0L) {
            return false;
        }
        long target = Math.max(now, day * 24000L + 12000L - 200L);
        for (World world : server.worldServers) {
            if (world != null) {
                world.setWorldTime(target);
            }
        }
        return true;
    }
}
