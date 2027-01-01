package io.github.miguelsilvaporto.sccport.order;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Client to server: ask for an order plan for an item and amount at the open terminal. */
public final class OrderPlanRequestMessage implements IMessage {

    public static final byte KEEP = 0;
    public static final byte PLAIN_ONLY = 1;
    public static final byte ALLOW_ENCHANTED = 2;

    private int x;
    private int y;
    private int z;
    private int nonce;
    private int amount;
    private boolean maxRequest;
    private byte enchanted = KEEP;
    private boolean hasItem;
    private int itemId;
    private int damage;
    private boolean hasTag;
    private NBTTagCompound tag;
    private boolean valid = true;

    public OrderPlanRequestMessage() {}

    public OrderPlanRequestMessage(int x, int y, int z, int nonce, ItemStack target, int amount) {
        this(x, y, z, nonce, target, amount, false);
    }

    public OrderPlanRequestMessage(int x, int y, int z, int nonce, ItemStack target, int amount, boolean maxRequest) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.nonce = nonce;
        this.amount = amount;
        this.maxRequest = maxRequest;
        if (target != null && target.getItem() != null) {
            this.hasItem = true;
            this.itemId = Item.getIdFromItem(target.getItem());
            this.damage = target.getItemDamage();
            if (target.stackTagCompound != null) {
                this.hasTag = true;
                this.tag = (NBTTagCompound) target.stackTagCompound.copy();
            }
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() > OrderLimits.MAX_REQUEST_BYTES) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            nonce = buf.readInt();
            amount = buf.readInt();
            maxRequest = buf.readBoolean();
            enchanted = buf.readByte();
            hasItem = buf.readBoolean();
            if (hasItem) {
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
        buf.writeInt(nonce);
        buf.writeInt(amount);
        buf.writeBoolean(maxRequest);
        buf.writeByte(enchanted);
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

    /** Changes the player's own switch for enchanted ingredients before planning. */
    public OrderPlanRequestMessage enchanted(byte wish) {
        enchanted = wish;
        return this;
    }

    public byte getEnchanted() {
        return enchanted;
    }

    public boolean isValid() {
        return valid;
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

    public int getNonce() {
        return nonce;
    }

    public int getAmount() {
        return amount;
    }

    /** True when the client asks for the largest craftable amount instead of a plan. */
    public boolean isMaxRequest() {
        return maxRequest;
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
