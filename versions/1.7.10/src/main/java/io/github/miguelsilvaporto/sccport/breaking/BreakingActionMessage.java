package io.github.miguelsilvaporto.sccport.breaking;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.netty.buffer.ByteBuf;

/** Client-to-server Breaking Calculator window action, validated on the server. */
public final class BreakingActionMessage implements IMessage {

    public static final int CYCLE_REDSTONE = 0;
    public static final int TOGGLE_KEEP_TOOL = 1;
    public static final int TOGGLE_OVERDRIVE = 2;
    public static final int SET_FILTER = 3;

    private int x;
    private int y;
    private int z;
    private int action;
    private int slot;
    private String entry;
    private boolean valid = true;

    public BreakingActionMessage() {}

    public BreakingActionMessage(int x, int y, int z, int action, int slot, String entry) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.action = action;
        this.slot = slot;
        this.entry = entry == null ? "" : entry;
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

    public int slot() {
        return slot;
    }

    public String entry() {
        return entry == null ? "" : entry;
    }

    public boolean isValid() {
        return valid;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            action = buf.readUnsignedByte();
            slot = buf.readInt();
            entry = ByteBufUtils.readUTF8String(buf);
            if (entry == null) {
                entry = "";
            }
            if (buf.readableBytes() != 0) {
                valid = false;
            }
        } catch (Throwable error) {
            valid = false;
            entry = "";
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeByte(action & 0xFF);
        buf.writeInt(slot);
        ByteBufUtils.writeUTF8String(buf, entry == null ? "" : entry);
    }

    /** Applies one validated action; never trusts client side range or entry values. */
    public boolean applyTo(TileEntityBreakingCalculator tile, EntityPlayer player) {
        if (tile == null) {
            return false;
        }
        switch (action) {
            case CYCLE_REDSTONE:
                return tile.cycleRedstone();
            case TOGGLE_KEEP_TOOL:
                return tile.toggleKeepTool();
            case TOGGLE_OVERDRIVE:
                return tile.toggleOverdrive();
            case SET_FILTER: {
                if (slot < 0 || slot >= BreakingFilters.SLOTS) {
                    return false;
                }
                String raw = entry == null ? "" : entry.trim();
                if (raw.isEmpty()) {
                    return tile.setFilterEntry(slot, null);
                }
                String normalized = BreakingFilters.normalize(raw);
                if (normalized == null) {
                    return false;
                }
                String body = ItemFilter.body(normalized);
                boolean tag = body != null && ItemFilter.tagOf(body) != null;
                if (!tag && !BreakingFilters.isBlockEntry(normalized)) {
                    if (player != null) {
                        SccNotices.actionBar(player, "scc.msg.breaking.noblock");
                    }
                    return false;
                }
                return tile.setFilterEntry(slot, normalized);
            }
            default:
                return false;
        }
    }

    public static final class Handler implements IMessageHandler<BreakingActionMessage, IMessage> {

        @Override
        public IMessage onMessage(BreakingActionMessage message, MessageContext ctx) {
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
                if (!(tile instanceof TileEntityBreakingCalculator)) {
                    return null;
                }
                if (!SccSecurity.check(player, world, message.x, message.y, message.z, SccSecurity.Right.BUILD)) {
                    return null;
                }
                BreakingActionMessage.applyOnServer(message, player, (TileEntityBreakingCalculator) tile);
            } catch (Throwable ignored) {
                // A stale or forged window action must never disconnect the player.
            }
            return null;
        }
    }

    static boolean applyOnServer(BreakingActionMessage message, EntityPlayer player,
        TileEntityBreakingCalculator tile) {
        if (message == null || tile == null) {
            return false;
        }
        boolean changed = message.applyTo(tile, player);
        if (changed && player instanceof EntityPlayerMP) {
            BreakingNetwork.sendSync((EntityPlayerMP) player, tile);
        }
        return changed;
    }
}
