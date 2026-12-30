package io.github.miguelsilvaporto.sccport;

import java.nio.charset.StandardCharsets;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.block.ConnectorLookup;
import io.github.miguelsilvaporto.sccport.diagnostics.SccStory;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.vault.VaultDrain;
import io.netty.buffer.ByteBuf;

/** One action from the Storage Connector screen: filter edit, flow, priorities or filter-hides. */
public class ConnectorActionMessage implements IMessage {

    private int x;
    private int y;
    private int z;
    private int encodedSide;
    private int action;
    private int value;
    private String text;

    public ConnectorActionMessage() {
        text = "";
    }

    public ConnectorActionMessage(int x, int y, int z, int encodedSide, int action, int value, String text) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.encodedSide = encodedSide;
        this.action = action;
        this.value = value;
        this.text = text == null ? "" : text;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        encodedSide = buf.readByte();
        action = buf.readByte();
        value = buf.readInt();
        int length = buf.readInt();
        byte[] bytes = new byte[Math.max(0, Math.min(length, 8000))];
        buf.readBytes(bytes);
        text = new String(bytes, StandardCharsets.UTF_8);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeByte(encodedSide);
        buf.writeByte(action);
        buf.writeInt(value);
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        buf.writeInt(bytes.length);
        buf.writeBytes(bytes);
    }

    public static class Handler implements IMessageHandler<ConnectorActionMessage, IMessage> {

        @Override
        public IMessage onMessage(ConnectorActionMessage message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || player.worldObj == null
                || !player.worldObj.blockExists(message.x, message.y, message.z)) {
                return null;
            }
            if (player.getDistanceSq(message.x + 0.5D, message.y + 0.5D, message.z + 0.5D) > 64.0D) {
                return null;
            }
            ConnectorRef ref = ConnectorLookup
                .find(player.worldObj, message.x, message.y, message.z, message.encodedSide);
            if (ref == null) {
                return null;
            }
            if (!SccSecurity.check(player, player.worldObj, message.x, message.y, message.z, SccSecurity.Right.BUILD)) {
                return null;
            }
            apply(player, ref, message);
            return null;
        }

        private static void apply(EntityPlayerMP player, ConnectorRef ref, ConnectorActionMessage message) {
            ConnectorState state = ref.state();
            boolean changed = true;
            switch (message.action) {
                case ModNetwork.ACTION_SET_FILTER:
                    state.filter()
                        .set(message.value, message.text.isEmpty() ? null : message.text);
                    break;
                case ModNetwork.ACTION_SET_BLACKLIST:
                    state.filter()
                        .setBlacklist(message.value != 0);
                    break;
                case ModNetwork.ACTION_SET_FLOW:
                    state.setFlow(ConnectorState.Flow.of(message.text));
                    break;
                case ModNetwork.ACTION_ADD_PRIORITY:
                    state.setPriority(state.priority() + message.value);
                    break;
                case ModNetwork.ACTION_ADD_TAKE_PRIORITY:
                    state.setExtractPriority(state.extractPriority() + message.value);
                    break;
                case ModNetwork.ACTION_CLEAR_TAKE_PRIORITY:
                    state.clearExtractPriority();
                    break;
                case ModNetwork.ACTION_SET_FILTER_READS:
                    state.setFilterReads(message.value != 0);
                    break;
                case ModNetwork.ACTION_DRAIN:
                    if (ref.targetsSelf()) {
                        VaultDrain.drain(player, ref);
                    }
                    changed = false;
                    break;
                default:
                    changed = false;
                    break;
            }
            if (changed) {
                if (message.action == ModNetwork.ACTION_SET_FILTER || message.action == ModNetwork.ACTION_SET_BLACKLIST
                    || message.action == ModNetwork.ACTION_SET_FILTER_READS) {
                    SccStory.recordAt(
                        player.worldObj,
                        message.x,
                        message.y,
                        message.z,
                        SccStory.Kind.FILTER_CHANGED,
                        "connector");
                }
                ref.markChanged();
            }
        }
    }
}
