package io.github.miguelsilvaporto.sccport.order;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.network.ByteBufUtils;
import io.netty.buffer.ByteBuf;

/** Small item stack wire helpers shared by the tree/choice request and answer packets. */
final class OrderPacketStacks {

    private OrderPacketStacks() {}

    /** Writes presence and the item fields; unresolved item ids are kept as 0 and rejected there. */
    static void write(ByteBuf buf, ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            buf.writeBoolean(false);
            return;
        }
        buf.writeBoolean(true);
        buf.writeInt(Item.getIdFromItem(stack.getItem()));
        buf.writeInt(stack.getItemDamage());
        NBTTagCompound tag = stack.stackTagCompound;
        buf.writeBoolean(tag != null);
        if (tag != null) {
            ByteBufUtils.writeTag(buf, tag);
        }
    }

    /** Reads a stack written by {@link #write}; returns null when absent or unknown on this side. */
    static ItemStack read(ByteBuf buf) {
        if (!buf.readBoolean()) {
            return null;
        }
        int id = buf.readInt();
        int damage = buf.readInt();
        boolean hasTag = buf.readBoolean();
        NBTTagCompound tag = null;
        if (hasTag) {
            tag = ByteBufUtils.readTag(buf);
            if (tag == null) {
                throw new IllegalArgumentException("missing stack tag");
            }
        }
        Item item = Item.getItemById(id);
        if (item == null) {
            return null;
        }
        ItemStack stack = new ItemStack(item, 1, damage);
        if (tag != null) {
            stack.stackTagCompound = (NBTTagCompound) tag.copy();
        }
        return stack;
    }
}
