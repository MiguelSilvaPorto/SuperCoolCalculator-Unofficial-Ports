/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Draws text through the shared fitter and remembers every cut text so its full
 * wording is shown as a tooltip on hover.
 */
package io.github.miguelsilvaporto.sccport.window.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.FontRenderer;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.window.TextFit;

/** Client drawing wrapper around {@link TextFit}. */
@SideOnly(Side.CLIENT)
public final class FittedDraw {

    private static final class Cut {

        final int x;
        final int y;
        final int width;
        final int height;
        final String full;

        Cut(int x, int y, int width, int height, String full) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.full = full;
        }
    }

    private final FontRenderer font;
    private final TextFit.Width metrics;
    private final List<Cut> cuts = new ArrayList<Cut>();

    public FittedDraw(FontRenderer font) {
        this.font = font;
        this.metrics = ClientFont.width(font);
    }

    public void reset() {
        cuts.clear();
    }

    public FontRenderer font() {
        return font;
    }

    public TextFit.Width metrics() {
        return metrics;
    }

    /** Draws one line, shrinking no lower than 0.75 and cutting only when it still does not fit. */
    public TextFit.Fit text(String value, int x, int y, int maxWidth, int color) {
        TextFit.Fit fit = TextFit.single(value, maxWidth, metrics, true);
        ClientFont.draw(font, fit, x, y, color, false);
        remember(fit, x, y, maxWidth);
        return fit;
    }

    public TextFit.Fit textShadow(String value, int x, int y, int maxWidth, int color) {
        TextFit.Fit fit = TextFit.single(value, maxWidth, metrics, true);
        ClientFont.draw(font, fit, x, y, color, true);
        remember(fit, x, y, maxWidth);
        return fit;
    }

    /** Draws one line ending at {@code right}. */
    public TextFit.Fit right(String value, int right, int y, int maxWidth, int color) {
        TextFit.Fit fit = TextFit.single(value, maxWidth, metrics, true);
        int drawX = right - fit.width(metrics);
        ClientFont.draw(font, fit, drawX, y, color, false);
        remember(fit, drawX, y, maxWidth);
        return fit;
    }

    /** Centres one line inside {@code [x, x + width]}. */
    public TextFit.Fit centered(String value, int x, int y, int width, int color) {
        TextFit.Fit fit = TextFit.single(value, Math.max(0, width - 4), metrics, true);
        int drawX = x + Math.max(2, (width - fit.width(metrics)) / 2);
        ClientFont.draw(font, fit, drawX, y, color, false);
        remember(fit, x, y, width);
        return fit;
    }

    /** Draws up to {@code maxLines} wrapped lines; if more remains the full text becomes the tooltip. */
    public TextFit.Wrapped wrapped(String value, int x, int y, int maxWidth, int maxLines, int color, int lineHeight) {
        TextFit.Wrapped wrapped = TextFit.wrap(value, maxWidth, maxLines, metrics);
        int lineY = y;
        int widest = 0;
        for (String line : wrapped.lines) {
            if (font != null) {
                font.drawString(line, x, lineY, color, false);
            }
            widest = Math.max(widest, metrics.of(line));
            lineY += lineHeight;
        }
        if (wrapped.cut) {
            cuts.add(
                new Cut(
                    x,
                    y,
                    Math.min(maxWidth, Math.max(1, widest)),
                    wrapped.lines.size() * lineHeight,
                    wrapped.full));
        }
        return wrapped;
    }

    /** An item's name beside its 18 pixel slot: one line in the middle, or two lines when it is too long for one. */
    public void nameBesideSlot(String value, int x, int slotY, int maxWidth, int color) {
        if (metrics.of(value == null ? "" : value) <= maxWidth) {
            text(value, x, slotY + 5, maxWidth, color);
        } else {
            wrapped(value, x, slotY + 1, maxWidth, 2, color, 9);
        }
    }

    /** Records a cut region explicitly for text drawn by another path. */
    public void rememberCut(int x, int y, int width, int height, String full) {
        if (full != null && !full.isEmpty()) {
            cuts.add(new Cut(x, y, Math.max(1, width), Math.max(1, height), full));
        }
    }

    public boolean isCut() {
        return !cuts.isEmpty();
    }

    /** Full text of a cut label under the mouse, or null. */
    public String cutTooltipAt(int mouseX, int mouseY) {
        for (int i = cuts.size() - 1; i >= 0; i--) {
            Cut cut = cuts.get(i);
            if (mouseX >= cut.x && mouseX < cut.x + cut.width && mouseY >= cut.y && mouseY < cut.y + cut.height) {
                return cut.full;
            }
        }
        return null;
    }

    private void remember(TextFit.Fit fit, int x, int y, int maxWidth) {
        if (fit.cut) {
            cuts.add(
                new Cut(
                    x,
                    y,
                    Math.min(maxWidth, Math.max(1, fit.width(metrics))),
                    Math.max(8, fit.height(8)),
                    fit.full));
        }
    }
}
