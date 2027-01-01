/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wireless Terminal item adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WirelessTerminalItem.java and WirelessAccess.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wireless;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.terminal.TerminalGuiHandler;
import io.github.miguelsilvaporto.sccport.terminal.TerminalMod;

/** The Wireless Terminal and Wireless Crafting Terminal items. */
public class WirelessTerminalItem extends Item {

    private final boolean crafting;

    public WirelessTerminalItem(boolean crafting) {
        this.crafting = crafting;
        setMaxStackSize(1);
        setUnlocalizedName(crafting ? "wireless_crafting_terminal" : "wireless_terminal");
        setTextureName(SccPort.MODID + ":" + (crafting ? "wireless_crafting_terminal" : "wireless_terminal"));
    }

    public boolean crafting() {
        return crafting;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (stack != null && player != null && world != null && !world.isRemote) {
            if (player.isSneaking()) {
                if (WirelessAccess.findAny(player) != null) {
                    player.openGui(
                        TerminalMod.instance,
                        TerminalGuiHandler.GUI_RESTOCK,
                        world,
                        (int) Math.floor(player.posX),
                        (int) Math.floor(player.posY),
                        (int) Math.floor(player.posZ));
                }
            } else {
                WirelessAccess.open(player, stack, crafting);
            }
        }
        return stack;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        WirelessLink link = WirelessLink.read(stack);
        if (link == null) {
            TooltipLines
                .add(tooltip, EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.tip.wireless.unlinked"));
        } else {
            TooltipLines.add(
                tooltip,
                EnumChatFormatting.GRAY
                    + StatCollector.translateToLocalFormatted("scc.tip.wireless.linked", link.x(), link.y(), link.z()));
            TooltipLines.add(
                tooltip,
                EnumChatFormatting.DARK_GRAY
                    + StatCollector.translateToLocalFormatted("scc.tip.wireless.dimension", link.dimension()));
        }
        TooltipLines.add(
            tooltip,
            EnumChatFormatting.GRAY + StatCollector
                .translateToLocal(crafting ? "scc.tip.wireless_crafting_terminal" : "scc.tip.wireless_terminal"));
        RestockConfig restock = RestockConfig.of(stack);
        if (restock.active()) {
            StringBuilder summary = new StringBuilder();
            if (!restock.items()
                .isEmpty()) {
                summary.append(
                    restock.items()
                        .size())
                    .append("x ")
                    .append(StatCollector.translateToLocal("scc.gui.restock.kinds"));
            }
            appendSummary(summary, restock.fluids(), "scc.gui.restock.fluids");
            appendSummary(summary, restock.energy(), "scc.gui.restock.energy");
            appendSummary(summary, restock.repair(), "scc.gui.restock.repair");
            appendSummary(summary, restock.quests(), "scc.gui.restock.quests");
            appendSummary(summary, restock.feed(), "scc.gui.restock.feed");
            appendSummary(summary, restock.magnet(), "scc.gui.restock.magnet");
            TooltipLines.add(
                tooltip,
                EnumChatFormatting.AQUA
                    + StatCollector.translateToLocalFormatted("scc.tip.restock.on", summary.toString()));
        } else {
            TooltipLines
                .add(tooltip, EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.tip.restock.off"));
        }
    }

    private static void appendSummary(StringBuilder summary, boolean on, String key) {
        if (!on) {
            return;
        }
        if (summary.length() > 0) {
            summary.append(", ");
        }
        summary.append(StatCollector.translateToLocal(key));
    }
}
