/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Text resolution for the SCC Manual, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/guide/Guide.java and GuideScreen.java (cell keys and chapter titles).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.guide;

import java.util.List;
import java.util.Locale;

import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.lang.TextFormat;

/** Translation helpers that also work before a language file is joined in headless tests. */
public final class GuideText {

    private GuideText() {}

    public static String tr(String key) {
        if (key == null || key.isEmpty()) {
            return "";
        }
        try {
            if (StatCollector.canTranslate(key)) {
                String translated = StatCollector.translateToLocal(key);
                if (translated != null && !translated.isEmpty()) {
                    return TextFormat.unescapedPercent(translated);
                }
            }
        } catch (Throwable ignored) {
            // Headless tests have no language map loaded; fall back to the key.
        }
        return key;
    }

    public static String trFormatted(String key, Object... args) {
        if (key == null || key.isEmpty()) {
            return "";
        }
        try {
            if (StatCollector.canTranslate(key)) {
                String translated = StatCollector.translateToLocalFormatted(key, args);
                if (translated != null && !translated.isEmpty()) {
                    return translated;
                }
            }
        } catch (Throwable ignored) {
            // Fall back to the key with simple %s replacement.
        }
        String text = tr(key);
        if (args != null) {
            for (Object arg : args) {
                int at = text.indexOf("%s");
                if (at < 0) {
                    break;
                }
                text = text.substring(0, at) + String.valueOf(arg) + text.substring(at + 2);
            }
        }
        return text;
    }

    public static String chapterTitle(Guide.Chapter chapter) {
        return chapter == null ? "" : tr("scc.guide.chapter." + chapter.id());
    }

    public static String itemName(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return "";
        }
        try {
            String name = stack.getDisplayName();
            if (name != null && !name.isEmpty()) {
                return name;
            }
        } catch (Throwable ignored) {
            // Fall through to the unlocalized name.
        }
        try {
            return stack.getUnlocalizedName();
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** Text shown by a guide part, without the item icon name prefix. */
    public static String partText(Guide.Part part) {
        if (part == null) {
            return "";
        }
        switch (part.kind()) {
            case HEAD:
            case TEXT:
            case BULLET:
            case NOTE:
                return tr(part.key());
            case ITEM:
                return tr(part.key());
            case LINK:
                return tr("scc.guide.chapter." + part.key());
            case HEADROW:
            case ROW:
                return cells(part.cells());
            case RECIPE:
                return itemName(part.icon());
            default:
                return "";
        }
    }

    public static String cells(List<String> cells) {
        if (cells == null || cells.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                builder.append("  ");
            }
            builder.append(cell(cells.get(i)));
        }
        return builder.toString();
    }

    /**
     * A table cell is either a translation key (contains a dot and starts with a known prefix) or
     * a literal looked up as {@code scc.guide.cell.<slug>} like the original GuideScreen.
     */
    public static String cell(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        if (isKey(value)) {
            return tr(value);
        }
        String slug = slug(value);
        if (!slug.isEmpty()) {
            String key = "scc.guide.cell." + slug;
            try {
                if (StatCollector.canTranslate(key)) {
                    return TextFormat.unescapedPercent(StatCollector.translateToLocal(key));
                }
            } catch (Throwable ignored) {
                // no language map
            }
        }
        return value;
    }

    private static boolean isKey(String value) {
        return value.indexOf('.') > 0 && (value.startsWith("scc.") || value.startsWith("item.")
            || value.startsWith("tile.")
            || value.startsWith("container."));
    }

    static String slug(String value) {
        return value.toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "_")
            .replaceAll("^_+|_+$", "");
    }
}
