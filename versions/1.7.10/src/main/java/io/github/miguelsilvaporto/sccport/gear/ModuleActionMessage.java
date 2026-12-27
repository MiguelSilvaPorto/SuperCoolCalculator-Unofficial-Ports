package io.github.miguelsilvaporto.sccport.gear;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.netty.buffer.ByteBuf;

/**
 * Client request for one Stellar Module window action, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), ModuleActionPayload.java and ModuleSlots.java. The server checks the slot,
 * gear, module and every limit again before changing the item or the player's inventory.
 */
public final class ModuleActionMessage implements IMessage {

    public static final int INSTALL = 0;
    public static final int REMOVE = 2;
    public static final int TOGGLE = 3;
    public static final int LEVEL = 4;

    private int where;
    private int action;
    private int module;
    private int value;
    private boolean valid = true;

    public ModuleActionMessage() {}

    public ModuleActionMessage(int where, int action, int module, int value) {
        this.where = where;
        this.action = action;
        this.module = module;
        this.value = value;
    }

    public int where() {
        return where;
    }

    public int action() {
        return action;
    }

    public int module() {
        return module;
    }

    public int value() {
        return value;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() != 16) {
                valid = false;
                return;
            }
            where = buf.readInt();
            action = buf.readInt();
            module = buf.readInt();
            value = buf.readInt();
        } catch (RuntimeException ignored) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(where);
        buf.writeInt(action);
        buf.writeInt(module);
        buf.writeInt(value);
    }

    /** Applies one server-checked module action and returns true when the gear changed. */
    public static boolean apply(EntityPlayer player, int where, int action, int moduleOrdinal, int value) {
        if (player == null || player.inventory == null || !GearScreens.validWhere(where)) {
            return false;
        }
        ItemStack gear = GearScreens.stack(player, where);
        if (gear == null || !GearModules.modular(gear)) {
            return false;
        }
        StellarModule module = StellarModule.byOrdinal(moduleOrdinal);
        if (module == null || !GearModules.fits(gear, module)) {
            return false;
        }
        boolean changed;
        switch (action) {
            case INSTALL:
                changed = install(player, gear, module);
                break;
            case REMOVE:
                changed = remove(player, gear, module);
                break;
            case TOGGLE:
                changed = GearModules.toggle(gear, module);
                break;
            case LEVEL:
                changed = GearModules.setLevel(gear, module, value);
                break;
            default:
                return false;
        }
        if (changed) {
            if (action == INSTALL) {
                ServerSounds.playAtEntity(player.worldObj, player, SoundCues.MODULE_ACTION_INSTALL_BEACON);
                ServerSounds.playAtEntity(player.worldObj, player, SoundCues.MODULE_ACTION_INSTALL_TABLE);
            } else if (action == REMOVE) {
                ServerSounds.playAtEntity(player.worldObj, player, SoundCues.MODULE_ACTION_REMOVE_BEACON);
            }
            if (player.inventoryContainer != null) {
                player.inventoryContainer.detectAndSendChanges();
            }
        }
        return changed;
    }

    private static boolean install(EntityPlayer player, ItemStack gear, StellarModule module) {
        if (!GearModules.canInstall(gear, module)) {
            return false;
        }
        boolean creative = player.capabilities != null && player.capabilities.isCreativeMode;
        Item item = moduleItem(module);
        int slot = item == null ? -1 : GearInventory.find(player.inventory.mainInventory, item);
        if (!creative && slot < 0) {
            return false;
        }
        if (slot >= 0) {
            item = player.inventory.mainInventory[slot].getItem();
        }
        if (!GearModules.install(gear, module)) {
            return false;
        }
        if (!creative && slot >= 0) {
            ItemStack stack = player.inventory.mainInventory[slot];
            stack.stackSize--;
            if (stack.stackSize <= 0) {
                player.inventory.mainInventory[slot] = null;
            }
        }
        return true;
    }

    private static boolean remove(EntityPlayer player, ItemStack gear, StellarModule module) {
        Item item = moduleItem(module);
        if (item == null || GearModules.count(gear, module) <= 0) {
            return false;
        }
        if (!GearModules.remove(gear, module)) {
            return false;
        }
        GearInventory.giveOrDrop(player, new ItemStack(item, 1, 0));
        return true;
    }

    private static Item moduleItem(StellarModule module) {
        Item item = GearModules.item(module);
        if (item != null) {
            return item;
        }
        try {
            Object registered = Item.itemRegistry.getObject(StellarGear.MODID + ":stellar_module_" + module.id);
            return registered instanceof Item ? (Item) registered : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static final class Handler implements IMessageHandler<ModuleActionMessage, IMessage> {

        @Override
        public IMessage onMessage(ModuleActionMessage message, MessageContext ctx) {
            try {
                if (message == null || !message.valid
                    || ctx == null
                    || ctx.side != Side.SERVER
                    || ctx.getServerHandler() == null) {
                    return null;
                }
                EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                apply(player, message.where, message.action, message.module, message.value);
            } catch (Throwable ignored) {
                // A bad module action must never disconnect or crash the player.
            }
            return null;
        }
    }
}
