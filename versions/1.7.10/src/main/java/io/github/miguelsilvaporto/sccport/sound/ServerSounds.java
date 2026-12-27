/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server sound broadcast adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * network/SccSounds.java (playSound for nearby clients / one player).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sound;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.S29PacketSoundEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/** Plays SCC sounds from the server side without naming any client class. */
public final class ServerSounds {

    private ServerSounds() {}

    /** One positional sound for every nearby player (the server sends S29 packets). */
    public static void playAt(World world, double x, double y, double z, String sound, float volume, float pitch) {
        if (!(world instanceof WorldServer) || world.isRemote || sound == null) {
            return;
        }
        world.playSoundEffect(x, y, z, sound, volume, pitch);
    }

    public static void playAt(World world, double x, double y, double z, SoundCue cue) {
        if (cue == null) {
            return;
        }
        playAt(world, x, y, z, cue.target, cue.volume, cue.pitch);
    }

    public static void playAtEntity(World world, net.minecraft.entity.Entity entity, SoundCue cue) {
        if (world == null || world.isRemote || entity == null || cue == null) {
            return;
        }
        playAt(world, entity.posX, entity.posY, entity.posZ, cue.target, cue.volume, cue.pitch);
    }

    /** A sound only this player hears, sent as a vanilla sound packet at the player. */
    public static void playTo(EntityPlayerMP player, String sound, float volume, float pitch) {
        if (player == null || player.playerNetServerHandler == null || sound == null) {
            return;
        }
        player.playerNetServerHandler
            .sendPacket(new S29PacketSoundEffect(sound, player.posX, player.posY, player.posZ, volume, pitch));
    }

    /** Job sound to its owner: failed cancelled jobs stay silent, as in the original JobSounds. */
    public static void jobEnded(EntityPlayer player, boolean success, String reason) {
        if (!(player instanceof EntityPlayerMP)) {
            return;
        }
        if (!SoundRules.jobShouldSound(success, reason)) {
            return;
        }
        SoundCue cue = success ? SoundCues.JOB_DONE : SoundCues.JOB_STUCK;
        // The packet carries 1.0; the client game applies jobSoundVolume (default 0.6).
        playTo((EntityPlayerMP) player, cue.target, 1.0F, cue.pitch);
    }

    public static EntityPlayer playerByName(World world, String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        MinecraftServer server = MinecraftServer.getServer();
        if (server != null && server.getConfigurationManager() != null) {
            EntityPlayerMP online = server.getConfigurationManager()
                .func_152612_a(name);
            if (online != null) {
                return online;
            }
        }
        if (world != null && world.playerEntities != null) {
            List<?> players = world.playerEntities;
            for (int i = 0; i < players.size(); i++) {
                Object value = players.get(i);
                if (value instanceof EntityPlayer) {
                    EntityPlayer player = (EntityPlayer) value;
                    if (name.equals(player.getCommandSenderName())) {
                        return player;
                    }
                }
            }
        }
        return null;
    }

    public static void jobEnded(World world, String playerName, boolean success, String reason) {
        jobEnded(playerByName(world, playerName), success, reason);
    }
}
