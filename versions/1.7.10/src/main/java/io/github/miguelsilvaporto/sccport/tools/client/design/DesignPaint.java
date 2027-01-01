package io.github.miguelsilvaporto.sccport.tools.client.design;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.world.World;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.tools.BlockDesigns;
import io.github.miguelsilvaporto.sccport.tools.BlockDesignsMessage;

/**
 * Which blocks are painted, and the design of the block that is being drawn right now. The textures of this mod look
 * at it and give the painted picture instead of their own, so no renderer needs to know about designs.
 */
@SideOnly(Side.CLIENT)
public final class DesignPaint {

    /** Dimension, then chunk, then place in the chunk. Replaced as a whole, other threads may read it. */
    private static volatile Map<Integer, Map<Long, Map<Integer, BlockDesigns.Mark>>> marks = new HashMap<Integer, Map<Long, Map<Integer, BlockDesigns.Mark>>>();
    private static volatile boolean any;

    private static final class Drawing {

        String design;
        int depth;
    }

    private static final ThreadLocal<Drawing> DRAWING = new ThreadLocal<Drawing>() {

        @Override
        protected Drawing initialValue() {
            return new Drawing();
        }
    };

    private static long chunkKey(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
    }

    public static void start(Block block, int x, int y, int z) {
        if (!any) {
            return;
        }
        Drawing drawing = DRAWING.get();
        if (drawing.depth++ > 0) {
            return;
        }
        drawing.design = null;
        World world = Minecraft.getMinecraft().theWorld;
        if (world == null) {
            return;
        }
        Map<Long, Map<Integer, BlockDesigns.Mark>> chunks = marks.get(world.provider.dimensionId);
        Map<Integer, BlockDesigns.Mark> chunk = chunks == null ? null : chunks.get(chunkKey(x >> 4, z >> 4));
        BlockDesigns.Mark mark = chunk == null ? null : chunk.get(BlockDesigns.placeKey(x, y, z));
        if (mark != null && mark.matches(block)) {
            drawing.design = mark.design;
        }
    }

    public static void end() {
        if (!any) {
            return;
        }
        Drawing drawing = DRAWING.get();
        if (drawing.depth > 0 && --drawing.depth == 0) {
            drawing.design = null;
        }
    }

    /** The design of the block being drawn, or null. */
    static String current() {
        return any ? DRAWING.get().design : null;
    }

    public static void receive(BlockDesignsMessage message) {
        Map<Integer, Map<Long, Map<Integer, BlockDesigns.Mark>>> all = new HashMap<Integer, Map<Long, Map<Integer, BlockDesigns.Mark>>>(
            marks);
        Map<Long, Map<Integer, BlockDesigns.Mark>> chunks = new HashMap<Long, Map<Integer, BlockDesigns.Mark>>();
        if (all.get(message.dimension) != null) {
            chunks.putAll(all.get(message.dimension));
        }
        long key = chunkKey(message.chunkX, message.chunkZ);
        Map<Integer, BlockDesigns.Mark> before = chunks.remove(key);
        if (!message.marks.isEmpty()) {
            chunks.put(key, message.marks);
        }
        all.put(message.dimension, chunks);
        take(all);
        World world = Minecraft.getMinecraft().theWorld;
        if (world == null || world.provider.dimensionId != message.dimension) {
            return;
        }
        Set<Integer> changed = new HashSet<Integer>(message.marks.keySet());
        if (before != null) {
            changed.addAll(before.keySet());
        }
        for (int place : changed) {
            world.markBlockForUpdate(
                (message.chunkX << 4) + (place & 15),
                place >> 8,
                (message.chunkZ << 4) + (place >> 4 & 15));
        }
    }

    private static void take(Map<Integer, Map<Long, Map<Integer, BlockDesigns.Mark>>> all) {
        boolean painted = false;
        for (Map<Long, Map<Integer, BlockDesigns.Mark>> chunks : all.values()) {
            painted |= !chunks.isEmpty();
        }
        marks = all;
        any = painted;
    }

    @SubscribeEvent
    public void unload(WorldEvent.Unload event) {
        if (event.world.isRemote && marks.containsKey(event.world.provider.dimensionId)) {
            Map<Integer, Map<Long, Map<Integer, BlockDesigns.Mark>>> all = new HashMap<Integer, Map<Long, Map<Integer, BlockDesigns.Mark>>>(
                marks);
            all.remove(event.world.provider.dimensionId);
            take(all);
        }
    }

    @SubscribeEvent
    public void unload(ChunkEvent.Unload event) {
        if (!event.world.isRemote || !any) {
            return;
        }
        Map<Long, Map<Integer, BlockDesigns.Mark>> chunks = marks.get(event.world.provider.dimensionId);
        long key = chunkKey(event.getChunk().xPosition, event.getChunk().zPosition);
        if (chunks != null && chunks.containsKey(key)) {
            Map<Integer, Map<Long, Map<Integer, BlockDesigns.Mark>>> all = new HashMap<Integer, Map<Long, Map<Integer, BlockDesigns.Mark>>>(
                marks);
            Map<Long, Map<Integer, BlockDesigns.Mark>> left = new HashMap<Long, Map<Integer, BlockDesigns.Mark>>(
                chunks);
            left.remove(key);
            all.put(event.world.provider.dimensionId, left);
            take(all);
        }
    }
}
