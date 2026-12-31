/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side Star Logbook cache adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/StarLogClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cosmos.CosmosNetwork;
import io.github.miguelsilvaporto.sccport.cosmos.StarLog;
import io.github.miguelsilvaporto.sccport.cosmos.StarLogStore;

@SideOnly(Side.CLIENT)
final class StarLogClient {

    private static Map<String, Integer> log = Collections.emptyMap();
    private static Map<String, Long> stats = Collections.emptyMap();

    private StarLogClient() {}

    static Map<String, Integer> log() {
        return log;
    }

    static Map<String, Long> stats() {
        return stats;
    }

    static void receive(String logText, String statsText, String fresh) {
        if (logText != null) {
            log = Collections.unmodifiableMap(StarLogStore.parseLog(logText));
        }
        if (statsText != null) {
            stats = Collections.unmodifiableMap(new LinkedHashMap<String, Long>(StarLogStore.parseStats(statsText)));
        }
        if (fresh != null && !fresh.isEmpty()) {
            StarLog.Milestone milestone = StarLog.find(fresh);
            if (milestone != null) {
                Integer day = log.get(fresh);
                StarLogToast.push(milestone, day == null ? 0 : day.intValue(), log.size(), StarLog.ALL.size());
            }
        }
    }

    static void requestStats() {
        CosmosNetwork.sendRequest(CosmosNetwork.REQUEST_STAR_STATS, 0, 0, 0, 0);
    }

    static void open() {
        CosmosNetwork.sendRequest(CosmosNetwork.REQUEST_STAR_LOG, 0, 0, 0, 0);
        CosmosNetwork.sendRequest(CosmosNetwork.REQUEST_STAR_STATS, 0, 0, 0, 0);
        Minecraft.getMinecraft()
            .displayGuiScreen(new GuiStarLog());
    }
}
