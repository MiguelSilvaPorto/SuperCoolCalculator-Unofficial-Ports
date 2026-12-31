/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side state of the Wireless Transmitter window adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), network/TransmitterPanel.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wireless;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.lang.ChatNumbers;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.wireless.network.TransmitterViewMessage;
import io.github.miguelsilvaporto.sccport.wireless.network.WirelessNetwork;

/** Builds and acts on the Wireless Transmitter window's data on the server. */
public final class TransmitterPanel {

    public static final int LIVE = 0;
    public static final int IDLE = 1;
    public static final int ASLEEP = 2;
    public static final int OUT_OF_RANGE = 3;
    public static final int WAITING = 4;
    public static final int MOVED = 10;
    public static final int MOVED_FAR = 11;
    public static final int MOVED_LATER = 12;
    public static final int GONE = 13;
    public static final int NO_WORLD = 14;
    public static final int OWNER_UNKNOWN = 15;

    public static final class Result {

        private final List<TransmitterViewMessage.Row> rows;

        public Result(List<TransmitterViewMessage.Row> rows) {
            this.rows = rows == null ? Collections.<TransmitterViewMessage.Row>emptyList()
                : Collections.unmodifiableList(new ArrayList<TransmitterViewMessage.Row>(rows));
        }

        public List<TransmitterViewMessage.Row> rows() {
            return rows;
        }
    }

    private TransmitterPanel() {}

    public static void send(EntityPlayerMP player, TileEntityWirelessTransmitter transmitter, Result result) {
        if (player == null || transmitter == null || transmitter.getWorldObj() == null) {
            return;
        }
        TransmitterViewMessage view = view(player, transmitter, result);
        if (view != null) {
            WirelessNetwork.sendToPlayer(player, view);
        }
    }

    public static TransmitterViewMessage view(EntityPlayer player, TileEntityWirelessTransmitter transmitter,
        Result result) {
        if (player == null || transmitter == null
            || transmitter.getWorldObj() == null
            || transmitter.getWorldObj().isRemote
            || transmitter.getWorldObj().provider == null) {
            return null;
        }
        World world = transmitter.getWorldObj();
        int tx = transmitter.xCoord;
        int ty = transmitter.yCoord;
        int tz = transmitter.zCoord;
        int dim = world.provider.dimensionId;
        WirelessLink transmitterLink = new WirelessLink(tx, ty, tz, dim);
        WirelessReceivers data = WirelessReceivers.get(world);
        LinkedHashMap<WirelessLink, Boolean> candidates = new LinkedHashMap<WirelessLink, Boolean>();
        for (WirelessLink known : transmitter.knownReceivers()) {
            if (known != null) {
                candidates.put(known, Boolean.FALSE);
            }
        }
        if (data != null) {
            for (Map.Entry<WirelessLink, WirelessReceivers.Rx> entry : data.receiverMap()
                .entrySet()) {
                if (transmitterLink.equals(
                    entry.getValue()
                        .link())) {
                    if (!candidates.containsKey(entry.getKey())) {
                        candidates.put(entry.getKey(), Boolean.FALSE);
                    }
                }
            }
            for (Map.Entry<WirelessLink, WirelessLink> entry : data.pendingMap()
                .entrySet()) {
                if (transmitterLink.equals(entry.getValue())) {
                    candidates.put(entry.getKey(), Boolean.TRUE);
                }
            }
        }
        Set<WirelessLink> live = new HashSet<WirelessLink>(transmitter.liveReceivers());
        ArrayList<TransmitterViewMessage.Row> rows = new ArrayList<TransmitterViewMessage.Row>();
        for (Map.Entry<WirelessLink, Boolean> entry : candidates.entrySet()) {
            WirelessLink receiver = entry.getKey();
            if (receiver == null) {
                continue;
            }
            int code = stateOf(
                transmitter,
                transmitterLink,
                receiver,
                entry.getValue()
                    .booleanValue(),
                live);
            if (code < 0) {
                continue;
            }
            WirelessReceivers.Rx known = data == null ? null : data.receiver(receiver);
            UUID owner = ownerOf(world, known);
            boolean mine = owner != null && owner.equals(player.getUniqueID());
            rows.add(row(receiver, code, mine));
        }
        sort(rows);
        int movable = 0;
        int unknown = 0;
        if (data != null) {
            for (Map.Entry<WirelessLink, WirelessReceivers.Rx> entry : data.receiverMap()
                .entrySet()) {
                WirelessLink position = entry.getKey();
                WirelessReceivers.Rx rx = entry.getValue();
                if (position == null || rx == null) {
                    continue;
                }
                if (transmitterLink.equals(rx.link()) || data.pendingTo(position, transmitterLink)) {
                    continue;
                }
                UUID owner = ownerOf(world, rx);
                if (owner == null) {
                    if (rx.link() != null) {
                        unknown++;
                    }
                } else if (owner.equals(player.getUniqueID())) {
                    movable++;
                }
            }
        }
        NetworkView view;
        try {
            view = NetworkCache.view(world, tx, ty, tz);
        } catch (Throwable ignored) {
            view = null;
        }
        boolean mayBuild = view != null && SccSecurity.may(player, view, SccSecurity.Right.BUILD);
        List<TransmitterViewMessage.Row> resultRows = result == null
            ? Collections.<TransmitterViewMessage.Row>emptyList()
            : result.rows();
        return new TransmitterViewMessage(
            tx,
            ty,
            tz,
            dim,
            transmitter.range(),
            transmitter.infinite(),
            transmitter.dimensional(),
            data != null && data.isDefault(player.getUniqueID(), world, tx, ty, tz),
            mayBuild,
            rows,
            movable,
            unknown,
            resultRows,
            result != null);
    }

    static int stateOf(TileEntityWirelessTransmitter transmitter, WirelessLink transmitterLink, WirelessLink receiver,
        boolean pending, Set<WirelessLink> live) {
        if (pending) {
            return WAITING;
        }
        if (live != null && live.contains(receiver)) {
            return LIVE;
        }
        World rxWorld = DimensionManager.getWorld(receiver.dimension());
        if (rxWorld == null || !rxWorld.blockExists(receiver.x(), receiver.y(), receiver.z())) {
            return ASLEEP;
        }
        TileEntity tile = rxWorld.getTileEntity(receiver.x(), receiver.y(), receiver.z());
        if (!(tile instanceof TileEntityWirelessReceiver)) {
            return -1;
        }
        WirelessLink back = ((TileEntityWirelessReceiver) tile).link();
        if (back == null || !back
            .matches(transmitterLink.x(), transmitterLink.y(), transmitterLink.z(), transmitterLink.dimension())) {
            return -1;
        }
        return transmitter.reaches(receiver.dimension(), receiver.x() + 0.5D, receiver.y() + 0.5D, receiver.z() + 0.5D)
            ? IDLE
            : OUT_OF_RANGE;
    }

    static UUID ownerOf(World context, WirelessReceivers.Rx rx) {
        if (rx == null) {
            return null;
        }
        if (rx.owner() != null) {
            return rx.owner();
        }
        WirelessLink link = rx.link();
        if (link == null) {
            return null;
        }
        World world = DimensionManager.getWorld(link.dimension());
        if (world == null || !world.blockExists(link.x(), link.y(), link.z())) {
            return null;
        }
        TileEntity tile = world.getTileEntity(link.x(), link.y(), link.z());
        if (!(tile instanceof TileEntityWirelessTransmitter)) {
            return null;
        }
        try {
            NetworkView view = NetworkCache.view(world, link.x(), link.y(), link.z());
            io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController controller = SccSecurity
                .firstController(view);
            return controller == null ? null : controller.owner();
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static Result relinkAll(EntityPlayer player, TileEntityWirelessTransmitter transmitter) {
        ArrayList<TransmitterViewMessage.Row> rows = new ArrayList<TransmitterViewMessage.Row>();
        if (player == null || transmitter == null
            || transmitter.getWorldObj() == null
            || transmitter.getWorldObj().isRemote
            || transmitter.getWorldObj().provider == null) {
            return new Result(rows);
        }
        World world = transmitter.getWorldObj();
        WirelessReceivers data = WirelessReceivers.get(world);
        if (data == null) {
            return new Result(rows);
        }
        int tx = transmitter.xCoord;
        int ty = transmitter.yCoord;
        int tz = transmitter.zCoord;
        int dim = world.provider.dimensionId;
        if (!SccSecurity.check(player, world, tx, ty, tz, SccSecurity.Right.BUILD)) {
            return new Result(rows);
        }
        WirelessLink transmitterLink = new WirelessLink(tx, ty, tz, dim);
        int moved = 0;
        int later = 0;
        int skipped = 0;
        List<Map.Entry<WirelessLink, WirelessReceivers.Rx>> snapshot = new ArrayList<Map.Entry<WirelessLink, WirelessReceivers.Rx>>(
            data.receiverMap()
                .entrySet());
        for (Map.Entry<WirelessLink, WirelessReceivers.Rx> entry : snapshot) {
            WirelessLink receiver = entry.getKey();
            WirelessReceivers.Rx rx = entry.getValue();
            if (receiver == null || rx == null || transmitterLink.equals(rx.link())) {
                continue;
            }
            UUID owner = ownerOf(world, rx);
            if (owner == null && rx.link() == null) {
                continue;
            }
            if (owner == null) {
                rows.add(row(receiver, OWNER_UNKNOWN, false));
                skipped++;
                continue;
            }
            if (!owner.equals(player.getUniqueID())) {
                continue;
            }
            World receiverWorld = DimensionManager.getWorld(receiver.dimension());
            if (receiverWorld == null) {
                data.forget(receiver);
                rows.add(row(receiver, NO_WORLD, true));
                skipped++;
                continue;
            }
            if (!receiverWorld.blockExists(receiver.x(), receiver.y(), receiver.z())) {
                data.putPending(receiver, transmitterLink);
                rows.add(row(receiver, MOVED_LATER, true));
                later++;
                continue;
            }
            TileEntity tile = receiverWorld.getTileEntity(receiver.x(), receiver.y(), receiver.z());
            if (tile instanceof TileEntityWirelessReceiver) {
                TileEntityWirelessReceiver receiverTile = (TileEntityWirelessReceiver) tile;
                if (receiverTile.owner() == null) {
                    receiverTile.setOwner(player.getUniqueID());
                }
                receiverTile.link(tx, ty, tz, dim);
                boolean reaches = transmitter
                    .reaches(receiver.dimension(), receiver.x() + 0.5D, receiver.y() + 0.5D, receiver.z() + 0.5D);
                rows.add(row(receiver, reaches ? MOVED : MOVED_FAR, true));
                moved++;
            } else {
                data.forget(receiver);
                rows.add(row(receiver, GONE, true));
                skipped++;
            }
        }
        data.setDefault(player.getUniqueID(), transmitterLink);
        sort(rows);
        SccPort.LOG.info(
            "Wireless: {} relinked receivers to {}/{}/{}: moved {}, waiting {}, skipped {}",
            player.getCommandSenderName(),
            Integer.valueOf(tx),
            Integer.valueOf(ty),
            Integer.valueOf(tz),
            Integer.valueOf(moved),
            Integer.valueOf(later),
            Integer.valueOf(skipped));
        player.addChatMessage(
            new ChatComponentTranslation("scc.msg.transmitter.relinked", ChatNumbers.args(moved, later, skipped)));
        return new Result(rows);
    }

    private static TransmitterViewMessage.Row row(WirelessLink link, int code, boolean mine) {
        return new TransmitterViewMessage.Row(link.dimension(), link.packedPosition(), code, mine);
    }

    private static void sort(List<TransmitterViewMessage.Row> rows) {
        Collections.sort(rows, new Comparator<TransmitterViewMessage.Row>() {

            @Override
            public int compare(TransmitterViewMessage.Row a, TransmitterViewMessage.Row b) {
                int result = Integer.compare(a.code(), b.code());
                if (result != 0) {
                    return result;
                }
                result = Integer.compare(a.dim(), b.dim());
                return result != 0 ? result : Long.compare(a.pos(), b.pos());
            }
        });
    }
}
