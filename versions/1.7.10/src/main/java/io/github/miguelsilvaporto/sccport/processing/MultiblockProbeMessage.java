/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client to server look-at probe for the multiblock part number HUD.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.netty.buffer.ByteBuf;

/** Asks the server which role and number the looked-at block has in its multiblock. */
public final class MultiblockProbeMessage implements IMessage {

    private int x;
    private int y;
    private int z;
    private boolean valid = true;

    public MultiblockProbeMessage() {}

    public MultiblockProbeMessage(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
    }

    public boolean isValid() {
        return valid;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    public static final class Handler implements IMessageHandler<MultiblockProbeMessage, IMessage> {

        @Override
        public IMessage onMessage(MultiblockProbeMessage message, MessageContext ctx) {
            try {
                if (message == null || !message.valid || ctx == null || ctx.getServerHandler() == null) {
                    return null;
                }
                EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                if (player == null || player.worldObj == null) {
                    return null;
                }
                if (!MultiblockProbe.isProbeTool(player.getCurrentEquippedItem())) {
                    return null;
                }
                World world = player.worldObj;
                if (!world.blockExists(message.x, message.y, message.z)) {
                    return null;
                }
                if (player.getDistanceSq(message.x + 0.5D, message.y + 0.5D, message.z + 0.5D) > 64.0D) {
                    return null;
                }
                if (!SccSecurity.checkNear(player, world, message.x, message.y, message.z, SccSecurity.Right.BUILD)) {
                    return null;
                }
                MultiblockProbe.Result result = MultiblockProbe.resolve(world, message.x, message.y, message.z);
                if (result == null) {
                    // An empty answer clears the number of a hatch that stood here before.
                    result = new MultiblockProbe.Result("", 0, "");
                }
                int dimension = world.provider == null ? 0 : world.provider.dimensionId;
                ProcessingNetwork.sendProbeReply(
                    player,
                    dimension,
                    message.x,
                    message.y,
                    message.z,
                    result.roleId,
                    result.number,
                    result.stateKey);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                    "Multiblock probe request failed",
                    ignored);
                // a foreign machine must never break the connection
            }
            return null;
        }
    }
}
