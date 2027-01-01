/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Remote view of the controller adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WirelessToolPayload.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wireless.network;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.controller.ControllerRules;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.TerminalMod;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityNetworkAntenna;
import io.github.miguelsilvaporto.sccport.wireless.WirelessAccess;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;
import io.netty.buffer.ByteBuf;

/** The state of the controller of the linked network, for a window that only shows it. */
public final class RemoteControllerMessage implements IMessage {

    public static final int OPEN = 0;
    public static final int REFRESH = 1;
    public static final int CLOSE = 2;
    /** An open window asks once a second; faster questions get no answer. */
    private static final long PAUSE = 10L;
    private static final Map<EntityPlayerMP, Long> ANSWERED = new WeakHashMap<EntityPlayerMP, Long>();

    public int kind;
    public int x;
    public int y;
    public int z;
    public NBTTagCompound state;

    public RemoteControllerMessage() {}

    private RemoteControllerMessage(int kind) {
        this.kind = kind;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        kind = buf.readByte();
        if (kind != CLOSE) {
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            state = ByteBufUtils.readTag(buf);
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(kind);
        if (kind != CLOSE) {
            buf.writeInt(x);
            buf.writeInt(y);
            buf.writeInt(z);
            ByteBufUtils.writeTag(buf, state);
        }
    }

    /** Link, range and rights are looked at again for every answer. */
    static void answer(EntityPlayerMP player, ItemStack terminal, boolean open) {
        long now = player.worldObj.getTotalWorldTime();
        Long last = ANSWERED.get(player);
        if (!open && last != null && now >= last && now - last < PAUSE) {
            return;
        }
        ANSWERED.put(player, now);
        TileEntityCalculatorController controller = find(player, terminal);
        if (controller == null) {
            if (!open) {
                WirelessNetwork.sendToPlayer(player, new RemoteControllerMessage(CLOSE));
            }
            return;
        }
        if (open) {
            player.closeContainer();
        }
        RemoteControllerMessage message = new RemoteControllerMessage(open ? OPEN : REFRESH);
        message.x = controller.xCoord;
        message.y = controller.yCoord;
        message.z = controller.zCoord;
        message.state = controller.remoteState();
        WirelessNetwork.sendToPlayer(player, message);
        controller.syncTo(player);
    }

    private static TileEntityCalculatorController find(EntityPlayerMP player, ItemStack terminal) {
        if (WirelessLink.read(terminal) == null) {
            SccNotices.actionBar(player, "scc.msg.wireless.unlinked");
            return null;
        }
        TileEntityNetworkAntenna antenna = WirelessAccess.antenna(player, terminal);
        if (antenna == null) {
            SccNotices.actionBar(player, "scc.msg.wireless.noantenna");
            return null;
        }
        if (!WirelessAccess.inRange(player, antenna)) {
            SccNotices.actionBar(player, "scc.msg.wireless.outofrange", Integer.valueOf(antenna.range()));
            return null;
        }
        World world = antenna.getWorldObj();
        NetworkView view = NetworkCache.view(world, antenna.xCoord, antenna.yCoord, antenna.zCoord);
        if (!SccSecurity.check(player, view, SccSecurity.Right.TAKE)) {
            return null;
        }
        TileEntityCalculatorController controller = ControllerRules.lead(world, view);
        if (controller == null) {
            SccNotices.actionBar(player, "scc.msg.wireless.nocontroller");
        }
        return controller;
    }

    public static final class Handler implements IMessageHandler<RemoteControllerMessage, IMessage> {

        @Override
        public IMessage onMessage(RemoteControllerMessage message, MessageContext ctx) {
            if (TerminalMod.proxy != null) {
                TerminalMod.proxy.handleRemoteController(message);
            }
            return null;
        }
    }
}
