/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tooltips, colours and formatted numbers of the orbit satellites,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/OrbitFormationItem.java,
 * gear/OrbitSatelliteItem.java, gear/ConstellationExpansionItem.java and client/gear/ConstellationPedestalScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.List;
import java.util.Locale;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;

/** Shared text helpers of the orbit package. */
public final class OrbitText {

    private static final int[] RGB = { 0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
        0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF };
    private static final EnumChatFormatting[] CODES = { EnumChatFormatting.BLACK, EnumChatFormatting.DARK_BLUE,
        EnumChatFormatting.DARK_GREEN, EnumChatFormatting.DARK_AQUA, EnumChatFormatting.DARK_RED,
        EnumChatFormatting.DARK_PURPLE, EnumChatFormatting.GOLD, EnumChatFormatting.GRAY, EnumChatFormatting.DARK_GRAY,
        EnumChatFormatting.BLUE, EnumChatFormatting.GREEN, EnumChatFormatting.AQUA, EnumChatFormatting.RED,
        EnumChatFormatting.LIGHT_PURPLE, EnumChatFormatting.YELLOW, EnumChatFormatting.WHITE };

    private OrbitText() {}

    /** The nearest of the 16 colours a 1.7.10 tooltip can show for an original 24-bit colour. */
    public static EnumChatFormatting chatColor(int rgb) {
        int best = Integer.MAX_VALUE;
        EnumChatFormatting result = EnumChatFormatting.WHITE;
        for (int i = 0; i < RGB.length; i++) {
            int dr = (rgb >> 16 & 255) - (RGB[i] >> 16 & 255);
            int dg = (rgb >> 8 & 255) - (RGB[i] >> 8 & 255);
            int db = (rgb & 255) - (RGB[i] & 255);
            int distance = dr * dr + dg * dg + db * db;
            if (distance < best) {
                best = distance;
                result = CODES[i];
            }
        }
        return result;
    }

    /** Original fmt: two decimals with trailing zeros and the dot removed. */
    public static String fmt(float value) {
        String text = String.format(Locale.ROOT, "%.2f", value);
        while (text.endsWith("0")) {
            text = text.substring(0, text.length() - 1);
        }
        return text.endsWith(".") ? text.substring(0, text.length() - 1) : text;
    }

    public static void add(List<String> lines, String text) {
        TooltipLines.add(lines, text);
    }

    public static void add(List<String> lines, EnumChatFormatting colour, String text) {
        TooltipLines.add(lines, (colour == null ? "" : colour.toString()) + text);
    }

    public static void tipLines(String gadget, List<String> lines) {
        for (int i = 1; i <= 6; i++) {
            String key = "scc.gadget." + gadget + ".tip" + i;
            if (!StatCollector.canTranslate(key)) {
                break;
            }
            add(lines, EnumChatFormatting.GRAY, StatCollector.translateToLocal(key));
        }
    }

    public static String tr(String key, Object... arguments) {
        return arguments == null || arguments.length == 0 ? StatCollector.translateToLocal(key)
            : StatCollector.translateToLocalFormatted(key, arguments);
    }

    /** Short message above the hotbar (original displayClientMessage(..., true)). */
    public static void message(EntityPlayer player, EnumChatFormatting colour, String key, Object... arguments) {
        if (player == null) {
            return;
        }
        if (!OrbitNotices.send(player, colour == null ? EnumChatFormatting.WHITE : colour, key, arguments)) {
            IChatComponent message = new ChatComponentTranslation(key, arguments);
            message.getChatStyle()
                .setColor(colour == null ? EnumChatFormatting.WHITE : colour);
            player.addChatMessage(message);
            PlayerItems.changed(player);
        }
    }
}
