/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Six area fields changed in the Quarry Survey window, sent to the server.
 */
package io.github.miguelsilvaporto.sccport.sky;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.netty.buffer.ByteBuf;

/** Client-to-server area fields of the Quarry Survey Tool (exactly six bounded integers). */
public final class QuarrySurveyMessage implements IMessage {

    public static final int FIELDS = 6;
    public static final int MAX_FIELDS = 16;
    public static final int FIELD_LIMIT = 1000000;

    private int[] fields = new int[0];
    private boolean valid;

    public QuarrySurveyMessage() {}

    public QuarrySurveyMessage(int[] fields) {
        this.fields = fields == null ? new int[0] : fields.clone();
        this.valid = check();
    }

    public int[] fields() {
        return fields.clone();
    }

    public boolean isValid() {
        return valid && check();
    }

    private boolean check() {
        if (fields == null || fields.length != FIELDS) {
            return false;
        }
        for (int value : fields) {
            if (value < -FIELD_LIMIT || value > FIELD_LIMIT) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        valid = false;
        try {
            if (buf == null || buf.readableBytes() < 4) {
                return;
            }
            int count = buf.readInt();
            if (count < 0 || count > MAX_FIELDS
                || buf.readableBytes() < count * 4
                || buf.readableBytes() != count * 4) {
                return;
            }
            int[] values = new int[count];
            for (int i = 0; i < count; i++) {
                values[i] = buf.readInt();
            }
            fields = values;
            valid = check();
        } catch (RuntimeException error) {
            fields = new int[0];
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        int count = Math.min(MAX_FIELDS, fields == null ? 0 : fields.length);
        buf.writeInt(count);
        for (int i = 0; i < count; i++) {
            buf.writeInt(fields[i]);
        }
    }

    public static final class Handler implements IMessageHandler<QuarrySurveyMessage, IMessage> {

        @Override
        public IMessage onMessage(QuarrySurveyMessage message, MessageContext ctx) {
            if (message == null || !message.isValid()
                || ctx == null
                || ctx.side != Side.SERVER
                || ctx.getServerHandler() == null) {
                return null;
            }
            EntityPlayer generic = ctx.getServerHandler().playerEntity;
            if (!(generic instanceof EntityPlayerMP)) {
                return null;
            }
            EntityPlayerMP player = (EntityPlayerMP) generic;
            if (player.worldObj == null || player.worldObj.isRemote) {
                return null;
            }
            ItemStack held = player.getCurrentEquippedItem();
            if (held == null || !(held.getItem() instanceof QuarrySurveyItem)) {
                return null;
            }
            QuarrySurveyItem.setFields(held, message.fields());
            PlayerItems.changed(player);
            return null;
        }
    }
}
