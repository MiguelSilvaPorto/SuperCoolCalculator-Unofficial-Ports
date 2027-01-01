package io.github.miguelsilvaporto.sccport.tag;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.netty.buffer.ByteBuf;

/** Network channel for network-tag editor/view messages; both ways in parts, a list can be long. */
public final class TagNetwork {

    public static final String CHANNEL = "scc_tags";

    private static SimpleNetworkWrapper channel;

    private TagNetwork() {}

    public static void init() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        channel.registerMessage(ServerHandler.class, TagParts.ToServer.class, 0, Side.SERVER);
        channel.registerMessage(ClientHandler.class, TagParts.ToClient.class, 1, Side.CLIENT);
    }

    /** False when the tags are too long to be sent. */
    public static boolean sendAction(TagActionMessage message) {
        if (channel == null || message == null) {
            return true;
        }
        List<TagParts.Part> parts = TagParts.cut(message, true);
        for (TagParts.Part part : parts) {
            channel.sendToServer(part);
        }
        return !parts.isEmpty();
    }

    public static void sendView(EntityPlayerMP player, TagViewMessage message) {
        if (channel == null || player == null || message == null) {
            return;
        }
        for (TagParts.Part part : TagParts.cut(message, false)) {
            channel.sendTo(part, player);
        }
    }

    public static final class ServerHandler implements IMessageHandler<TagParts.ToServer, IMessage> {

        private final Map<EntityPlayerMP, TagParts> open = new WeakHashMap<EntityPlayerMP, TagParts>();

        @Override
        public IMessage onMessage(TagParts.ToServer part, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            ByteBuf whole;
            synchronized (open) {
                TagParts parts = open.get(player);
                if (parts == null) {
                    parts = new TagParts();
                    open.put(player, parts);
                }
                whole = parts.take(part);
            }
            if (whole != null) {
                TagActionMessage message = new TagActionMessage();
                message.fromBytes(whole);
                sendView(player, TagActionMessage.handle(message, player));
            }
            return null;
        }
    }

    public static final class ClientHandler implements IMessageHandler<TagParts.ToClient, IMessage> {

        private final TagParts parts = new TagParts();

        @Override
        public IMessage onMessage(TagParts.ToClient part, MessageContext ctx) {
            ByteBuf whole;
            synchronized (parts) {
                whole = parts.take(part);
            }
            if (whole != null) {
                TagViewMessage message = new TagViewMessage();
                message.fromBytes(whole);
                if (message.isValid()) {
                    SccPort.proxy.handleTagView(message);
                }
            }
            return null;
        }
    }
}
