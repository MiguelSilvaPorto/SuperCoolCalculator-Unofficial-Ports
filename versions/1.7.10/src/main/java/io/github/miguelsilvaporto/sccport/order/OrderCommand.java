package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;

import io.github.miguelsilvaporto.sccport.terminal.TileEntityNetworkAntenna;
import io.github.miguelsilvaporto.sccport.wireless.WirelessAccess;

/** {@code /scc order <item> [amount]}: orders through the linked wireless terminal in the inventory. */
public final class OrderCommand {

    private OrderCommand() {}

    public static void run(ICommandSender sender, String[] args) {
        if (!(sender instanceof EntityPlayerMP)) {
            say(sender, "scc.cmd.order.needplayer");
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        int amount = args.length < 2 ? 0 : amountOf(args.length > 2 ? args[2] : "1");
        if (amount <= 0) {
            say(sender, "scc.cmd.order.usage");
            return;
        }
        ItemStack item = itemOf(args[1]);
        if (item == null) {
            say(sender, "scc.cmd.order.unknown", args[1]);
            return;
        }
        ItemStack terminal = WirelessAccess.findAny(player);
        if (terminal == null) {
            say(sender, "scc.cmd.order.noterminal");
            return;
        }
        TileEntityNetworkAntenna antenna = WirelessAccess.antenna(player, terminal);
        if (antenna == null) {
            say(sender, "scc.msg.wireless.noantenna");
            return;
        }
        if (!WirelessAccess.inRange(player, antenna)) {
            say(sender, "scc.msg.wireless.outofrange", Integer.valueOf(antenna.range()));
            return;
        }
        say(sender, "scc.cmd.order.planning", Integer.valueOf(amount), item.func_151000_E());
        OrderServer.handleRemoteOrder(
            player,
            antenna.getWorldObj(),
            new OrderRequestMessage(antenna.xCoord, antenna.yCoord, antenna.zCoord, item, amount));
    }

    /** The amount, or 0 when it is none or too large. */
    static int amountOf(String text) {
        try {
            int amount = Integer.parseInt(text);
            return amount > 0 && OrderValidation.validAmount(amount) ? amount : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** The item of "mod:name" or "mod:name:damage"; without a mod it is one of Minecraft. Null when unknown. */
    static ItemStack itemOf(String text) {
        String name = text.indexOf(':') < 0 ? "minecraft:" + text : text;
        Object item = Item.itemRegistry.getObject(name);
        int damage = 0;
        int last = name.lastIndexOf(':');
        if (!(item instanceof Item) && name.indexOf(':') < last) {
            try {
                damage = Integer.parseInt(name.substring(last + 1));
            } catch (NumberFormatException e) {
                return null;
            }
            item = Item.itemRegistry.getObject(name.substring(0, last));
        }
        return item instanceof Item && damage >= 0 && damage < Short.MAX_VALUE ? new ItemStack((Item) item, 1, damage)
            : null;
    }

    /** Names of all items that begin with what was typed. */
    public static String[] suggestions(String typed) {
        List<String> names = new ArrayList<String>();
        for (Object name : Item.itemRegistry.getKeys()) {
            if (String.valueOf(name)
                .startsWith(typed)) {
                names.add(String.valueOf(name));
                if (names.size() >= 200) {
                    break;
                }
            }
        }
        return names.toArray(new String[0]);
    }

    private static void say(ICommandSender sender, String key, Object... arguments) {
        sender.addChatMessage(new ChatComponentTranslation(key, arguments));
    }
}
