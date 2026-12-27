/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network hum loop adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/NetworkHum.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.sound.LoopRules;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.github.miguelsilvaporto.sccport.sound.client.LoopSound;

/**
 * Looping hum of active Calculator Controllers within 16 blocks (at most three, scanned every
 * 20 ticks). One loop per block position; stops when the controller goes offline, its block is
 * removed, its chunk unloads, the player walks beyond 24 blocks, the world is left or a setting
 * turns it off.
 */
@SideOnly(Side.CLIENT)
public final class NetworkHum {

    private static final Map<Long, Loop> RUNNING = new HashMap<Long, Loop>();
    private static int wait;

    private NetworkHum() {}

    public static void tick(Minecraft mc) {
        if (mc == null) {
            clear();
            return;
        }
        prune();
        if (--wait > 0) {
            return;
        }
        wait = LoopRules.HUM_SCAN_EVERY;
        World world = mc.theWorld;
        EntityPlayer player = mc.thePlayer;
        if (world == null || player == null) {
            clear();
            return;
        }
        boolean settings = settingsOn(mc);
        if (!settings) {
            clear();
            return;
        }
        if (RUNNING.size() >= LoopRules.HUM_MAX) {
            return;
        }
        int pcx = MathHelper.floor_double(player.posX) >> 4;
        int pcz = MathHelper.floor_double(player.posZ) >> 4;
        int px = MathHelper.floor_double(player.posX);
        int py = MathHelper.floor_double(player.posY);
        int pz = MathHelper.floor_double(player.posZ);
        for (int cx = pcx - 1; cx <= pcx + 1; cx++) {
            for (int cz = pcz - 1; cz <= pcz + 1; cz++) {
                Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
                if (chunk == null || chunk.isEmpty()) {
                    continue;
                }
                for (Object value : chunk.chunkTileEntityMap.values()) {
                    if (!(value instanceof TileEntityCalculatorController)) {
                        continue;
                    }
                    TileEntity tile = (TileEntity) value;
                    int x = tile.xCoord;
                    int y = tile.yCoord;
                    int z = tile.zCoord;
                    long key = pack(x, y, z);
                    if (RUNNING.containsKey(Long.valueOf(key))) {
                        continue;
                    }
                    double dx = px - x;
                    double dy = py - y;
                    double dz = pz - z;
                    double distanceSq = dx * dx + dy * dy + dz * dz;
                    if (!LoopRules
                        .humStartable(true, true, active(world, x, y, z), distanceSq, false, RUNNING.size())) {
                        continue;
                    }
                    Loop loop = new Loop(mc, x, y, z);
                    RUNNING.put(Long.valueOf(key), loop);
                    mc.getSoundHandler()
                        .playSound(loop);
                    if (RUNNING.size() >= LoopRules.HUM_MAX) {
                        return;
                    }
                }
            }
        }
    }

    private static boolean settingsOn(Minecraft mc) {
        try {
            io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences preferences = TerminalClientConfig.get();
            return LoopRules.networkHumSetting(
                preferences.isSounds(),
                preferences.isNetworkHum(),
                preferences.isMuted("network_hum"));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean active(World world, int x, int y, int z) {
        if (world == null || !chunkLoaded(world, x, z)) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        return block instanceof BlockCalculatorController
            && BlockCalculatorController.isActive(world.getBlockMetadata(x, y, z));
    }

    private static boolean chunkLoaded(World world, int x, int z) {
        Chunk chunk = world.getChunkFromChunkCoords(x >> 4, z >> 4);
        return chunk != null && !chunk.isEmpty();
    }

    private static void prune() {
        Iterator<Map.Entry<Long, Loop>> iterator = RUNNING.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Map.Entry<Long, Loop> entry = iterator.next();
            if (entry.getValue()
                .isDonePlaying()) {
                iterator.remove();
            }
        }
    }

    public static void clear() {
        for (Loop loop : RUNNING.values()) {
            loop.haltNow();
        }
        RUNNING.clear();
    }

    static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (y & 0xFFF) << 26) | (long) (z & 0x3FFFFFF);
    }

    private static final class Loop extends LoopSound {

        private final Minecraft mc;
        private final int blockX;
        private final int blockY;
        private final int blockZ;

        Loop(Minecraft mc, int x, int y, int z) {
            super(new ResourceLocation(SccPort.MODID, "network_hum"));
            this.mc = mc;
            this.blockX = x;
            this.blockY = y;
            this.blockZ = z;
            moveTo(x + 0.5F, y + 0.5F, z + 0.5F);
            tune(SoundCues.NETWORK_HUM.volume, SoundCues.NETWORK_HUM.pitch);
        }

        @Override
        protected void tick() {
            World world = mc.theWorld;
            EntityPlayer player = mc.thePlayer;
            if (world == null || player == null) {
                haltNow();
                return;
            }
            double dx = player.posX - (blockX + 0.5D);
            double dy = player.posY - (blockY + 0.5D);
            double dz = player.posZ - (blockZ + 0.5D);
            double distanceSq = dx * dx + dy * dy + dz * dz;
            if (!LoopRules.humContinues(
                settingsOn(mc),
                chunkLoaded(world, blockX, blockZ),
                active(world, blockX, blockY, blockZ),
                distanceSq)) {
                haltNow();
            }
        }

        void haltNow() {
            halt();
        }
    }
}
