/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure layout of the Order dialog labels and buttons.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.WindowLayout;

/** Testable geometry of the Order dialog. */
public final class OrderDialogLayout {

    public static final int WIDTH = OrderDialogModel.WIDTH;
    public static final int HEIGHT = OrderDialogModel.HEIGHT;

    private OrderDialogLayout() {}

    public static WindowLayout build(TextFit.Width metrics, TextSource text, String itemName) {
        WindowLayout layout = new WindowLayout("OrderDialog", WIDTH, HEIGHT, metrics);
        layout.label(text.text("scc.gui.order.title"), 6, 4, WIDTH - 12, true);
        if (metrics.of(itemName) <= WIDTH - 34) {
            layout.label(itemName, 26, 21, WIDTH - 34, true);
        } else {
            layout.lines(itemName, 26, 17, WIDTH - 34, 2);
        }
        layout.button("item", "", 5, 16, 18, 18);
        int fieldY = OrderDialogModel.AMOUNT_Y;
        layout.label(
            text.text("scc.gui.order.amount"),
            8,
            fieldY - 9,
            Math.max(24, OrderDialogModel.AMOUNT_X - 10),
            true);
        layout.label("1", OrderDialogModel.AMOUNT_X + 4, fieldY + 3, WIDTH - OrderDialogModel.AMOUNT_X - 16, true);
        layout.label(text.text("scc.gui.order.preview.wait"), 8, 99, WIDTH - 16, true);
        layout.label(text.text("scc.gui.order.preview.none"), 8, 109, WIDTH - 16, true);
        int presetWidth = 38;
        int startX = 8;
        for (int preset : OrderDialogModel.PRESETS) {
            layout
                .button("preset:" + preset, String.valueOf(preset), startX, OrderDialogModel.PRESET_Y, presetWidth, 12);
            int half = (presetWidth - 1) / 2;
            layout.button("add:" + preset, "+", startX, OrderDialogModel.PRESET_Y + 13, half, 12);
            layout.button(
                "sub:" + preset,
                "-",
                startX + half + 1,
                OrderDialogModel.PRESET_Y + 13,
                presetWidth - half - 1,
                12);
            startX += presetWidth + 3;
        }
        int maxWidth = Math.max(20, WIDTH - 8 - startX);
        layout.button("max", text.text("scc.gui.order.max"), startX, OrderDialogModel.PRESET_Y, maxWidth, 25);
        layout.button("confirm", text.text("scc.gui.order.confirm"), 8, HEIGHT - 22, 96, 16);
        layout.button("cancel", text.text("scc.gui.order.cancel"), 108, HEIGHT - 22, 60, 16);
        layout.button("tree", "", WIDTH - 58, HEIGHT - 22, 50, 16);
        return layout;
    }
}
