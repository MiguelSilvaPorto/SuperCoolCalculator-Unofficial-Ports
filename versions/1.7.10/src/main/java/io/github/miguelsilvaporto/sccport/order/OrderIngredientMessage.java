package io.github.miguelsilvaporto.sccport.order;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Server to client: one encoded ingredient option list, at most {@link OrderLimits#MAX_INGREDIENT_BYTES}. */
public final class OrderIngredientMessage implements IMessage {

    private byte[] data = new byte[0];
    private boolean valid = true;

    public OrderIngredientMessage() {}

    public OrderIngredientMessage(byte[] data) {
        if (data == null || data.length > OrderLimits.MAX_INGREDIENT_BYTES) {
            valid = false;
            this.data = new byte[0];
        } else {
            this.data = data;
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() < 4) {
                valid = false;
                return;
            }
            int length = buf.readInt();
            if (length < 0 || length > OrderLimits.MAX_INGREDIENT_BYTES || buf.readableBytes() != length) {
                valid = false;
                return;
            }
            data = new byte[length];
            buf.readBytes(data);
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(data.length);
        buf.writeBytes(data);
    }

    public boolean isValid() {
        return valid;
    }

    public byte[] getData() {
        return data;
    }
}
