/*
 * Client to server actions of the Transfer Calculator window, following the button actions of
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), TransferCalculatorMenu and TransferCalculatorScreen.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.transfer;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.block.BlockTransferCalculator;
import io.github.miguelsilvaporto.sccport.block.TileEntityTransferCalculator;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.netty.buffer.ByteBuf;

/**
 * One action from the Transfer Calculator screen. Every argument is checked again on the server:
 * slot bounds, list bounds, side bounds, valid item stacks, keep clamping, player reach and a
 * loaded calculator block. The screen's carried item is never part of the world change.
 */
public final class TransferActionMessage implements IMessage {

    private static final int MAX_BYTES = NetworkMessageGuard.MAX_BYTES;
    public static final int CYCLE_MODE = 1;
    public static final int CYCLE_REDSTONE = 2;
    public static final int TOGGLE_BLACKLIST = 3;
    public static final int SET_PAGE = 4;
    public static final int SET_FILTER = 5;
    public static final int TOGGLE_EXACT = 6;
    public static final int TOGGLE_DENY = 7;
    public static final int ADJUST_KEEP = 8;
    public static final int TOGGLE_CRAFT = 9;
    public static final int TOGGLE_ENERGY = 10;
    public static final int TOGGLE_QUIET = 11;
    public static final int CYCLE_SIDE = 12;
    public static final int CYCLE_ALL_SIDES = 13;
    public static final int SIDES_OFF = 14;
    public static final int SIDES_AUTO = 15;
    public static final int TOGGLE_FLUID = 16;

    private int x;
    private int y;
    private int z;
    private int action;
    private int a;
    private int b;
    private int c;
    private ItemStack stack;
    private boolean valid = true;

    public TransferActionMessage() {}

    public TransferActionMessage(int x, int y, int z, int action, int a, int b, int c, ItemStack stack) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.action = action;
        this.a = a;
        this.b = b;
        this.c = c;
        this.stack = stack == null ? null : stack.copy();
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() > MAX_BYTES) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            action = buf.readByte();
            a = buf.readInt();
            b = buf.readInt();
            c = buf.readInt();
            stack = ByteBufUtils.readItemStack(buf);
            if (stack != null) {
                if (stack.getItem() == null || stack.stackSize <= 0) {
                    stack = null;
                } else if (stack.stackSize > 1) {
                    stack = stack.copy();
                    stack.stackSize = 1;
                }
            }
        } catch (RuntimeException e) {
            valid = false;
            stack = null;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeByte(action);
        buf.writeInt(a);
        buf.writeInt(b);
        buf.writeInt(c);
        ByteBufUtils.writeItemStack(buf, stack);
    }

    public boolean isValid() {
        return valid;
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

    public int a() {
        return a;
    }

    public int b() {
        return b;
    }

    public int c() {
        return c;
    }

    public ItemStack stack() {
        return stack == null ? null : stack.copy();
    }

    /**
     * Applies a tile setting action with full validation. Returns true only when something really
     * changed; the caller is then responsible for sending a fresh sync to the player.
     */
    public boolean applyTo(TileEntityTransferCalculator tile) {
        if (tile == null) {
            return false;
        }
        TransferSettings settings = tile.settings();
        boolean changed = false;
        switch (action) {
            case CYCLE_MODE:
                settings.cycleMode();
                changed = true;
                break;
            case CYCLE_REDSTONE:
                settings.cycleRedstone();
                changed = true;
                break;
            case TOGGLE_BLACKLIST:
                settings.setImportBlacklist(!settings.importBlacklist());
                changed = true;
                break;
            case SET_FILTER: {
                FilterList list = listOf(settings, a);
                if (list == null || b < 0 || b >= FilterList.SLOTS) {
                    return false;
                }
                if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                    if (list.getFilter(b) == null) {
                        return false;
                    }
                    changed = list.setFilter(b, null);
                } else {
                    ItemStack one = stack.copy();
                    one.stackSize = 1;
                    changed = list.setFilter(b, one);
                }
                break;
            }
            case TOGGLE_EXACT: {
                FilterList list = listOf(settings, a);
                if (list == null || b < 0 || b >= FilterList.SLOTS || list.getFilter(b) == null) {
                    return false;
                }
                boolean before = list.isExact(b);
                list.toggleExact(b);
                changed = list.isExact(b) != before;
                break;
            }
            case TOGGLE_DENY: {
                FilterList list = listOf(settings, a);
                if (list == null || b < 0 || b >= FilterList.SLOTS || list.getFilter(b) == null) {
                    return false;
                }
                boolean before = list.isDenied(b);
                list.toggleDeny(b);
                changed = list.isDenied(b) != before;
                break;
            }
            case TOGGLE_FLUID: {
                FilterList list = listOf(settings, a);
                if (list == null || b < 0 || b >= FilterList.SLOTS || list.getFilter(b) == null) {
                    return false;
                }
                boolean before = list.isFluid(b);
                list.toggleFluid(b);
                changed = list.isFluid(b) != before;
                break;
            }
            case ADJUST_KEEP: {
                FilterList list = listOf(settings, a);
                if (list == null || b < 0 || b >= FilterList.SLOTS || list.getFilter(b) == null) {
                    return false;
                }
                int before = list.getKeep(b);
                long next = (long) before + c;
                int clamped = (int) Math.max(0L, Math.min(FilterList.KEEP_MAX, next));
                if (clamped != before) {
                    list.setKeep(b, clamped);
                    changed = true;
                }
                break;
            }
            case TOGGLE_CRAFT:
                settings.setCraftExports(!settings.craftExports());
                changed = true;
                break;
            case TOGGLE_ENERGY:
                settings.setEnergyMode(!settings.energyMode());
                changed = true;
                break;
            case TOGGLE_QUIET:
                settings.setQuiet(!settings.quiet());
                changed = true;
                break;
            case CYCLE_SIDE:
                if (a < 0 || a >= SideModes.TYPES || b < 0 || b >= SideModes.FACES) {
                    return false;
                }
                settings.sides()
                    .cycle(a, b, c != 0);
                changed = true;
                break;
            case CYCLE_ALL_SIDES:
                if (a < 0 || a >= SideModes.TYPES) {
                    return false;
                }
                settings.sides()
                    .cycleAll(a, c != 0);
                changed = true;
                break;
            case SIDES_OFF:
                if (a < 0 || a >= SideModes.TYPES) {
                    return false;
                }
                settings.sides()
                    .allOff(a);
                changed = true;
                break;
            case SIDES_AUTO:
                if (a < 0 || a >= SideModes.TYPES) {
                    return false;
                }
                settings.sides()
                    .reset(a);
                changed = true;
                break;
            default:
                return false;
        }
        if (changed) {
            tile.markSettingsChanged();
        }
        return changed;
    }

    private static FilterList listOf(TransferSettings settings, int listId) {
        if (listId == 0) {
            return settings.importList();
        }
        if (listId == 1) {
            return settings.exportList();
        }
        return null;
    }

    public static final class Handler implements IMessageHandler<TransferActionMessage, IMessage> {

        @Override
        public IMessage onMessage(TransferActionMessage message, MessageContext ctx) {
            try {
                if (message == null || !message.valid || ctx == null || ctx.getServerHandler() == null) {
                    return null;
                }
                EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                if (player == null || player.worldObj == null) {
                    return null;
                }
                World world = player.worldObj;
                if (!world.blockExists(message.x, message.y, message.z)) {
                    return null;
                }
                if (player.getDistanceSq(message.x + 0.5D, message.y + 0.5D, message.z + 0.5D) > 64.0D) {
                    return null;
                }
                if (!(world.getBlock(message.x, message.y, message.z) instanceof BlockTransferCalculator)) {
                    return null;
                }
                TileEntity tile = world.getTileEntity(message.x, message.y, message.z);
                if (!(tile instanceof TileEntityTransferCalculator)) {
                    return null;
                }
                if (!SccSecurity.check(player, world, message.x, message.y, message.z, SccSecurity.Right.BUILD)) {
                    return null;
                }
                TileEntityTransferCalculator calculator = (TileEntityTransferCalculator) tile;
                if (message.action == SET_PAGE) {
                    if (message.a != 0 && message.a != 1) {
                        return null;
                    }
                    if (player.openContainer instanceof TransferCalculatorMenu) {
                        TransferCalculatorMenu menu = (TransferCalculatorMenu) player.openContainer;
                        if (menu.matches(message.x, message.y, message.z)) {
                            menu.setPage(message.a);
                            TransferCalculatorNetwork.sendSync(player, calculator, menu.side());
                        }
                    }
                    return null;
                }
                if (message.applyTo(calculator)) {
                    TransferCalculatorNetwork.sendSync(player, calculator, -1);
                }
            } catch (Throwable ignored) {
                // A forged or broken window action must never disconnect or crash the player.
            }
            return null;
        }
    }
}
