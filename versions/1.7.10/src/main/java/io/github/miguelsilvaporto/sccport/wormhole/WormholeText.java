/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Notice and dimension texts adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/SccNotices.java and network/Wormhole*.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

import io.github.miguelsilvaporto.sccport.lang.ChatNumbers;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;

/** Chat notices, formatted numbers, gate names and dimension labels of the wormhole feature. */
public final class WormholeText {

    private WormholeText() {}

    public static String sanitizeLabel(String text) {
        if (text == null) {
            return "";
        }
        String clean = text.replaceAll("[\\p{Cntrl}\u00a7]", "")
            .trim();
        return clean.length() > 48 ? clean.substring(0, 48) : clean;
    }

    /** Localized default gate name or the custom label. */
    public static String gateName(String label) {
        if (label != null && !label.isEmpty()) {
            return label;
        }
        String fallback = StatCollector.translateToLocal("tile.wormhole_gate.name");
        return fallback == null || fallback.isEmpty() ? "Wormhole Gate" : fallback;
    }

    public static IChatComponent gateComponent(String label) {
        return label != null && !label.isEmpty() ? new ChatComponentText(label)
            : new ChatComponentTranslation("tile.wormhole_gate.name");
    }

    public static String dimensionKey(int dimension) {
        if (dimension == 0) {
            return "scc.gui.wormhole.dim.overworld";
        }
        if (dimension == -1) {
            return "scc.gui.wormhole.dim.the_nether";
        }
        if (dimension == 1) {
            return "scc.gui.wormhole.dim.the_end";
        }
        return null;
    }

    /** Plain dimension name for the window and messages. */
    public static String dimensionName(int dimension) {
        String key = dimensionKey(dimension);
        if (key != null) {
            String translated = StatCollector.translateToLocal(key);
            if (translated != null && !translated.isEmpty() && !key.equals(translated)) {
                return translated;
            }
        }
        String provider = providerName(dimension);
        return provider == null || provider.isEmpty() ? "Dim " + dimension : provider;
    }

    /** Dimension name as a chat component; known vanilla dimensions translate on the client. */
    public static IChatComponent dimensionComponent(int dimension) {
        String key = dimensionKey(dimension);
        if (key != null) {
            return new ChatComponentTranslation(key);
        }
        return new ChatComponentText(dimensionName(dimension));
    }

    private static String providerName(int dimension) {
        try {
            World world = DimensionManager.getWorld(dimension);
            if (world != null && world.provider != null) {
                return world.provider.getDimensionName();
            }
        } catch (Throwable ignored) {
            // fall through to the provider type
        }
        try {
            net.minecraftforge.common.DimensionManager.getProvider(dimension);
            return DimensionManager.getProvider(dimension)
                .getDimensionName();
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void say(EntityPlayer player, String key, Object... args) {
        send(player, EnumChatFormatting.WHITE, true, key, args);
    }

    public static void warn(EntityPlayer player, String key, Object... args) {
        send(player, EnumChatFormatting.RED, false, key, args);
    }

    private static void send(EntityPlayer player, EnumChatFormatting colour, boolean actionBar, String key,
        Object... args) {
        if (player == null || key == null) {
            return;
        }
        ChatComponentTranslation message = new ChatComponentTranslation(key, ChatNumbers.args(args));
        message.getChatStyle()
            .setColor(colour);
        if (actionBar) {
            SccNotices.actionBar(player, message);
        } else {
            player.addChatMessage(message);
        }
    }
}
