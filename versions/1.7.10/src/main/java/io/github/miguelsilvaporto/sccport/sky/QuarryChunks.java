/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Chunks a Star Quarry keeps loaded, after network/QuarryChunks.java of Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.ForgeChunkManager.Ticket;
import net.minecraftforge.common.ForgeChunkManager.Type;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;

/**
 * A running quarry holds its own chunk and the one it digs in, lets go of the latter as soon as it is empty and takes
 * the next, so an area of any size gets done with nobody near. Land nobody has seen yet is made first, together with
 * the eight chunks around it: only then the game and other mods have put their ores into it.
 */
public final class QuarryChunks implements ForgeChunkManager.LoadingCallback {

    /** So long after the last sign of its quarry a chunk is let go. */
    private static final int STALE = 60;
    /** A quarry of the saved world has this long to show that it still runs. */
    private static final int WAKE = 400;
    /** A chunk that is read beside the game is asked for again after this time, and then read at once. */
    private static final int PATIENCE = 100;
    private static final int AROUND = 8;

    private static final Runnable NOTHING = new Runnable() {

        @Override
        public void run() {}
    };

    private static final class Held {

        final int x;
        final int y;
        final int z;
        Ticket ticket;
        boolean self;
        long selfUntil;
        long workUntil;
        /** The chunks it digs in, the one used last at the end. */
        final LinkedHashMap<ChunkCoordIntPair, Boolean> work = new LinkedHashMap<ChunkCoordIntPair, Boolean>(
            16,
            0.75F,
            true);
        final Map<ChunkCoordIntPair, Long> asked = new HashMap<ChunkCoordIntPair, Long>();

        Held(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        ChunkCoordIntPair own() {
            return new ChunkCoordIntPair(x >> 4, z >> 4);
        }
    }

    private static final Map<World, Map<String, Held>> HELD = new WeakHashMap<World, Map<String, Held>>();
    private static Object mod;

    private QuarryChunks() {}

    public static void register(Object owner) {
        mod = owner;
        QuarryChunks chunks = new QuarryChunks();
        ForgeChunkManager.setForcedChunkLoadingCallback(owner, chunks);
        FMLCommonHandler.instance()
            .bus()
            .register(chunks);
    }

    /** The server stopped; its worlds keep their tickets in their own files. */
    public static void clear() {
        HELD.clear();
    }

    private static String key(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    private static Held held(World world, int x, int y, int z) {
        Map<String, Held> all = HELD.get(world);
        if (all == null) {
            all = new HashMap<String, Held>();
            HELD.put(world, all);
        }
        Held held = all.get(key(x, y, z));
        if (held == null) {
            held = new Held(x, y, z);
            all.put(key(x, y, z), held);
        }
        return held;
    }

    private static boolean ticket(World world, Held held) {
        if (held.ticket == null && mod != null) {
            held.ticket = ForgeChunkManager.requestTicket(mod, world, Type.NORMAL);
            if (held.ticket != null) {
                NBTTagCompound tag = held.ticket.getModData();
                tag.setInteger("x", held.x);
                tag.setInteger("y", held.y);
                tag.setInteger("z", held.z);
            }
        }
        return held.ticket != null;
    }

    /** Called about once a second while the quarry runs. */
    public static void holdSelf(World world, int x, int y, int z) {
        if (!ControllerConfig.get()
            .quarryLoadsOwnChunk()) {
            return;
        }
        Held held = held(world, x, y, z);
        held.selfUntil = world.getTotalWorldTime() + STALE;
        if (!held.self && ticket(world, held)) {
            held.self = true;
            ForgeChunkManager.forceChunk(held.ticket, held.own());
        }
    }

    /** Null when this chunk can be dug in now, otherwise why not; it is then on its way. */
    public static String reach(World world, int x, int y, int z, int chunkX, int chunkZ, int most) {
        boolean there = loaded(world, chunkX, chunkZ);
        if (chunkX == x >> 4 && chunkZ == z >> 4 && there) {
            return null;
        }
        if (!(world instanceof WorldServer) || !ControllerConfig.get()
            .quarryLoadsWorkChunk()) {
            return there ? null : "unloaded";
        }
        Held held = held(world, x, y, z);
        long now = world.getTotalWorldTime();
        held.workUntil = now + STALE;
        if (!ticket(world, held)) {
            return there ? null : "unloaded";
        }
        boolean ready = take((WorldServer) world, held, chunkX, chunkZ, now);
        int room = most;
        if (ready && !world.getChunkFromChunkCoords(chunkX, chunkZ).isTerrainPopulated) {
            room += AROUND;
            for (int i = 0; i < 9 && ready; i++) {
                ready = take((WorldServer) world, held, chunkX + i % 3 - 1, chunkZ + i / 3 - 1, now);
            }
            // The one it digs in stays the last that is let go.
            held.work.get(new ChunkCoordIntPair(chunkX, chunkZ));
        }
        Iterator<ChunkCoordIntPair> eldest = new ArrayList<ChunkCoordIntPair>(held.work.keySet()).iterator();
        while (held.work.size() > room && eldest.hasNext()) {
            drop(world, held, eldest.next());
        }
        return ready ? null : "loading";
    }

    private static boolean loaded(World world, int chunkX, int chunkZ) {
        return world.getChunkProvider()
            .chunkExists(chunkX, chunkZ);
    }

    /** True when the chunk is there and held; a missing one is asked for, one at a time. */
    private static boolean take(WorldServer world, Held held, int chunkX, int chunkZ, long now) {
        ChunkCoordIntPair chunk = new ChunkCoordIntPair(chunkX, chunkZ);
        if (!loaded(world, chunkX, chunkZ)) {
            ChunkProviderServer provider = world.theChunkProviderServer;
            Long since = held.asked.get(chunk);
            if (since == null) {
                held.asked.put(chunk, Long.valueOf(now));
                provider.loadChunk(chunkX, chunkZ, NOTHING);
            } else if (now - since.longValue() > PATIENCE || now < since.longValue()) {
                provider.loadChunk(chunkX, chunkZ);
            }
            if (!loaded(world, chunkX, chunkZ)) {
                return false;
            }
        }
        held.asked.remove(chunk);
        if (held.work.get(chunk) == null) {
            held.work.put(chunk, Boolean.TRUE);
            if (!chunk.equals(held.own())) {
                ForgeChunkManager.forceChunk(held.ticket, chunk);
            }
        }
        return true;
    }

    private static void drop(World world, Held held, ChunkCoordIntPair chunk) {
        held.work.remove(chunk);
        if (!chunk.equals(held.own())) {
            letGo(world, held, chunk);
        }
    }

    private static void letGo(World world, Held held, ChunkCoordIntPair chunk) {
        if (held.ticket != null) {
            ForgeChunkManager.unforceChunk(held.ticket, chunk);
        }
        // The game only unloads a chunk when a player walks away from it, and nobody ever was at this one.
        if (world instanceof WorldServer && loaded(world, chunk.chunkXPos, chunk.chunkZPos)
            && !world.getPersistentChunks()
                .containsKey(chunk)
            && !((WorldServer) world).getPlayerManager()
                .func_152621_a(chunk.chunkXPos, chunk.chunkZPos)) {
            ((WorldServer) world).theChunkProviderServer.unloadChunksIfNotNearSpawn(chunk.chunkXPos, chunk.chunkZPos);
        }
    }

    private static void dropWork(World world, Held held) {
        for (ChunkCoordIntPair chunk : new ArrayList<ChunkCoordIntPair>(held.work.keySet())) {
            drop(world, held, chunk);
        }
        held.asked.clear();
    }

    private static void dropSelf(World world, Held held) {
        if (held.self) {
            held.self = false;
            letGo(world, held, held.own());
        }
    }

    private static void dropTicket(Held held) {
        if (held.ticket != null) {
            ForgeChunkManager.releaseTicket(held.ticket);
            held.ticket = null;
        }
    }

    /** The quarry is gone. */
    public static void release(World world, int x, int y, int z) {
        Map<String, Held> all = HELD.get(world);
        Held held = all == null ? null : all.remove(key(x, y, z));
        if (held != null) {
            dropWork(world, held);
            dropSelf(world, held);
            dropTicket(held);
        }
    }

    /** How many chunks this quarry holds now, its own included. */
    public static int count(World world, int x, int y, int z) {
        Map<String, Held> all = HELD.get(world);
        Held held = all == null ? null : all.get(key(x, y, z));
        return held == null || held.ticket == null ? 0
            : held.ticket.getChunkList()
                .size();
    }

    /** After a restart every quarry that was at work gets its own chunk back and goes on by itself. */
    @Override
    public void ticketsLoaded(List<Ticket> tickets, World world) {
        for (Ticket ticket : tickets) {
            NBTTagCompound tag = ticket.getModData();
            if (!tag.hasKey("x")) {
                ForgeChunkManager.releaseTicket(ticket);
                continue;
            }
            Held held = held(world, tag.getInteger("x"), tag.getInteger("y"), tag.getInteger("z"));
            if (held.ticket != null) {
                ForgeChunkManager.releaseTicket(ticket);
                continue;
            }
            held.ticket = ticket;
            held.self = true;
            held.selfUntil = world.getTotalWorldTime() + WAKE;
            ForgeChunkManager.forceChunk(ticket, held.own());
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote || event.world.getTotalWorldTime() % 20L != 0L) {
            return;
        }
        World world = event.world;
        Map<String, Held> all = HELD.get(world);
        if (all == null || all.isEmpty()) {
            return;
        }
        long now = world.getTotalWorldTime();
        for (Held held : new ArrayList<Held>(all.values())) {
            try {
                if (now > held.workUntil) {
                    dropWork(world, held);
                }
                if (now > held.selfUntil) {
                    dropSelf(world, held);
                } else if (held.self && world instanceof WorldServer && !loaded(world, held.x >> 4, held.z >> 4)) {
                    // Asking the world for it gives an empty chunk on servers that only load for players.
                    ((WorldServer) world).theChunkProviderServer.loadChunk(held.x >> 4, held.z >> 4);
                }
                if (!held.self && held.work.isEmpty()) {
                    dropTicket(held);
                    all.remove(key(held.x, held.y, held.z));
                }
            } catch (RuntimeException error) {
                SccLog.warning(SccLog.Part.PROCESSING, "Star Quarry could not let go of its chunks", error);
            }
        }
    }
}
