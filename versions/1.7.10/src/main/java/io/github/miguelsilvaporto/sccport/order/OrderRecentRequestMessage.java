package io.github.miguelsilvaporto.sccport.order;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Client to server: request the recent orders of the open terminal or forget one entry. */
public final class OrderRecentRequestMessage implements IMessage {

    public static final byte OP_GET = 0;
    public static final byte OP_FORGET = 1;

    private int x;
    private int y;
    private int z;
    private byte operation;
    private boolean hasItem;
    private int itemId;
    private int damage;
    private boolean hasTag;
    private NBTTagCompound tag;
    private boolean valid = true;

    public OrderRecentRequestMessage() {}

    private OrderRecentRequestMessage(int x, int y, int z, byte operation) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.operation = operation;
    }

    public static OrderRecentRequestMessage get(int x, int y, int z) {
        return new OrderRecentRequestMessage(x, y, z, OP_GET);
    }

    public static OrderRecentRequestMessage forget(int x, int y, int z, ItemStack target) {
        OrderRecentRequestMessage message = new OrderRecentRequestMessage(x, y, z, OP_FORGET);
        if (target != null && target.getItem() != null) {
            message.hasItem = true;
            message.itemId = Item.getIdFromItem(target.getItem());
            message.damage = target.getItemDamage();
            if (target.stackTagCompound != null) {
                message.hasTag = true;
                message.tag = (NBTTagCompound) target.stackTagCompound.copy();
            }
        } else {
            message.valid = false;
        }
        return message;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() < 13 || buf.readableBytes() > OrderLimits.MAX_REQUEST_BYTES) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            operation = buf.readByte();
            if (operation != OP_GET && operation != OP_FORGET) {
                valid = false;
                return;
            }
            if (operation == OP_FORGET) {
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
            }
            if (buf.readableBytes() != 0) {
                valid = false;
            }
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeByte(operation);
        if (operation == OP_FORGET) {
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
    }

    public boolean isValid() {
        return valid;
    }

    public boolean isForget() {
        return operation == OP_FORGET;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getZ() {
        return z;
    }

    public ItemStack getTargetStack() {
        if (!hasItem) {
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
}
