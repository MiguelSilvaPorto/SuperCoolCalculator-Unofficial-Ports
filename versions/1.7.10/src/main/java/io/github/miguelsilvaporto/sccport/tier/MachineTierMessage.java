package io.github.miguelsilvaporto.sccport.tier;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.controller.NetworkStorage;
import io.github.miguelsilvaporto.sccport.lang.ChatNumbers;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.netty.buffer.ByteBuf;

/** Client request to upgrade a placed upgradable machine in place using network stones. */
public class MachineTierMessage implements IMessage {

    public static final int ACTION_UPGRADE = 1;

    private int x;
    private int y;
    private int z;
    private int action;
    private int targetOrdinal;

    public MachineTierMessage() {}

    public MachineTierMessage(int x, int y, int z, int action, int targetOrdinal) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.action = action;
        this.targetOrdinal = targetOrdinal;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        action = buf.readByte();
        targetOrdinal = buf.readByte();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeByte(action);
        buf.writeByte(targetOrdinal);
    }

    public static class Handler implements IMessageHandler<MachineTierMessage, IMessage> {

        @Override
        public IMessage onMessage(MachineTierMessage message, MessageContext ctx) {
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
            if (!SccSecurity
                .checkNear(player, player.worldObj, message.x, message.y, message.z, SccSecurity.Right.BUILD)) {
                return null;
            }
            Block block = player.worldObj.getBlock(message.x, message.y, message.z);
            if (!(block instanceof Upgradable)) {
                return null;
            }
            Upgradable upgradable = (Upgradable) block;
            SccTier now = upgradable.tier();
            SccTier target = fromOrdinal(message.targetOrdinal);
            if (now == null || target == null || target.ordinal() <= now.ordinal()) {
                return null;
            }
            Block upgraded = upgradable.upgradedBlock(target);
            if (upgraded == null) {
                return null;
            }
            if (message.action != ACTION_UPGRADE) {
                return null;
            }
            NetworkView view = NetworkCache.view(player.worldObj, message.x, message.y, message.z);
            NetworkStorage storage = new NetworkStorage(view);
            MachineTierAction.Result result = MachineTierAction
                .consumeStones(now, target, upgradable.upgradeCost(), storage);
            if (result != MachineTierAction.Result.OK) {
                player.addChatMessage(new ChatComponentTranslation("scc.msg.machinetier.nostones"));
                return null;
            }
            boolean swapped = TierUpgrades.swap(player.worldObj, message.x, message.y, message.z, upgraded);
            if (!swapped) {
                // give stones back
                for (java.util.Map.Entry<net.minecraft.item.Item, Integer> entry : MachineTierAction
                    .stonesFor(now, target, upgradable.upgradeCost())
                    .entrySet()) {
                    storage.give(
                        io.github.miguelsilvaporto.sccport.storage.ItemKey
                            .of(new net.minecraft.item.ItemStack(entry.getKey(), 1, 0)),
                        entry.getValue()
                            .longValue());
                }
                player.addChatMessage(new ChatComponentTranslation("scc.msg.upgrade.failed"));
                return null;
            }
            player.addChatMessage(
                new ChatComponentTranslation(
                    "scc.msg.upgrade.done",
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
