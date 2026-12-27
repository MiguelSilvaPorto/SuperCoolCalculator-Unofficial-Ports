/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server item sounds and their throttle adapted from Super Cool Calculator 1.7.3 by XxRonaldxX
 * (MIT), files network/SccSounds.java, network/TerminalMenu.java and
 * network/TerminalItemPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.S29PacketSoundEffect;

import io.github.miguelsilvaporto.sccport.SccPort;

/** Plays the item stored/taken sounds to one server player, throttled every 5 ticks. */
public final class TerminalSounds {

    public static final String ITEM_STORED = SccPort.MODID + ":item_stored";
    public static final String ITEM_TAKEN = SccPort.MODID + ":item_taken";
    public static final float ITEM_VOLUME = 0.5F;
    public static final float ITEM_PITCH = 1.0F;

    private static final TerminalSoundThrottle THROTTLE = new TerminalSoundThrottle();

    private TerminalSounds() {}

    /** Returns whether the sound was sent to the player. */
    public static boolean itemStored(EntityPlayerMP player) {
        return playItem(player, ITEM_STORED);
    }

    /** Returns whether the sound was sent to the player. */
    public static boolean itemTaken(EntityPlayerMP player) {
        return playItem(player, ITEM_TAKEN);
    }

    private static boolean playItem(EntityPlayerMP player, String sound) {
        if (player == null || player.worldObj == null || player.playerNetServerHandler == null) {
            return false;
        }
        long now = player.worldObj.getTotalWorldTime();
        if (!THROTTLE.allows(player, now)) {
            return false;
        }
        player.playerNetServerHandler.sendPacket(
            new S29PacketSoundEffect(sound, player.posX, player.posY, player.posZ, ITEM_VOLUME, ITEM_PITCH));
        return true;
    }
}
