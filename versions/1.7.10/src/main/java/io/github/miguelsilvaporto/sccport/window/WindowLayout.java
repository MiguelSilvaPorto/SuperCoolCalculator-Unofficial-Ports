/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure window geometry: every label and button the screen draws is placed here so the
 * layout test can measure it without a running game or Minecraft client classes.
 */
package io.github.miguelsilvaporto.sccport.window;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Rectangle model of the labels and buttons of one window. */
public final class WindowLayout {

    public static final class Label {

        public final String full;
        public final String shown;
        public final int x;
        public final int y;
        public final int width;
        public final int height;
        public final float scale;
        public final boolean cut;
        public final String tooltip;

        Label(String full, String shown, int x, int y, int width, int height, float scale, boolean cut,
            String tooltip) {
            this.full = full;
            this.shown = shown;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.scale = scale;
            this.cut = cut;
            this.tooltip = tooltip;
        }

        public int right() {
            return x + width;
        }

        public int bottom() {
            return y + height;
        }
    }

    public static final class ButtonBox {

        public final String id;
        public final String label;
        public final String shown;
        public final int x;
        public final int y;
        public final int width;
        public final int height;
        public final float scale;
        public final boolean cut;
        public final String tooltip;

        ButtonBox(String id, String label, String shown, int x, int y, int width, int height, float scale, boolean cut,
            String tooltip) {
            this.id = id == null ? "" : id;
            this.label = label == null ? "" : label;
            this.shown = shown == null ? "" : shown;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.scale = scale;
            this.cut = cut;
            this.tooltip = tooltip;
        }

        public int right() {
            return x + width;
        }

        public int bottom() {
            return y + height;
        }
    }

    private final String name;
    private final int width;
    private final int height;
    private final TextFit.Width metrics;
    private final List<Label> labels = new ArrayList<Label>();
    private final List<ButtonBox> buttons = new ArrayList<ButtonBox>();

    public WindowLayout(String name, int width, int height, TextFit.Width metrics) {
        this.name = name == null ? "" : name;
        this.width = width;
        this.height = height;
        this.metrics = metrics;
    }

    public String name() {
        return name;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public List<Label> labels() {
        return Collections.unmodifiableList(labels);
    }

    public List<ButtonBox> buttons() {
        return Collections.unmodifiableList(buttons);
    }

    /** Adds one line, shrinking no lower than 0.75 and keeping the full text as tooltip when cut. */
    public Label label(String text, int x, int y, int maxWidth, boolean allowScale) {
        TextFit.Fit fit = TextFit.single(text, maxWidth, metrics, allowScale);
        return addLabel(fit, x, y, maxWidth, fit.cut ? fit.full : null);
    }

    public Label label(String text, int x, int y, int maxWidth) {
        return label(text, x, y, maxWidth, true);
    }

    /** Adds up to {@code maxLines} lines of wrapped text. */
    public Label lines(String text, int x, int y, int maxWidth, int maxLines) {
        TextFit.Wrapped wrapped = TextFit.wrap(text, maxWidth, maxLines, metrics);
        int max = 0;
        for (String line : wrapped.lines) {
            max = Math.max(max, metrics.of(line));
        }
        Label label = new Label(
            wrapped.full,
            join(wrapped.lines),
            x,
            y,
            Math.min(maxWidth, Math.max(0, max)),
            wrapped.lines.size() * 9,
            1.0F,
            wrapped.cut,
            wrapped.cut ? wrapped.full : null);
        labels.add(label);
        return label;
    }

    /** Adds a centred label inside {@code [x, x + width]}. */
    public Label centered(String text, int x, int y, int width, boolean allowScale) {
        TextFit.Fit fit = TextFit.single(text, Math.max(0, width - 4), metrics, allowScale);
        int drawX = x + Math.max(2, (width - fit.width(metrics)) / 2);
        return addLabel(fit, drawX, y, width, fit.cut ? fit.full : null);
    }

    /** Adds a button; its label is measured inside the button and must fit or carry a tooltip. */
    public ButtonBox button(String id, String label, int x, int y, int width, int height) {
        return button(id, label, x, y, width, height, Math.max(0, width - 4));
    }

    /** Adds a button whose label has only {@code labelWidth} pixels next to an icon. */
    public ButtonBox button(String id, String label, int x, int y, int width, int height, int labelWidth) {
        TextFit.Fit fit = TextFit.single(label, Math.max(0, labelWidth), metrics, true);
        String tooltip = fit.cut ? fit.full : null;
        ButtonBox box = new ButtonBox(id, label, fit.shown, x, y, width, height, fit.scale, fit.cut, tooltip);
        buttons.add(box);
        return box;
    }

    /** Adds an already fitted label; cut text always keeps its full text as the tooltip. */
    public Label addLabel(TextFit.Fit fit, int x, int y, int maxWidth, String tooltip) {
        int drawn = Math.min(maxWidth, fit.width(metrics));
        Label label = new Label(
            fit.full,
            fit.shown,
            x,
            y,
            drawn,
            fit.height(8),
            fit.scale,
            fit.cut,
            fit.cut ? (tooltip == null ? fit.full : tooltip) : null);
        labels.add(label);
        return label;
    }

    private static String join(List<String> lines) {
        StringBuilder out = new StringBuilder();
        for (String line : lines) {
            if (out.length() > 0) {
                out.append('\n');
            }
            out.append(line);
        }
        return out.toString();
    }
}
