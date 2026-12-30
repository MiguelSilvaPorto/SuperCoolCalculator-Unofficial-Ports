/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network messages of the cosmos package (1.7.10 FML SimpleNetworkWrapper).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;

/** All client/server messages of the cosmos package on one channel. */
public final class CosmosNetwork {

    public static final int REQUEST_STAR_LOG = 0;
    public static final int REQUEST_STAR_STATS = 1;
    public static final int REQUEST_OBSERVATORY = 2;

    private static SimpleNetworkWrapper channel;

    private CosmosNetwork() {}

    public static synchronized void init() {
        if (channel != null) {
            return;
        }
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("scc_cosmos");
        channel.registerMessage(ActionMessage.Handler.class, ActionMessage.class, 0, Side.SERVER);
        channel.registerMessage(RequestMessage.Handler.class, RequestMessage.class, 1, Side.SERVER);
        channel.registerMessage(StarSyncMessage.Handler.class, StarSyncMessage.class, 2, Side.CLIENT);
        channel.registerMessage(ObservatoryMessage.Handler.class, ObservatoryMessage.class, 3, Side.CLIENT);
        channel.registerMessage(OrbitSyncMessage.Handler.class, OrbitSyncMessage.class, 4, Side.CLIENT);
    }

    public static void sendAction(int x, int y, int z, int action, int arg) {
        if (channel != null) {
            channel.sendToServer(new ActionMessage(x, y, z, action, arg));
        }
    }

    public static void sendRequest(int kind, int x, int y, int z, int arg) {
        if (channel != null) {
            channel.sendToServer(new RequestMessage(kind, x, y, z, arg));
        }
    }

    public static void sendStarLog(EntityPlayer player, String log, String fresh) {
        if (player instanceof EntityPlayerMP) {
            sendStarSync((EntityPlayerMP) player, log, null, fresh == null ? "" : fresh);
        }
    }

    public static void sendStarStats(EntityPlayer player, String stats) {
        if (player instanceof EntityPlayerMP) {
            sendStarSync((EntityPlayerMP) player, null, stats, "");
        }
    }

    private static void sendStarSync(EntityPlayerMP player, String log, String stats, String fresh) {
        if (channel != null && player != null) {
            channel.sendTo(new StarSyncMessage(log, stats, fresh), player);
        }
    }

    public static void sendObservatory(EntityPlayer player, int x, int y, int z, int window, NBTTagCompound data) {
        if (channel != null && player instanceof EntityPlayerMP) {
            channel.sendTo(new ObservatoryMessage(x, y, z, window, data), (EntityPlayerMP) player);
        }
    }

    public static void sendOrbit(EntityPlayer player, int entityId, int packed) {
        if (channel != null && player instanceof EntityPlayerMP) {
            channel.sendTo(new OrbitSyncMessage(entityId, packed), (EntityPlayerMP) player);
        }
    }

    /** Pack up to six roles (0..7, -1 empty) into one int. */
    public static int packRing(int[] roles) {
        int packed = 0;
        int count = roles == null ? 0 : Math.min(6, roles.length);
        for (int i = 0; i < 6; i++) {
            int value = i < count && roles[i] >= 0 && roles[i] < 8 ? roles[i] : 15;
            packed |= (value & 0xF) << (i * 4);
        }
        packed |= (count & 0xF) << 24;
        return packed;
    }

    public static int[] unpackRing(int packed) {
        int count = (packed >>> 24) & 0xF;
        count = Math.max(0, Math.min(6, count));
        int[] roles = new int[count];
        for (int i = 0; i < count; i++) {
            int value = (packed >>> (i * 4)) & 0xF;
            roles[i] = value < 8 ? value : -1;
        }
        return roles;
    }

    public static final class ActionMessage implements IMessage {

        public int x;
        public int y;
        public int z;
        public int action;
        public int arg;

        public ActionMessage() {}

        public ActionMessage(int x, int y, int z, int action, int arg) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.action = action;
            this.arg = arg;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            if (buf == null || buf.readableBytes() < 20) {
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            action = buf.readInt();
            arg = buf.readInt();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(x);
            buf.writeInt(y);
            buf.writeInt(z);
            buf.writeInt(action);
            buf.writeInt(arg);
        }

        public static final class Handler implements IMessageHandler<ActionMessage, IMessage> {

            @Override
            public IMessage onMessage(ActionMessage message, MessageContext ctx) {
                if (message == null || ctx == null || ctx.side != Side.SERVER || ctx.getServerHandler() == null) {
                    return null;
                }
                EntityPlayer player = ctx.getServerHandler().playerEntity;
                if (player instanceof EntityPlayerMP) {
                    CosmosActions.handleAction(
                        (EntityPlayerMP) player,
                        message.x,
                        message.y,
                        message.z,
                        message.action,
                        message.arg);
                }
                return null;
            }
        }
    }

    public static final class RequestMessage implements IMessage {

        public int kind;
        public int x;
        public int y;
        public int z;
        public int arg;

        public RequestMessage() {}

        public RequestMessage(int kind, int x, int y, int z, int arg) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.z = z;
            this.arg = arg;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            if (buf == null || buf.readableBytes() < 20) {
                return;
            }
            kind = buf.readInt();
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            arg = buf.readInt();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(kind);
            buf.writeInt(x);
            buf.writeInt(y);
            buf.writeInt(z);
            buf.writeInt(arg);
        }

        public static final class Handler implements IMessageHandler<RequestMessage, IMessage> {

            @Override
            public IMessage onMessage(RequestMessage message, MessageContext ctx) {
                if (message == null || ctx == null || ctx.side != Side.SERVER || ctx.getServerHandler() == null) {
                    return null;
                }
                EntityPlayer player = ctx.getServerHandler().playerEntity;
                if (!(player instanceof EntityPlayerMP)) {
                    return null;
                }
                EntityPlayerMP serverPlayer = (EntityPlayerMP) player;
                try {
                    if (message.kind == REQUEST_STAR_LOG) {
                        StarLog.sync(serverPlayer, "");
                    } else if (message.kind == REQUEST_STAR_STATS) {
                        StarStats.send(serverPlayer);
                    } else if (message.kind == REQUEST_OBSERVATORY) {
                        CosmosActions
                            .handleObservatoryRequest(serverPlayer, message.x, message.y, message.z, message.arg);
                    }
                } catch (Throwable ignored) {
                    // A broken request must never disconnect the player.
                }
                return null;
            }
        }
    }

    public static final class StarSyncMessage implements IMessage {

        public String log;
        public String stats;
        public String fresh;

        public StarSyncMessage() {}

        public StarSyncMessage(String log, String stats, String fresh) {
            this.log = log;
            this.stats = stats;
            this.fresh = fresh == null ? "" : fresh;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            log = readString(buf, 16384);
            stats = readString(buf, 16384);
            fresh = readString(buf, 128);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            writeString(buf, log);
            writeString(buf, stats);
            writeString(buf, fresh);
        }

        public static final class Handler implements IMessageHandler<StarSyncMessage, IMessage> {

            @Override
            public IMessage onMessage(StarSyncMessage message, MessageContext ctx) {
                if (message != null && ctx != null && ctx.side == Side.CLIENT) {
                    CosmosMod.proxy.receiveStarSync(message.log, message.stats, message.fresh);
                }
                return null;
            }
        }
    }

    public static final class ObservatoryMessage implements IMessage {

        public int x;
        public int y;
        public int z;
        public int window;
        public NBTTagCompound data;

        public ObservatoryMessage() {}

        public ObservatoryMessage(int x, int y, int z, int window, NBTTagCompound data) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.window = window;
            this.data = data == null ? new NBTTagCompound() : data;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            if (buf == null || buf.readableBytes() < 16) {
                data = new NBTTagCompound();
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            window = buf.readInt();
            NBTTagCompound tag = ByteBufUtils.readTag(buf);
            data = tag == null ? new NBTTagCompound() : tag;
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(x);
            buf.writeInt(y);
            buf.writeInt(z);
            buf.writeInt(window);
            ByteBufUtils.writeTag(buf, data == null ? new NBTTagCompound() : data);
        }

        public static final class Handler implements IMessageHandler<ObservatoryMessage, IMessage> {

            @Override
            public IMessage onMessage(ObservatoryMessage message, MessageContext ctx) {
                if (message != null && ctx != null && ctx.side == Side.CLIENT) {
                    CosmosMod.proxy.receiveObservatory(message.x, message.y, message.z, message.window, message.data);
                }
                return null;
            }
        }
    }

    public static final class OrbitSyncMessage implements IMessage {

        public int entityId;
        public int packed;

        public OrbitSyncMessage() {}

        public OrbitSyncMessage(int entityId, int packed) {
            this.entityId = entityId;
            this.packed = packed;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            if (buf == null || buf.readableBytes() < 8) {
                return;
            }
            entityId = buf.readInt();
            packed = buf.readInt();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(entityId);
            buf.writeInt(packed);
        }

        public static final class Handler implements IMessageHandler<OrbitSyncMessage, IMessage> {

            @Override
            public IMessage onMessage(OrbitSyncMessage message, MessageContext ctx) {
                if (message != null && ctx != null && ctx.side == Side.CLIENT) {
                    CosmosMod.proxy.receiveOrbit(message.entityId, message.packed);
                }
                return null;
            }
        }
    }

    static String readString(ByteBuf buf, int max) {
        if (buf == null || buf.readableBytes() < 2) {
            return "";
        }
        int length = Math.min(max, buf.readUnsignedShort());
        if (buf.readableBytes() < length * 2) {
            return "";
        }
        StringBuilder builder = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            builder.append(buf.readChar());
        }
        return builder.toString();
    }

    static void writeString(ByteBuf buf, String text) {
        String value = text == null ? "" : text;
        int length = Math.min(16384, value.length());
        buf.writeShort(length);
        for (int i = 0; i < length; i++) {
            buf.writeChar(value.charAt(i));
        }
    }

    static UUID uuidOrNull(String text) {
        try {
            return text == null || text.length() < 32 ? null : UUID.fromString(text);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
