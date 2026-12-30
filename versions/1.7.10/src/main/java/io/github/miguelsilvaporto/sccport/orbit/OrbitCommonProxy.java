/*
 * Part of Super Cool Calculator (Unofficial Port).
 * What only the player's own game does with the orbit formation and pedestal; the server does nothing here.
 */
package io.github.miguelsilvaporto.sccport.orbit;

public class OrbitCommonProxy {

    public void preInit() {}

    public void notice(OrbitNotices notice) {}

    public void handleSync(OrbitSyncMessage message) {
        if (message != null) {
            if (message.packed() == 0) {
                OrbitSync.CLIENT.remove(Integer.valueOf(message.entityId()));
            } else {
                OrbitSync.CLIENT.put(Integer.valueOf(message.entityId()), Integer.valueOf(message.packed()));
            }
        }
    }

    public void handleHidden(OrbitHiddenMessage message) {}

    public void handleConfig(OrbitConfigMessage message) {}

    public void handleWard(OrbitWardMessage message) {}
}
