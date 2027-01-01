/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client to server save/delete payload of an own recipe, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/CustomRecipePayload.java and CustomRecipePayload.handle checks.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.netty.buffer.ByteBuf;

/** Saves or deletes one own recipe; the server validates distance, block, module, slot and NBT. */
public final class CustomRecipeMessage implements IMessage {

    public static final int MAX_BYTES = NetworkMessageGuard.MAX_BYTES;

    private int x;
    private int y;
    private int z;
    private int slot;
    private NBTTagCompound recipe;
    private boolean valid = true;

    public CustomRecipeMessage() {}

    public CustomRecipeMessage(int x, int y, int z, int slot, NBTTagCompound recipe) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.slot = slot;
        this.recipe = recipe == null ? null : (NBTTagCompound) recipe.copy();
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
            slot = buf.readInt();
            recipe = ByteBufUtils.readTag(buf);
            if (recipe != null && buf.readableBytes() > 0) {
                // Unknown trailing bytes are harmless, but keep the original strict size bound.
                buf.skipBytes(buf.readableBytes());
            }
        } catch (RuntimeException e) {
            valid = false;
            recipe = null;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(slot);
        ByteBufUtils.writeTag(buf, recipe);
    }

    public boolean isValid() {
        return valid;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    public int slot() {
        return slot;
    }

    public NBTTagCompound recipe() {
        return recipe == null ? null : (NBTTagCompound) recipe.copy();
    }

    public static final class Handler implements IMessageHandler<CustomRecipeMessage, IMessage> {

        @Override
        public IMessage onMessage(CustomRecipeMessage message, MessageContext ctx) {
            try {
                if (message == null || !message.valid || ctx == null || ctx.getServerHandler() == null) {
                    return null;
                }
                EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                if (player == null || player.worldObj == null) {
                    return null;
                }
                World world = player.worldObj;
                if (!world.blockExists(message.x, message.y, message.z)) {
                    return null;
                }
                if (!CustomRecipeValidator
                    .inReach(player.getDistanceSq(message.x + 0.5D, message.y + 0.5D, message.z + 0.5D))) {
                    return null;
                }
                if (!(world.getBlock(message.x, message.y, message.z) instanceof BlockProcessingCalculator)) {
                    return null;
                }
                TileEntity tile = world.getTileEntity(message.x, message.y, message.z);
                if (!(tile instanceof TileEntityProcessingCalculator)) {
                    return null;
                }
                if (!SccSecurity.check(player, world, message.x, message.y, message.z, SccSecurity.Right.BUILD)) {
                    return null;
                }
                TileEntityProcessingCalculator calculator = (TileEntityProcessingCalculator) tile;
                if (!calculator.patternModule() || !CustomRecipeValidator.validSlot(calculator.tier(), message.slot)) {
                    return null;
                }
                boolean delete = message.recipe == null || message.recipe.hasNoTags();
                if (delete) {
                    boolean existed = calculator.recipeBook()
                        .get(message.slot) != null || calculator.recipeBook()
                            .isPending(message.slot);
                    if (!existed) {
                        return null;
                    }
                }
                boolean changed = calculator.saveCustomRecipe(message.slot, delete ? null : message.recipe);
                if (!changed) {
                    SccNotices.actionBar(player, "scc_processing.msg.custom.incomplete");
                    return null;
                }
                ProcessingNetwork.sendSync(player, calculator);
                SccNotices.actionBar(
                    player,
                    new ChatComponentTranslation(
                        delete ? "scc_processing.msg.custom.deleted" : "scc_processing.msg.custom.saved",
                        io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(message.slot + 1)));
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                    "Custom recipe request failed",
                    ignored);
                // forged or broken payloads must never disconnect or crash the player
            }
            return null;
        }
    }
}
