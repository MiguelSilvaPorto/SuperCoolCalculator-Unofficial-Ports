/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side orbit roster cache; receives packed role lists from the server.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
final class OrbitClient {

    private static final Map<Integer, Integer> ROSTERS = new ConcurrentHashMap<Integer, Integer>();

    private OrbitClient() {}

    static void receive(int entityId, int packed) {
        if ((packed & 0x80000000) == 0) {
            ROSTERS.remove(Integer.valueOf(entityId));
        } else {
            ROSTERS.put(Integer.valueOf(entityId), Integer.valueOf(packed & 0x7FFFFFFF));
        }
    }

    static int[] ring(int entityId) {
        Integer packed = ROSTERS.get(Integer.valueOf(entityId));
        if (packed == null) {
            return null;
        }
        return io.github.miguelsilvaporto.sccport.cosmos.CosmosNetwork.unpackRing(packed.intValue());
    }

    static void clear() {
        ROSTERS.clear();
    }
}
