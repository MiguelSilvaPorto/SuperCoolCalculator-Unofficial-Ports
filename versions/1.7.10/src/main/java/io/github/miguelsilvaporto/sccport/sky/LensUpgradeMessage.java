package io.github.miguelsilvaporto.sccport.sky;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.controller.NetworkStorage;
import io.github.miguelsilvaporto.sccport.lang.ChatNumbers;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.netty.buffer.ByteBuf;

/** Client request to swap a Sky Harvester lens for a higher one from the network. */
public class LensUpgradeMessage implements IMessage {

    private int x;
    private int y;
    private int z;
    private int targetOrdinal;

    public LensUpgradeMessage() {}

    public LensUpgradeMessage(int x, int y, int z, int targetOrdinal) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.targetOrdinal = targetOrdinal;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        targetOrdinal = buf.readByte();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeByte(targetOrdinal);
    }

    public static class Handler implements IMessageHandler<LensUpgradeMessage, IMessage> {

        @Override
        public IMessage onMessage(LensUpgradeMessage message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || player.worldObj == null || message == null) {
                return null;
            }
            if (!player.worldObj.blockExists(message.x, message.y, message.z)) {
                return null;
            }
            if (player.getDistanceSq(message.x + 0.5D, message.y + 0.5D, message.z + 0.5D) > 64.0D) {
                return null;
            }
            TileEntity tile = player.worldObj.getTileEntity(message.x, message.y, message.z);
            if (!(tile instanceof TileEntitySkyHarvester)) {
                return null;
            }
            if (!SccSecurity
                .checkNear(player, player.worldObj, message.x, message.y, message.z, SccSecurity.Right.BUILD)) {
                return null;
            }
            TileEntitySkyHarvester harvester = (TileEntitySkyHarvester) tile;
            ItemStack current = harvester.getStackInSlot(SkyHarvesterCore.SLOT_LENS);
            if (current == null || !(current.getItem() instanceof LensItem)) {
                return null;
            }
            SccTier now = ((LensItem) current.getItem()).tier();
            SccTier target = fromOrdinal(message.targetOrdinal);
            if (target == null || target.ordinal() <= now.ordinal()) {
                return null;
            }
            ItemStack targetStack = new ItemStack(Sky.LENSES[target.ordinal()], 1);
            NetworkView view = NetworkCache.view(player.worldObj, message.x, message.y, message.z);
            NetworkStorage storage = new NetworkStorage(view);
            ItemKey targetKey = ItemKey.of(targetStack);
            if (storage.count(targetKey) < 1) {
                player.addChatMessage(new ChatComponentTranslation("scc.msg.lensup.nolens"));
                return null;
            }
            // ensure old lens fits back
            ItemKey oldKey = ItemKey.of(current);
            // take new lens
            if (!storage.take(targetKey, 1)) {
                player.addChatMessage(new ChatComponentTranslation("scc.msg.lensup.nolens"));
                return null;
            }
            // return old lens
            if (!storage.give(oldKey, 1)) {
                // rollback: give new lens back
                storage.give(targetKey, 1);
                player.addChatMessage(new ChatComponentTranslation("scc.msg.lensup.full"));
                return null;
            }
            harvester.setInventorySlotContents(SkyHarvesterCore.SLOT_LENS, targetStack);
            harvester.markDirty();
            player.addChatMessage(
                new ChatComponentTranslation(
                    "scc.msg.lensup.done",
                    ChatNumbers.args(new Object[] { new ChatComponentTranslation("scc.tier." + target.id()) })));
            return null;
        }

        private static SccTier fromOrdinal(int ordinal) {
            SccTier[] values = SccTier.values();
            if (ordinal < 0 || ordinal >= values.length) {
                return null;
            }
            return values[ordinal];
        }
    }
}
