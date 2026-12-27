package io.github.miguelsilvaporto.sccport.craft;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.netty.buffer.ByteBuf;

/** Server to client: state of the recipe scan. */
public final class RecipeProgressMessage implements IMessage {

    private static final int BYTES = 11;

    private RecipeProgress progress = new RecipeProgress(RecipeProgress.NONE, 0, 0, 0);

    public RecipeProgressMessage() {}

    public RecipeProgressMessage(RecipeProgress progress) {
        this.progress = progress;
    }

    public RecipeProgress progress() {
        return progress;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        if (buf.readableBytes() >= BYTES) {
            progress = new RecipeProgress(buf.readByte(), buf.readShort(), buf.readInt(), buf.readInt());
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(progress.state);
        buf.writeShort(progress.permille);
        buf.writeInt(progress.done);
        buf.writeInt(progress.total);
    }

    public static final class Handler implements IMessageHandler<RecipeProgressMessage, IMessage> {

        @Override
        public IMessage onMessage(RecipeProgressMessage message, MessageContext ctx) {
            if (message != null && ctx != null && ctx.side == Side.CLIENT && SccPort.proxy != null) {
                SccPort.proxy.handleRecipeProgress(message.progress());
            }
            return null;
        }
    }
}
