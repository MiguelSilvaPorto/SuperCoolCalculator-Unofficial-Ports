/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Actions of the wireless terminal: open restock, toggle magnet, toggle feeding.
 */
package io.github.miguelsilvaporto.sccport.wireless.network;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.terminal.TerminalGuiHandler;
import io.github.miguelsilvaporto.sccport.terminal.TerminalMod;
import io.github.miguelsilvaporto.sccport.wireless.MagnetPickup;
import io.github.miguelsilvaporto.sccport.wireless.RestockConfig;
import io.github.miguelsilvaporto.sccport.wireless.WirelessAccess;
import io.netty.buffer.ByteBuf;

/** Client-to-server toggle/action of the wireless terminal. */
public final class WirelessToolMessage implements IMessage {

    public static final int OPEN_RESTOCK = 0;
    public static final int TOGGLE_MAGNET = 1;
    public static final int OPEN_CONTROLLER = 2;
    /** Asked once a second by the open window. */
    public static final int REFRESH_CONTROLLER = 3;
    public static final int TOGGLE_FEED = 4;

    private int action;
    private boolean valid;

    public WirelessToolMessage() {}

    public WirelessToolMessage(int action) {
        this.action = action;
        this.valid = validAction(action);
    }

    public int action() {
        return action;
    }

    public static boolean validAction(int action) {
        return action >= OPEN_RESTOCK && action <= TOGGLE_FEED;
    }

    public boolean isValid() {
        return valid && validAction(action);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        valid = false;
        if (buf == null || buf.readableBytes() != 4) {
            return;
        }
        action = buf.readInt();
        valid = validAction(action);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(action);
    }

    public static final class Handler implements IMessageHandler<WirelessToolMessage, IMessage> {

        @Override
        public IMessage onMessage(WirelessToolMessage message, MessageContext ctx) {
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
            ItemStack terminal = WirelessAccess.findAny(player);
            if (terminal == null) {
                player.addChatMessage(new ChatComponentTranslation("scc.msg.wireless.none"));
                return null;
            }
            if (message.action() == OPEN_CONTROLLER || message.action() == REFRESH_CONTROLLER) {
                RemoteControllerMessage.answer(player, terminal, message.action() == OPEN_CONTROLLER);
                return null;
            }
            if (message.action() == OPEN_RESTOCK) {
                player.openGui(
                    TerminalMod.instance,
                    TerminalGuiHandler.GUI_RESTOCK,
                    player.worldObj,
                    MathHelper.floor_double(player.posX),
                    MathHelper.floor_double(player.posY),
                    MathHelper.floor_double(player.posZ));
                return null;
            }
            RestockConfig config = RestockConfig.of(terminal);
            RestockConfig next;
            String label;
            boolean on;
            if (message.action() == TOGGLE_MAGNET) {
                on = !config.magnet();
                next = config.withMagnet(on, config.magnetBlacklist(), config.magnetFilter());
                label = "scc.gui.restock.magnet";
                MagnetPickup.forget(player);
            } else {
                on = !config.feed();
                next = config.withFeed(on, config.feedBlacklist(), config.feedFilter());
                label = "scc.gui.restock.feed";
            }
            next.saveTo(terminal);
            PlayerItems.changed(player);
            player.addChatMessage(
                new ChatComponentTranslation(
                    "scc.msg.wireless.toggled",
                    new ChatComponentTranslation(label),
                    new ChatComponentTranslation(on ? "scc.settings.on" : "scc.settings.off")));
            return null;
        }
    }
}
