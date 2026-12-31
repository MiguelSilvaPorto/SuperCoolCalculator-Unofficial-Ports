/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client to server item choice of the enchanting table / anvil station.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.netty.buffer.ByteBuf;

/** Station item field payload; the server validates reach, block, station kind and item key. */
public final class StationItemMessage implements IMessage {

    private static final int MAX_BYTES = 4096;

    private int x;
    private int y;
    private int z;
    private int field;
    private NBTTagCompound keyTag;
    private boolean valid = true;

    public StationItemMessage() {}

    public StationItemMessage(int x, int y, int z, int field, NBTTagCompound keyTag) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.field = field;
        this.keyTag = keyTag == null ? null : (NBTTagCompound) keyTag.copy();
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() > MAX_BYTES) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            field = buf.readByte();
            if (buf.readBoolean()) {
                keyTag = ByteBufUtils.readTag(buf);
                if (keyTag == null) {
                    valid = false;
                }
            } else {
                keyTag = null;
            }
            if (buf.readableBytes() > 0) {
                buf.skipBytes(buf.readableBytes());
            }
        } catch (RuntimeException error) {
            valid = false;
            keyTag = null;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeByte(field);
        buf.writeBoolean(keyTag != null);
        if (keyTag != null) {
            ByteBufUtils.writeTag(buf, keyTag);
        }
    }

    public boolean isValid() {
        return valid;
    }

    public static final class Handler implements IMessageHandler<StationItemMessage, IMessage> {

        @Override
        public IMessage onMessage(StationItemMessage message, MessageContext ctx) {
            try {
                if (message == null || !message.valid || ctx == null || ctx.getServerHandler() == null) {
                    return null;
                }
                EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                if (player == null || player.worldObj == null || player.worldObj.isRemote) {
                    return null;
                }
                World world = player.worldObj;
                if (!world.blockExists(message.x, message.y, message.z)) {
                    return null;
                }
                if (!CustomRecipeValidator.inReach(
                    player.getDistanceSq(message.x + 0.5D, message.y + 0.5D, message.z + 0.5D))) {
                    return null;
                }
                if (!(world.getBlock(message.x, message.y, message.z) instanceof BlockProcessingCalculator)) {
                    return null;
                }
                if (!SccSecurity.check(player, world, message.x, message.y, message.z, SccSecurity.Right.BUILD)) {
                    return null;
                }
                TileEntity tile = world.getTileEntity(message.x, message.y, message.z);
                if (!(tile instanceof TileEntityProcessingCalculator)) {
                    return null;
                }
                TileEntityProcessingCalculator calculator = (TileEntityProcessingCalculator) tile;
                int kind = calculator.stationKind();
                if (kind == TableStation.NONE) {
                    return null;
                }
                if (message.field != 0 && !(message.field == 1 && kind == TableStation.ANVIL)) {
                    return null;
                }
                ItemKey key = message.keyTag == null ? null : RecipeNbt.readKey(message.keyTag);
                if (message.keyTag != null && key == null) {
                    return null;
                }
                calculator.setStationItem(message.field, key);
                ProcessingNetwork.sendSync(player, calculator);
            } catch (Throwable ignored) {
                // forged station payloads must never disconnect or crash the server
            }
            return null;
        }
    }
}
