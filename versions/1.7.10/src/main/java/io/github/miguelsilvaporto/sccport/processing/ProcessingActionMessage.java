/*
 * Client to server window actions of the Processing Calculator, following the button actions
 * of Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), ProcessorConfigMenu/ProcessorConfigScreen.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.transfer.SideModes;
import io.netty.buffer.ByteBuf;

/** One action from the Processing Calculator window; validated again on the server. */
public final class ProcessingActionMessage implements IMessage {

    public static final int TOGGLE_AUTO_PULL = 1;
    public static final int TOGGLE_AUTO_DRAIN = 2;
    public static final int CYCLE_LOCK = 3;
    public static final int TOGGLE_REVERSE = 4;
    public static final int ADJUST_BATCH = 5;
    public static final int ADJUST_PRIORITY = 6;
    public static final int ADJUST_FUEL_KEEP = 7;
    public static final int ADJUST_FUEL_FLUID = 8;
    public static final int REMOVE_RECIPE = 9;
    public static final int START_RECIPE = 10;
    public static final int CANCEL_TASK = 11;
    public static final int OPEN_CUSTOM_EDITOR = 12;
    public static final int TOGGLE_ALSO_JEI = 14;
    public static final int INSTALL_MODULE = 15;
    public static final int REMOVE_MODULE = 16;
    public static final int CYCLE_SIDE = 17;
    public static final int CYCLE_ALL_SIDES = 18;
    public static final int SIDES_OFF = 19;
    public static final int SIDES_AUTO = 20;
    /** {@code a}: one of the FUEL numbers; {@code b} and {@code c}: id and damage of an item or id of a fluid. */
    public static final int CHOOSE_FUEL = 21;
    public static final int TOGGLE_FUEL_ENERGY = 22;
    public static final int FUEL_CLEAR = 0;
    public static final int FUEL_ITEM = 1;
    public static final int FUEL_FLUID = 2;
    public static final int SET_SIDE = 23;
    public static final int TOGGLE_REPEAT = 24;
    public static final int TOGGLE_OWN_BOOK = 25;
    public static final int LINK_PORT = 26;
    public static final int DETECT_MACHINE = 27;
    public static final int CYCLE_DILATION = 28;
    public static final int STATION_ADJUST = 29;
    public static final int STATION_CYCLE_SLOT = 30;

    private int x;
    private int y;
    private int z;
    private int action;
    private int a;
    private int b;
    private int c;
    private boolean valid = true;

    public ProcessingActionMessage() {}

    public ProcessingActionMessage(int x, int y, int z, int action, int a, int b, int c) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.action = action;
        this.a = a;
        this.b = b;
        this.c = c;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            action = buf.readByte();
            a = buf.readInt();
            b = buf.readInt();
            c = buf.readInt();
        } catch (RuntimeException e) {
            valid = false;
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

    /**
     * Applies one validated window action to the tile. Returns true only when something really
     * changed; range checks never trust the client values.
     */
    public boolean applyTo(TileEntityProcessingCalculator tile) {
        if (tile == null) {
            return false;
        }
        ProcessingSettings settings = tile.settings();
        boolean changed = false;
        switch (action) {
            case TOGGLE_AUTO_PULL:
                settings.setAutoPull(!settings.autoPull());
                changed = true;
                break;
            case TOGGLE_AUTO_DRAIN:
                settings.setAutoDrain(!settings.autoDrain());
                changed = true;
                break;
            case CYCLE_LOCK:
                settings.cycleLockMode();
                changed = true;
                break;
            case TOGGLE_REVERSE:
                settings.setReverseInsert(!settings.reverseInsert());
                changed = true;
                break;
            case TOGGLE_REPEAT:
                settings.setRepeatSame(!settings.repeatSame());
                changed = true;
                break;
            case ADJUST_BATCH: {
                int before = settings.batchMultiplier();
                // A typed number arrives as one big step; the limits below hold it.
                long next = (long) before + c;
                settings.setBatchMultiplier(
                    (int) Math.max(ProcessingSettings.BATCH_MIN, Math.min(ProcessingSettings.BATCH_MAX, next)));
                changed = settings.batchMultiplier() != before;
                break;
            }
            case ADJUST_PRIORITY: {
                int before = settings.priority();
                // A typed number arrives as one big step; the limits below hold it.
                long next = (long) before + c;
                settings.setPriority(
                    (int) Math.max(ProcessingSettings.PRIORITY_MIN, Math.min(ProcessingSettings.PRIORITY_MAX, next)));
                changed = settings.priority() != before;
                break;
            }
            case ADJUST_FUEL_KEEP: {
                int before = settings.fuelKeep();
                long next = (long) before + Math.max(-64, Math.min(64, c));
                settings.setFuelKeep(
                    (int) Math.max(ProcessingSettings.FUEL_KEEP_MIN, Math.min(ProcessingSettings.FUEL_KEEP_MAX, next)));
                changed = settings.fuelKeep() != before;
                break;
            }
            case ADJUST_FUEL_FLUID: {
                int before = settings.fuelFluidKeep();
                long next = (long) before + (long) c * 250L;
                settings.setFuelFluidKeep(
                    (int) Math.max(
                        ProcessingSettings.FUEL_FLUID_KEEP_MIN,
                        Math.min(ProcessingSettings.FUEL_FLUID_KEEP_MAX, next)));
                changed = settings.fuelFluidKeep() != before;
                break;
            }
            case REMOVE_RECIPE:
                changed = tile.forgetRecipe(a);
                break;
            case START_RECIPE: {
                if (a < 0 || a >= RecipeBook.slotsFor(tile.tier()) || b <= 0) {
                    return false;
                }
                changed = tile.startRecipe(a, b);
                break;
            }
            case CANCEL_TASK:
                changed = tile.cancelTask();
                break;
            case TOGGLE_ALSO_JEI:
                settings.setAlsoJei(!settings.alsoJei());
                changed = true;
                break;
            case TOGGLE_OWN_BOOK:
                settings.setOwnBook(!settings.ownBook());
                changed = true;
                break;
            case DETECT_MACHINE:
                tile.wake();
                tile.markSettingsChanged();
                changed = true;
                break;
            case CYCLE_DILATION:
                changed = tile.cycleDilation(a >= 0 ? 1 : -1);
                break;
            case STATION_ADJUST:
                changed = tile.adjustStation(a >= 0 ? 1 : -1, (b & 1) != 0, (b & 2) != 0);
                break;
            case STATION_CYCLE_SLOT:
                changed = tile.cycleStationSlot();
                break;
            case INSTALL_MODULE:
                changed = tile.installModule(a);
                break;
            case REMOVE_MODULE:
                changed = tile.removeModule(a);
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
            case CHOOSE_FUEL:
                changed = settings.supplyModule() && chooseFuel(settings);
                break;
            case TOGGLE_FUEL_ENERGY:
                if (settings.supplyModule()) {
                    settings.setFuelEnergy(!settings.fuelEnergy());
                    changed = true;
                }
                break;
            case SET_SIDE:
                if (a < 0 || a >= SideModes.TYPES
                    || b < 0
                    || b >= SideModes.FACES
                    || c < SideModes.AUTO
                    || c > SideModes.OFF) {
                    return false;
                }
                settings.sides()
                    .set(a, b, c);
                changed = true;
                break;
            default:
                return false;
        }
        if (changed && action != REMOVE_RECIPE
            && action != START_RECIPE
            && action != CANCEL_TASK
            && action != INSTALL_MODULE
            && action != REMOVE_MODULE) {
            tile.markSettingsChanged();
        }
        return changed;
    }

    private static int clampStep(int c) {
        if (c > 1) {
            return 1;
        }
        if (c < -1) {
            return -1;
        }
        return c;
    }

    private boolean chooseFuel(ProcessingSettings settings) {
        if (a == FUEL_ITEM) {
            Item item = Item.getItemById(b);
            if (item == null || c < 0 || c > Short.MAX_VALUE) {
                return false;
            }
            settings.setFuelItem(ItemKey.of(new ItemStack(item, 1, c)));
            return true;
        }
        if (a == FUEL_FLUID) {
            Fluid fluid = FluidRegistry.getFluid(b);
            if (fluid == null) {
                return false;
            }
            settings.setFuelFluid(FluidKey.of(fluid, null));
            return true;
        }
        settings.setFuelItem(null);
        return a == FUEL_CLEAR;
    }

    public static final class Handler implements IMessageHandler<ProcessingActionMessage, IMessage> {

        @Override
        public IMessage onMessage(ProcessingActionMessage message, MessageContext ctx) {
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
                if (!(world.getBlock(message.x, message.y, message.z) instanceof BlockProcessingCalculator)) {
                    return null;
                }
                TileEntity tile = world.getTileEntity(message.x, message.y, message.z);
                if (!(tile instanceof TileEntityProcessingCalculator)) {
                    return null;
                }
                if (!SccSecurity.check(player, world, message.x, message.y, message.z, SccSecurity.Right.BUILD)) {
                    return null;
                }
                TileEntityProcessingCalculator calculator = (TileEntityProcessingCalculator) tile;
                boolean changed = false;
                if (message.action == OPEN_CUSTOM_EDITOR) {
                    if (calculator.patternModule() && CustomRecipeValidator.validSlot(calculator.tier(), message.a)) {
                        ProcessingNetwork.sendSync(player, calculator);
                        player.openGui(
                            ProcessingMod.instance,
                            ProcessingMod.GUI_CUSTOM_RECIPE,
                            world,
                            message.x,
                            message.y,
                            message.z);
                    }
                    return null;
                }
                if (message.action == INSTALL_MODULE) {
                    if (ProcessingModules.isRegistered(message.a)) {
                        boolean had = calculator.settings()
                            .hasModule(message.a);
                        if (!had && (ProcessingModules.takeFromPlayer(player, message.a) || ProcessingModules
                            .takeFromNetwork(NetworkCache.view(world, message.x, message.y, message.z), message.a))) {
                            changed = calculator.installModule(message.a);
                        }
                    }
                } else if (message.action == REMOVE_MODULE) {
                    if (ProcessingModules.isRegistered(message.a)) {
                        boolean had = calculator.settings()
                            .hasModule(message.a);
                        if (had && calculator.removeModule(message.a)) {
                            ProcessingModules.giveToPlayer(player, message.a);
                            changed = true;
                        }
                    }
                } else if (message.action == CANCEL_TASK && calculator.hasExternalTask()) {
                    changed = ProcessingOrders.cancelAtCalculator(world, message.x, message.y, message.z);
                    message.applyTo(calculator);
                } else if (message.action == LINK_PORT) {
                    String error = calculator.togglePort(message.a, message.b, message.c);
                    if (error != null) {
                        player.addChatMessage(
                            new net.minecraft.util.ChatComponentTranslation("scc_processing.msg.ports." + error));
                    } else {
                        changed = true;
                    }
                } else {
                    changed = message.applyTo(calculator);
                }
                if (changed || message.action == START_RECIPE) {
                    ProcessingNetwork.sendSync(player, calculator);
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                    "Processing calculator action failed",
                    ignored);
                // forged or broken window actions must never disconnect or crash the player
            }
            return null;
        }
    }
}
