/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT), network/LocateSearchPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.network;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.netty.buffer.ByteBuf;

/** Asks where these items are stored. */
public final class LocateMessage implements IMessage {

    public static final int MAX_KEYS = 256;
    /** The game refuses larger messages from a client. */
    static final int MAX_BYTES = 24000;

    private int x;
    private int y;
    private int z;
    private final Set<ItemKey> keys = new HashSet<ItemKey>();
    private List<ItemKey> wanted;
    private boolean valid = true;

    public LocateMessage() {}

    public LocateMessage(int x, int y, int z, List<ItemKey> wanted) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.wanted = wanted;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        int sent = 0;
        for (ItemKey key : wanted) {
            if (sent >= MAX_KEYS) {
                break;
            }
            int before = buf.writerIndex();
            NBTTagCompound tag = key.getTag();
            buf.writeBoolean(true);
            buf.writeInt(Item.getIdFromItem(key.getItem()));
            buf.writeInt(key.getDamage());
            buf.writeBoolean(tag != null);
            if (tag != null) {
                ByteBufUtils.writeTag(buf, tag);
            }
            if (buf.writerIndex() > MAX_BYTES) {
                buf.writerIndex(before);
                continue;
            }
            sent++;
        }
        buf.writeBoolean(false);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            while (buf.readBoolean()) {
                if (keys.size() >= MAX_KEYS) {
                    valid = false;
                    return;
                }
                Item item = Item.getItemById(buf.readInt());
                int damage = buf.readInt();
                NBTTagCompound tag = buf.readBoolean() ? ByteBufUtils.readTag(buf) : null;
                if (item != null) {
                    ItemStack stack = new ItemStack(item, 1, damage);
                    stack.stackTagCompound = tag;
                    keys.add(ItemKey.of(stack));
                }
            }
        } catch (RuntimeException broken) {
            valid = false;
        }
    }

    Set<ItemKey> keys() {
        return keys;
    }

    boolean isValid() {
        return valid;
    }

    public static final class Handler implements IMessageHandler<LocateMessage, IMessage> {

        @Override
        public IMessage onMessage(LocateMessage message, MessageContext ctx) {
            if (message == null || !message.valid || message.keys.isEmpty() || ctx == null || ctx.side != Side.SERVER) {
                return null;
            }
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || !(player.openContainer instanceof ContainerTerminal)) {
                return null;
            }
            ContainerTerminal container = (ContainerTerminal) player.openContainer;
            World world = container.getWorld();
            if (!container.isServerSide() || world == null
                || container.getX() != message.x
                || container.getY() != message.y
                || container.getZ() != message.z
                || !container.allowRequest()
                || !container.canInteractWith(player)) {
                return null;
            }
            try {
                return new LocateReplyMessage(
                    NetworkCache.view(world, message.x, message.y, message.z)
                        .locate(message.keys));
            } catch (RuntimeException failure) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.TERMINAL,
                    "The search in the world failed",
                    failure);
                return null;
            }
        }
    }
}
