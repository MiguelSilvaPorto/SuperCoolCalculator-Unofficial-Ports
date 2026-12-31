package io.github.miguelsilvaporto.sccport.distributor;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.netty.buffer.ByteBuf;

/** Client-to-server Stellar Distributor window action. */
public final class DistributorActionMessage implements IMessage {

    private int x;
    private int y;
    private int z;
    private int action;
    private int a;
    private int b;
    private boolean valid = true;

    public DistributorActionMessage() {}

    public DistributorActionMessage(int x, int y, int z, int action, int a, int b) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.action = action;
        this.a = a;
        this.b = b;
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

    public int action() {
        return action;
    }

    public int a() {
        return a;
    }

    public int b() {
        return b;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() != 21) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            action = buf.readUnsignedByte();
            a = buf.readInt();
            b = buf.readInt();
            if (buf.readableBytes() != 0) {
                valid = false;
            }
        } catch (Throwable error) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeByte(action & 0xFF);
        buf.writeInt(a);
        buf.writeInt(b);
    }

    public static final class Handler implements IMessageHandler<DistributorActionMessage, IMessage> {

        @Override
        public IMessage onMessage(DistributorActionMessage message, MessageContext ctx) {
            try {
                if (message == null || !message.valid || ctx == null || ctx.side != Side.SERVER) {
                    return null;
                }
                EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                if (player == null || player.worldObj == null) {
                    return null;
                }
                World world = player.worldObj;
                if (!world.blockExists(message.x, message.y, message.z)
                    || player.getDistanceSq(message.x + 0.5D, message.y + 0.5D, message.z + 0.5D) > 64.0D) {
                    return null;
                }
                TileEntity tile = world.getTileEntity(message.x, message.y, message.z);
                if (!(tile instanceof TileEntityStellarDistributor)) {
                    return null;
                }
                if (!SccSecurity.check(player, world, message.x, message.y, message.z, SccSecurity.Right.BUILD)) {
                    return null;
                }
                if (player.openContainer instanceof DistributorContainer) {
                    DistributorContainer container = (DistributorContainer) player.openContainer;
                    if (container.isFor(message.x, message.y, message.z)) {
                        container.handleAction(player, message.action, message.a, message.b);
                    }
                }
            } catch (Throwable ignored) {
                // A stale or forged window action must never disconnect the player.
            }
            return null;
        }
    }
}
