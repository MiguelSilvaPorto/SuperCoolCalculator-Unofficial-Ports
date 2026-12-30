/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Rename/colour network messages adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholeRenamePayload.java and WormholeColors.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import java.nio.charset.StandardCharsets;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.netty.buffer.ByteBuf;

/** Rename or colour action from the gate window. */
public final class WormholeActionMessage implements IMessage {

    public static final int ACTION_RENAME = 1;
    public static final int ACTION_COLOR = 2;
    private static final int MAX_NAME_BYTES = 256;

    private int action;
    private int x;
    private int y;
    private int z;
    private String name = "";
    private int color;
    private boolean valid = true;

    public WormholeActionMessage() {}

    public WormholeActionMessage(int action, int x, int y, int z, String name, int color) {
        this.action = action;
        this.x = x;
        this.y = y;
        this.z = z;
        this.name = name == null ? "" : name;
        this.color = color;
    }

    public static WormholeActionMessage rename(int x, int y, int z, String name) {
        return new WormholeActionMessage(ACTION_RENAME, x, y, z, name, 0);
    }

    public static WormholeActionMessage color(int x, int y, int z, int color) {
        return new WormholeActionMessage(ACTION_COLOR, x, y, z, "", color);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() < 18) {
                valid = false;
                return;
            }
            action = buf.readByte();
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            color = buf.readInt();
            int length = buf.readInt();
            if (length < 0 || length > MAX_NAME_BYTES) {
                valid = false;
                if (buf.isReadable()) {
                    buf.skipBytes(buf.readableBytes());
                }
                return;
            }
            if (buf.readableBytes() < length) {
                valid = false;
                return;
            }
            byte[] bytes = new byte[length];
            buf.readBytes(bytes);
            name = new String(bytes, StandardCharsets.UTF_8);
        } catch (RuntimeException bad) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(action);
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(color);
        byte[] bytes = (name == null ? "" : name).getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_NAME_BYTES) {
            byte[] cut = new byte[MAX_NAME_BYTES];
            System.arraycopy(bytes, 0, cut, 0, MAX_NAME_BYTES);
            bytes = cut;
        }
        buf.writeInt(bytes.length);
        buf.writeBytes(bytes);
    }

    public static final class Handler implements IMessageHandler<WormholeActionMessage, IMessage> {

        @Override
        public IMessage onMessage(WormholeActionMessage message, MessageContext ctx) {
            if (message == null || !message.valid) {
                return null;
            }
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || player.worldObj == null) {
                return null;
            }
            World world = player.worldObj;
            if (!SccSecurity.inReach(player, world, message.x, message.y, message.z)
                || !world.blockExists(message.x, message.y, message.z)) {
                return null;
            }
            TileEntity tile = world.getTileEntity(message.x, message.y, message.z);
            if (!(tile instanceof TileEntityWormholeGate)) {
                return null;
            }
            TileEntityWormholeGate gate = (TileEntityWormholeGate) tile;
            NetworkView view = null;
            try {
                view = NetworkCache.view(world, message.x, message.y, message.z);
            } catch (Throwable ignored) {
                view = null;
            }
            if (view != null && !SccSecurity.check(player, view, SccSecurity.Right.BUILD)) {
                return null;
            }
            if (view == null
                && !SccSecurity.check(player, world, message.x, message.y, message.z, SccSecurity.Right.BUILD)) {
                return null;
            }
            if (message.action == ACTION_RENAME) {
                String clean = WormholeText.sanitizeLabel(message.name);
                gate.setLabel(clean);
                WormholeText.say(player, "scc.msg.wormhole.renamed", WormholeText.gateComponent(gate.label()));
            } else if (message.action == ACTION_COLOR) {
                gate.setPortalColor(WormholeColors.clamp(message.color));
            }
            return null;
        }
    }
}
