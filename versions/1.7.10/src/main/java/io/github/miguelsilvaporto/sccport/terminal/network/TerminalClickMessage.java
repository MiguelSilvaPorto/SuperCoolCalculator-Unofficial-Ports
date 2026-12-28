package io.github.miguelsilvaporto.sccport.terminal.network;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.netty.buffer.ByteBuf;

/** Client request for one click in the terminal screen. The server validates all fields. */
public final class TerminalClickMessage implements IMessage {

    public static final int MAX_BYTES = NetworkMessageGuard.MAX_BYTES;

    private int x;
    private int y;
    private int z;
    private int area;
    private int button;
    private boolean shift;
    private int slot;
    private boolean hasTarget;
    private int targetItemId;
    private int targetDamage;
    private boolean hasTargetTag;
    private NBTTagCompound targetTag;
    private boolean valid = true;

    public TerminalClickMessage() {}

    public TerminalClickMessage(int x, int y, int z, int area, int button, boolean shift, int slot, ItemStack target) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.area = area;
        this.button = button;
        this.shift = shift;
        this.slot = slot;
        if (target != null && target.getItem() != null) {
            this.hasTarget = true;
            this.targetItemId = Item.getIdFromItem(target.getItem());
            this.targetDamage = target.getItemDamage();
            if (target.stackTagCompound != null) {
                this.hasTargetTag = true;
                this.targetTag = (NBTTagCompound) target.stackTagCompound.copy();
            }
        }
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
            area = buf.readInt();
            button = buf.readInt();
            shift = buf.readBoolean();
            slot = buf.readInt();
            hasTarget = buf.readBoolean();
            if (hasTarget) {
                targetItemId = buf.readInt();
                targetDamage = buf.readInt();
                hasTargetTag = buf.readBoolean();
                if (hasTargetTag) {
                    targetTag = ByteBufUtils.readTag(buf);
                    if (targetTag == null) {
                        valid = false;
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
        buf.writeInt(area);
        buf.writeInt(button);
        buf.writeBoolean(shift);
        buf.writeInt(slot);
        buf.writeBoolean(hasTarget);
        if (hasTarget) {
            buf.writeInt(targetItemId);
            buf.writeInt(targetDamage);
            buf.writeBoolean(hasTargetTag);
            if (hasTargetTag) {
                ByteBufUtils.writeTag(buf, targetTag);
            }
        }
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

    public int getArea() {
        return area;
    }

    public int getButton() {
        return button;
    }

    public boolean isShift() {
        return shift;
    }

    public int getSlot() {
        return slot;
    }

    public ItemStack getTargetStack() {
        if (!hasTarget) {
            return null;
        }
        Item item = Item.getItemById(targetItemId);
        if (item == null) {
            return null;
        }
        ItemStack stack = new ItemStack(item, 1, targetDamage);
        if (hasTargetTag && targetTag != null) {
            stack.stackTagCompound = (NBTTagCompound) targetTag.copy();
        }
        return stack;
    }
}
