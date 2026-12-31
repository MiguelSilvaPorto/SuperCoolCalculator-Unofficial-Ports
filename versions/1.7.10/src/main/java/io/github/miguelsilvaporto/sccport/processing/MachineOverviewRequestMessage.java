/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client request for the Processing Calculator machine overview list.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.netty.buffer.ByteBuf;

/** Requests the overview list of the network a Processing Calculator belongs to. */
public final class MachineOverviewRequestMessage implements IMessage {

    private static final int MAX_ENTRIES = 100;

    private int x;
    private int y;
    private int z;
    private boolean valid = true;

    public MachineOverviewRequestMessage() {}

    public MachineOverviewRequestMessage(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() != 12) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
        } catch (RuntimeException error) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
    }

    public boolean isValid() {
        return valid;
    }

    public static final class Handler implements IMessageHandler<MachineOverviewRequestMessage, IMessage> {

        @Override
        public IMessage onMessage(MachineOverviewRequestMessage message, MessageContext ctx) {
            try {
                if (message == null || !message.valid || ctx == null || ctx.getServerHandler() == null) {
                    return null;
                }
                EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                if (player == null || player.worldObj == null || player.worldObj.isRemote) {
                    return null;
                }
                World world = player.worldObj;
                if (!world.blockExists(message.x, message.y, message.z)) {
                    return null;
                }
                if (!CustomRecipeValidator
                    .inReach(player.getDistanceSq(message.x + 0.5D, message.y + 0.5D, message.z + 0.5D))) {
                    return null;
                }
                TileEntity tile = world.getTileEntity(message.x, message.y, message.z);
                if (!(tile instanceof TileEntityProcessingCalculator)) {
                    return null;
                }
                List<MachineOverviewClient.Entry> entries = new ArrayList<MachineOverviewClient.Entry>();
                boolean online = false;
                boolean truncated = false;
                NetworkView view = null;
                try {
                    view = NetworkCache.view(world, message.x, message.y, message.z);
                } catch (Throwable ignored) {
                    view = null;
                }
                if (view != null) {
                    online = true;
                    if (view.truncated()) {
                        truncated = true;
                    }
                    for (NetworkView.Site site : view.sites()) {
                        if (entries.size() >= MAX_ENTRIES) {
                            truncated = true;
                            break;
                        }
                        try {
                            if (!world.blockExists(site.x(), site.y(), site.z())) {
                                continue;
                            }
                            TileEntity found = world.getTileEntity(site.x(), site.y(), site.z());
                            if (!(found instanceof TileEntityProcessingCalculator)) {
                                continue;
                            }
                            TileEntityProcessingCalculator calculator = (TileEntityProcessingCalculator) found;
                            MachineTarget target = calculator.machineInFront();
                            int state;
                            String statusKey;
                            String machineName = calculator.targetBlockName();
                            String machineType = calculator.targetMachineType();
                            if (calculator.stationKind() != TableStation.NONE) {
                                state = calculator.isWorking() ? 1 : 0;
                                statusKey = "station";
                            } else if (target == null) {
                                state = 2;
                                statusKey = "nomachine";
                            } else if (!target.available()) {
                                state = 3;
                                statusKey = "unloaded";
                            } else if (calculator.settings()
                                .lockMode() == ProcessingSettings.LockMode.REDSTONE && calculator.redstonePowered()) {
                                    state = 2;
                                    statusKey = "signal";
                                } else if (target.busy() || target.running()) {
                                    state = 1;
                                    statusKey = "busy";
                                } else if (calculator.isWorking()) {
                                    ProcessingEngine.Status status = calculator.engine()
                                        .status();
                                    if (status.name()
                                        .startsWith("WAITING_")
                                        || status == ProcessingEngine.Status.FAILED_MACHINE_GONE) {
                                        state = 2;
                                        statusKey = "blocked";
                                    } else {
                                        state = 1;
                                        statusKey = "working";
                                    }
                                } else {
                                    state = 0;
                                    statusKey = "idle";
                                }
                            entries.add(
                                new MachineOverviewClient.Entry(
                                    site.x(),
                                    site.y(),
                                    site.z(),
                                    calculator.targetX(),
                                    calculator.targetY(),
                                    calculator.targetZ(),
                                    state,
                                    machineType,
                                    machineName,
                                    statusKey));
                        } catch (Throwable ignored) {
                            // skip a foreign or broken calculator
                        }
                    }
                }
                ProcessingNetwork.sendMachineOverviewReply(
                    player,
                    new MachineOverviewReplyMessage(message.x, message.y, message.z, online, truncated, entries));
            } catch (Throwable ignored) {
                // forged overview requests must never disconnect a player
            }
            return null;
        }
    }
}
