/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client to server: ask the cost calculator for the base resources, steps and tree of an item
 * amount. Needs no storage network or open terminal; the server validates existence and amount.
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

/** Cost calculator request with every field validated again on the server. */
public final class CalculatorRequestMessage implements IMessage {

    private int nonce;
    private long amount;
    private boolean hasItem;
    private int itemId = -1;
    private int damage;
    private boolean hasTag;
    private NBTTagCompound tag;
    private boolean valid = true;

    public CalculatorRequestMessage() {}

    private CalculatorRequestMessage(int nonce, ItemStack target, long amount) {
        this.nonce = nonce;
        this.amount = amount;
        if (target == null || target.getItem() == null) {
            valid = false;
            return;
        }
        int id;
        try {
            id = Item.getIdFromItem(target.getItem());
        } catch (RuntimeException e) {
            id = -1;
        } catch (LinkageError e) {
            id = -1;
        }
        if (id <= 0 || !CalculatorLimits.validAmount(amount)) {
            valid = false;
            return;
        }
        this.hasItem = true;
        this.itemId = id;
        this.damage = target.getItemDamage();
        if (damage < 0 || damage > Short.MAX_VALUE) {
            valid = false;
            return;
        }
        if (target.stackTagCompound != null) {
            this.hasTag = true;
            this.tag = (NBTTagCompound) target.stackTagCompound.copy();
        }
    }

    public static CalculatorRequestMessage forItem(int nonce, ItemStack target, long amount) {
        return new CalculatorRequestMessage(nonce, target, amount);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() < 18 || buf.readableBytes() > CalculatorLimits.MAX_REQUEST_BYTES) {
                valid = false;
                return;
            }
            nonce = buf.readInt();
            amount = buf.readInt();
            hasItem = buf.readBoolean();
            if (!hasItem) {
                valid = false;
                return;
            }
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
            if (itemId <= 0 || damage < 0 || damage > Short.MAX_VALUE || !CalculatorLimits.validAmount(amount)) {
                valid = false;
            }
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(nonce);
        buf.writeInt((int) amount);
        buf.writeBoolean(hasItem);
        if (hasItem) {
            buf.writeInt(itemId);
            buf.writeInt(damage);
            buf.writeBoolean(hasTag);
            if (hasTag) {
                ByteBufUtils.writeTag(buf, tag);
            }
        }
    }

    public boolean isValid() {
        return valid;
    }

    public int getNonce() {
        return nonce;
    }

    public long getAmount() {
        return amount;
    }

    /** Resolves the target on the server; unknown or missing items answer null. */
    public ItemStack getTargetStack() {
        if (!hasItem || itemId <= 0) {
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

    public static final class Handler implements IMessageHandler<CalculatorRequestMessage, IMessage> {

        @Override
        public IMessage onMessage(final CalculatorRequestMessage message, MessageContext ctx) {
            if (message == null || !message.isValid() || ctx == null || ctx.side != Side.SERVER) {
                return null;
            }
            try {
                final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                if (player != null) {
                    CalculatorServer.enqueueRequest(player, message);
                }
            } catch (RuntimeException e) {
                SccPort.LOG.warn("Ignoring invalid calculator request", e);
            }
            return null;
        }
    }
}
