/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tunnel click request adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholeOpenPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.netty.buffer.ByteBuf;

/** Client click on the tunnel above a gate base; server rechecks everything and opens the window. */
public final class WormholeOpenMessage implements IMessage {

    private int x;
    private int y;
    private int z;

    public WormholeOpenMessage() {}

    public WormholeOpenMessage(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
    }

    public static final class Handler implements IMessageHandler<WormholeOpenMessage, IMessage> {

        @Override
        public IMessage onMessage(WormholeOpenMessage message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || player.worldObj == null) {
                return null;
            }
            World world = player.worldObj;
            if (!SccSecurity.inReach(player, world, message.x, message.y, message.z)) {
                return null;
            }
            if (!world.blockExists(message.x, message.y, message.z)) {
                return null;
            }
            if (!(world.getBlock(message.x, message.y, message.z) instanceof BlockWormholeGate)
                || !BlockWormholeGate.active(world.getBlockMetadata(message.x, message.y, message.z))) {
                return null;
            }
            TileEntity tile = world.getTileEntity(message.x, message.y, message.z);
            if (!(tile instanceof TileEntityWormholeGate)) {
                return null;
            }
            double reach = 4.5D;
            try {
                reach = player.theItemInWorldManager.getBlockReachDistance();
            } catch (Throwable ignored) {
                reach = 4.5D;
            }
            Vec3 eye = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
            Vec3 centre = Vec3
                .createVectorHelper(message.x + 0.5D, message.y + WormholeRules.TUNNEL_Y, message.z + 0.5D);
            double allowed = reach + 2.5D;
            if (eye.squareDistanceTo(centre) > allowed * allowed) {
                return null;
            }
            try {
                MinecraftServer server = MinecraftServer.getServer();
                if (server != null && server.isBlockProtected(world, message.x, message.y, message.z, player)) {
                    return null;
                }
            } catch (Throwable ignored) {
                // test worlds have no spawn protection
            }
            NetworkView view = null;
            try {
                view = NetworkCache.view(world, message.x, message.y, message.z);
            } catch (Throwable ignored) {
                view = null;
            }
            if (view != null) {
                if (!SccSecurity.check(player, view, SccSecurity.Right.BUILD)) {
                    return null;
                }
            } else if (!SccSecurity.check(player, world, message.x, message.y, message.z, SccSecurity.Right.BUILD)) {
                return null;
            }
            BlockWormholeGate.openMenu(player, (TileEntityWormholeGate) tile);
            return null;
        }
    }
}
