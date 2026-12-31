/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client to server: cycle the recipe of an item or mark it as a base resource. The server checks
 * the item and every recipe id against its recipe source before saving the choice.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.netty.buffer.ByteBuf;

/** One item choice of the cost calculator window. */
public final class CalculatorChoiceMessage implements IMessage {

    public static final byte OP_CYCLE_RECIPE = 0;
    public static final byte OP_TOGGLE_BASE = 1;
    public static final byte OP_LAST = OP_TOGGLE_BASE;

    private byte operation;
    private int itemId = -1;
    private int damage;
    private boolean hasTag;
    private NBTTagCompound tag;
    private boolean valid = true;

    public CalculatorChoiceMessage() {}

    private CalculatorChoiceMessage(byte operation, ItemStack item) {
        this.operation = operation;
        if (operation < OP_CYCLE_RECIPE || operation > OP_LAST) {
            this.valid = false;
            return;
        }
        if (item == null || item.getItem() == null) {
            this.valid = false;
            return;
        }
        int id;
        try {
            id = Item.getIdFromItem(item.getItem());
        } catch (RuntimeException e) {
            id = -1;
        } catch (LinkageError e) {
            id = -1;
        }
        int itemDamage = item.getItemDamage();
        if (id <= 0 || itemDamage < 0 || itemDamage > Short.MAX_VALUE) {
            this.valid = false;
            return;
        }
        this.itemId = id;
        this.damage = itemDamage;
        if (item.stackTagCompound != null) {
            this.hasTag = true;
            this.tag = (NBTTagCompound) item.stackTagCompound.copy();
        }
    }

    public static CalculatorChoiceMessage cycleRecipe(ItemStack item) {
        return new CalculatorChoiceMessage(OP_CYCLE_RECIPE, item);
    }

    public static CalculatorChoiceMessage toggleBase(ItemStack item) {
        return new CalculatorChoiceMessage(OP_TOGGLE_BASE, item);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() < 13 || buf.readableBytes() > CalculatorLimits.MAX_REQUEST_BYTES) {
                valid = false;
                return;
            }
            operation = buf.readByte();
            itemId = buf.readInt();
            damage = buf.readInt();
            hasTag = buf.readBoolean();
            if (hasTag) {
                tag = ByteBufUtils.readTag(buf);
                if (tag == null) {
                    valid = false;
                    return;
                }
            }
            if (buf.readableBytes() != 0) {
                valid = false;
                return;
            }
            if (operation < OP_CYCLE_RECIPE || operation > OP_LAST
                || itemId <= 0
                || damage < 0
                || damage > Short.MAX_VALUE) {
                valid = false;
            }
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(operation);
        buf.writeInt(itemId);
        buf.writeInt(damage);
        buf.writeBoolean(hasTag);
        if (hasTag) {
            ByteBufUtils.writeTag(buf, tag);
        }
    }

    public boolean isValid() {
        return valid;
    }

    public byte getOperation() {
        return operation;
    }

    public ItemStack getTargetStack() {
        if (!valid || itemId <= 0) {
            return null;
        }
        Item item = Item.getItemById(itemId);
        if (item == null) {
            return null;
        }
        ItemStack stack = new ItemStack(item, 1, damage);
        if (hasTag && tag != null) {
            stack.stackTagCompound = (NBTTagCompound) tag.copy();
        }
        return stack;
    }

    public static final class Handler implements IMessageHandler<CalculatorChoiceMessage, IMessage> {

        @Override
        public IMessage onMessage(final CalculatorChoiceMessage message, MessageContext ctx) {
            if (message == null || !message.isValid() || ctx == null || ctx.side != Side.SERVER) {
                return null;
            }
            try {
                final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                if (player != null) {
                    CalculatorServer.enqueueChoice(player, message);
                }
            } catch (RuntimeException e) {
                SccPort.LOG.warn("Ignoring invalid calculator choice", e);
            }
            return null;
        }
    }
}
