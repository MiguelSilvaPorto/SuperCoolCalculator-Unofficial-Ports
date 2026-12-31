/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client to server manual machine choice of the Processing Calculator window.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.nio.charset.Charset;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.netty.buffer.ByteBuf;

/** Manual machine picker payload; the server re-checks distance, block and the picked id. */
public final class MachinePickMessage implements IMessage {

    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final int MAX_LENGTH = 128;

    private int x;
    private int y;
    private int z;
    private String machine = "";
    private String category = "";
    private boolean valid = true;

    public MachinePickMessage() {}

    public MachinePickMessage(int x, int y, int z, String machine, String category) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.machine = machine == null ? "" : machine;
        this.category = category == null ? "" : category;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() > 1024) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            machine = readText(buf);
            category = readText(buf);
            if (buf.readableBytes() > 0) {
                buf.skipBytes(buf.readableBytes());
            }
        } catch (RuntimeException error) {
            valid = false;
        }
    }

    private static String readText(ByteBuf buf) {
        int length = buf.readUnsignedShort();
        if (length > MAX_LENGTH) {
            throw new IllegalArgumentException("text too long");
        }
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        return new String(bytes, UTF8);
    }

    private static void writeText(ByteBuf buf, String text) {
        byte[] bytes = text == null ? new byte[0] : text.getBytes(UTF8);
        int length = Math.min(bytes.length, MAX_LENGTH);
        buf.writeShort(length);
        buf.writeBytes(bytes, 0, length);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        writeText(buf, machine);
        writeText(buf, category);
    }

    public boolean isValid() {
        return valid;
    }

    public static final class Handler implements IMessageHandler<MachinePickMessage, IMessage> {

        @Override
        public IMessage onMessage(MachinePickMessage message, MessageContext ctx) {
            try {
                if (message == null || !message.valid || ctx == null || ctx.getServerHandler() == null) {
                    return null;
                }
                EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                if (player == null || player.worldObj == null || player.worldObj.isRemote) {
                    return null;
                }
                World world = player.worldObj;
                if (!world.blockExists(message.x, message.y, message.z)) {
                    return null;
                }
                if (!CustomRecipeValidator.inReach(
                    player.getDistanceSq(message.x + 0.5D, message.y + 0.5D, message.z + 0.5D))) {
                    return null;
                }
                if (!(world.getBlock(message.x, message.y, message.z) instanceof BlockProcessingCalculator)) {
                    return null;
                }
                if (!SccSecurity.check(player, world, message.x, message.y, message.z, SccSecurity.Right.BUILD)) {
                    return null;
                }
                TileEntity tile = world.getTileEntity(message.x, message.y, message.z);
                if (!(tile instanceof TileEntityProcessingCalculator)) {
                    return null;
                }
                if (!MachinePickerOptions.valid(message.machine, message.category)) {
                    return null;
                }
                TileEntityProcessingCalculator calculator = (TileEntityProcessingCalculator) tile;
                calculator.setManualPick(message.machine, message.category);
                ProcessingNetwork.sendSync(player, calculator);
            } catch (Throwable ignored) {
                // forged pick payloads must never disconnect or crash the server
            }
            return null;
        }
    }
}
