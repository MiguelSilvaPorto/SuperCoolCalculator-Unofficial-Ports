/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT), network/LocateResultPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.network;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.WorldStorageWorld;
import io.netty.buffer.ByteBuf;

/** The storages that hold what was looked for. */
public final class LocateReplyMessage implements IMessage {

    public static final int MAX_SPOTS = 64;

    public static final class Spot {

        public final int dimension;
        public final int x;
        public final int y;
        public final int z;
        public final long count;
        public final int block;
        public final int meta;

        public Spot(int dimension, int x, int y, int z, long count, int block, int meta) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.count = count;
            this.block = block;
            this.meta = meta;
        }
    }

    private long total;
    private int places;
    private final List<Spot> spots = new ArrayList<Spot>();
    private boolean valid = true;

    public LocateReplyMessage() {}

    LocateReplyMessage(List<NetworkView.Place> found) {
        places = found.size();
        for (NetworkView.Place place : found) {
            total += place.count;
            if (spots.size() >= MAX_SPOTS) {
                continue;
            }
            ConnectorRef at = place.storage;
            int block = 0;
            int meta = 0;
            if (at.world() instanceof WorldStorageWorld) {
                World world = ((WorldStorageWorld) at.world()).world();
                block = Block.getIdFromBlock(world.getBlock(at.targetX(), at.targetY(), at.targetZ()));
                meta = world.getBlockMetadata(at.targetX(), at.targetY(), at.targetZ());
            }
            spots.add(
                new Spot(
                    at.world()
                        .dimension(),
                    at.targetX(),
                    at.targetY(),
                    at.targetZ(),
                    place.count,
                    block,
                    meta));
        }
    }

    LocateReplyMessage(long total, int places, List<Spot> spots) {
        this.total = total;
        this.places = places;
        this.spots.addAll(spots);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(total);
        buf.writeInt(places);
        buf.writeByte(spots.size());
        for (Spot spot : spots) {
            buf.writeInt(spot.dimension);
            buf.writeInt(spot.x);
            buf.writeInt(spot.y);
            buf.writeInt(spot.z);
            buf.writeLong(spot.count);
            buf.writeInt(spot.block);
            buf.writeByte(spot.meta);
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            total = buf.readLong();
            places = buf.readInt();
            int size = buf.readUnsignedByte();
            if (size > MAX_SPOTS) {
                valid = false;
                return;
            }
            for (int i = 0; i < size; i++) {
                spots.add(
                    new Spot(
                        buf.readInt(),
                        buf.readInt(),
                        buf.readInt(),
                        buf.readInt(),
                        buf.readLong(),
                        buf.readInt(),
                        buf.readUnsignedByte()));
            }
        } catch (RuntimeException broken) {
            valid = false;
        }
    }

    public boolean isValid() {
        return valid;
    }

    public long total() {
        return total;
    }

    public int places() {
        return places;
    }

    public List<Spot> spots() {
        return spots;
    }

    public static final class Handler implements IMessageHandler<LocateReplyMessage, IMessage> {

        @Override
        public IMessage onMessage(LocateReplyMessage message, MessageContext ctx) {
            if (message != null && message.valid) {
                SccPort.proxy.handleLocate(message);
            }
            return null;
        }
    }
}
