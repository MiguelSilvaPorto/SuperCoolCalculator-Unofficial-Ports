/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Screen-to-server actions of the network parts, validated again on the server.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.nio.charset.StandardCharsets;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.netty.buffer.ByteBuf;

public final class PartActionMessage implements IMessage {

    private static final int MAX_TEXT = 9000;

    private int x;
    private int y;
    private int z;
    private int action;
    private int a;
    private int b;
    private String text = "";

    public PartActionMessage() {}

    public PartActionMessage(int x, int y, int z, int action, int a, int b, String text) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.action = action;
        this.a = a;
        this.b = b;
        this.text = text == null ? "" : text;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        action = buf.readInt();
        a = buf.readInt();
        b = buf.readInt();
        int length = Math.max(0, Math.min(MAX_TEXT, buf.readInt()));
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        text = new String(bytes, StandardCharsets.UTF_8);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(action);
        buf.writeInt(a);
        buf.writeInt(b);
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        int length = Math.min(bytes.length, MAX_TEXT);
        buf.writeInt(length);
        buf.writeBytes(bytes, 0, length);
    }

    public static final class Handler implements IMessageHandler<PartActionMessage, IMessage> {

        @Override
        public IMessage onMessage(PartActionMessage message, MessageContext ctx) {
            if (message == null || ctx == null || ctx.getServerHandler() == null) {
                return null;
            }
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || player.worldObj == null || player.worldObj.isRemote) {
                return null;
            }
            if (!player.worldObj.blockExists(message.x, message.y, message.z)) {
                return null;
            }
            if (player.getDistanceSq(message.x + 0.5D, message.y + 0.5D, message.z + 0.5D) > 64.0D) {
                return null;
            }
            if (!SccSecurity.check(player, player.worldObj, message.x, message.y, message.z, SccSecurity.Right.BUILD)) {
                return null;
            }
            try {
                TileEntity tile = player.worldObj.getTileEntity(message.x, message.y, message.z);
                if (tile instanceof TileEntityInterface) {
                    applyInterface((TileEntityInterface) tile, message);
                } else if (tile instanceof TileEntityRequester) {
                    applyRequester((TileEntityRequester) tile, message);
                } else if (tile instanceof TileEntityRedstoneEmitter) {
                    applyEmitter((TileEntityRedstoneEmitter) tile, message);
                } else if (tile instanceof TileEntityItemCollector) {
                    applyCollector((TileEntityItemCollector) tile, message);
                } else if (tile instanceof TileEntityConstructor) {
                    applyConstructor((TileEntityConstructor) tile, message);
                } else if (tile instanceof TileEntityDestructor) {
                    applyDestructor((TileEntityDestructor) tile, message);
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                    "Part action failed",
                    ignored);
                // An invalid action never changes anything.
            }
            return null;
        }

        private static void applyRequester(TileEntityRequester tile, PartActionMessage message) {
            int row = message.a;
            if (row < 0 || row >= TileEntityRequester.ROWS) {
                return;
            }
            switch (message.action) {
                case PartsActions.REQUESTER_SET_ITEM: {
                    if (message.text == null || message.text.isEmpty()) {
                        tile.setItem(row, null);
                        return;
                    }
                    try {
                        tile.setItem(
                            row,
                            io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec.decodeKey(message.text));
                    } catch (Throwable ignored) {
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                            "Part action failed",
                            ignored);
                        // Malformed key leaves the row unchanged.
                    }
                    return;
                }
                case PartsActions.REQUESTER_SET_AMOUNT:
                    tile.setAmount(row, message.b);
                    return;
                case PartsActions.REQUESTER_SET_INTERVAL:
                    tile.setInterval(row, message.b);
                    return;
                case PartsActions.REQUESTER_SET_BATCH:
                    tile.setBatch(row, message.b);
                    return;
                case PartsActions.REQUESTER_TOGGLE:
                    tile.toggle(row);
                    return;
                case PartsActions.REQUESTER_CLEAR:
                    tile.clearRow(row);
                    return;
                case PartsActions.REQUESTER_QUIET:
                    tile.toggleQuiet();
                    return;
                case PartsActions.REQUESTER_TOGGLE_FLUID:
                    tile.toggleFluid(row);
                    return;
                default:
            }
        }

        private static void applyEmitter(TileEntityRedstoneEmitter tile, PartActionMessage message) {
            if (message.action == PartsActions.EMITTER_SET_ITEM) {
                if (message.text == null || message.text.isEmpty()) {
                    tile.setItem(null);
                    return;
                }
                try {
                    tile.setItem(io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec.decodeKey(message.text));
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                        "Part action failed",
                        ignored);
                    // Malformed key leaves the item unchanged.
                }
            } else if (message.action == PartsActions.EMITTER_SET_AMOUNT) {
                tile.setAmount(message.b);
            } else if (message.action == PartsActions.EMITTER_SET_MODE) {
                tile.setMode(message.a == 1 ? 1 : 0);
            }
        }

        private static void applyCollector(TileEntityItemCollector tile, PartActionMessage message) {
            switch (message.action) {
                case PartsActions.COLLECTOR_SET_RANGE:
                    tile.setRange(message.b);
                    return;
                case PartsActions.COLLECTOR_SET_EVERY:
                    tile.setEvery(message.b);
                    return;
                case PartsActions.COLLECTOR_SET_FILTER:
                    tile.setFilterEntry(
                        message.a,
                        message.text == null || message.text.isEmpty() ? null : message.text);
                    return;
                case PartsActions.COLLECTOR_SET_BLACKLIST:
                    tile.setFilterBlacklist(message.b != 0);
                    return;
                default:
            }
        }

        private static void applyConstructor(TileEntityConstructor tile, PartActionMessage message) {
            switch (message.action) {
                case PartsActions.CONSTRUCTOR_SET_EVERY:
                    tile.setEvery(message.b);
                    return;
                case PartsActions.CONSTRUCTOR_SET_FILTER:
                    tile.setFilterEntry(
                        message.a,
                        message.text == null || message.text.isEmpty() ? null : message.text);
                    return;
                case PartsActions.CONSTRUCTOR_CYCLE_MODE:
                    tile.cycleMode();
                    return;
                case PartsActions.CONSTRUCTOR_CYCLE_ORDER:
                    tile.cycleOrder();
                    return;
                case PartsActions.CONSTRUCTOR_TURN:
                    PartFrontTurn.turn(tile.getWorldObj(), tile.xCoord, tile.yCoord, tile.zCoord, message.b != 0);
                    return;
                default:
            }
        }

        private static void applyDestructor(TileEntityDestructor tile, PartActionMessage message) {
            switch (message.action) {
                case PartsActions.DESTRUCTOR_SET_EVERY:
                    tile.setEvery(message.b);
                    return;
                case PartsActions.DESTRUCTOR_SET_FILTER:
                    tile.setFilterEntry(
                        message.a,
                        message.text == null || message.text.isEmpty() ? null : message.text);
                    return;
                case PartsActions.DESTRUCTOR_SET_BLACKLIST:
                    tile.setBlacklist(message.b != 0);
                    return;
                case PartsActions.DESTRUCTOR_TURN:
                    PartFrontTurn.turn(tile.getWorldObj(), tile.xCoord, tile.yCoord, tile.zCoord, message.b != 0);
                    return;
                default:
            }
        }

        private static void applyInterface(TileEntityInterface tile, PartActionMessage message) {
            if (message.action == PartsActions.INTERFACE_SET_FILTER) {
                if (message.a < 0 || message.a >= TileEntityInterface.SLOTS) {
                    return;
                }
                String entry = message.text == null || message.text.isEmpty() ? null : message.text;
                if (entry != null && entry.length() > 8000) {
                    return;
                }
                tile.setFilterRaw(message.a, entry);
            } else if (message.action == PartsActions.INTERFACE_SET_AMOUNT) {
                if (message.a < 0 || message.a >= TileEntityInterface.SLOTS) {
                    return;
                }
                tile.setAmount(message.a, Math.max(0, Math.min(TileEntityInterface.MAX_AMOUNT, message.b)));
            }
        }
    }
}
