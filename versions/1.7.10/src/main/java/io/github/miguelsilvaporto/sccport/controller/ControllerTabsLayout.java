/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure geometry and text wrapping of the controller window tabs, shared by the screen and tests.
 */
package io.github.miguelsilvaporto.sccport.controller;

import io.github.miguelsilvaporto.sccport.window.TextFit;

/** Measurable layout constants and wrapping rules of the controller's tabs. */
public final class ControllerTabsLayout {

    public static final int WIDTH = 230;
    public static final int HEIGHT = 268;
    public static final int CONTENT_X = 8;
    public static final int CONTENT_Y = 92;
    public static final int CONTENT_W = WIDTH - 16;
    public static final int CONTENT_H = HEIGHT - CONTENT_Y - 4;
    public static final int FOOTER_H = 30;
    public static final int CONTENT_H_FOOT = HEIGHT - CONTENT_Y - FOOTER_H - 4;

    public static final int HEADER_TITLE_W = WIDTH - 16;
    public static final int HEADER_INFO_X = 68;
    public static final int HEADER_INFO_W = WIDTH - 8 - HEADER_INFO_X;
    public static final int HEADER_STATUS_W = HEADER_INFO_W - 7;
    public static final int ENERGY_BAR_Y = 57;
    public static final int ENERGY_BAR_H = 12;
    public static final int ENERGY_TEXT_DY = 2;

    public static final int TAB_Y = 76;
    public static final int TAB_H = 13;
    public static final int TAB_GAP = 1;
    public static final int TAB_COUNT = 5;
    public static final int TAB_W = (CONTENT_W - (TAB_COUNT - 1) * TAB_GAP) / TAB_COUNT;

    public static final int BLOCKS_COST_RIGHT = CONTENT_W - 12;
    public static final int MAP_HELP_MAX_LINES = 2;
    public static final int MAP_TEXT_W = CONTENT_W - 8;
    public static final int FULL_MAP_FIT_W = 96;
    public static final int FULL_MAP_TOP_W = 96;
    public static final int FULL_MAP_BUTTON_H = 14;
    public static final int FULL_MAP_FIT_DX = 8;
    public static final int FULL_MAP_TOP_DX = 108;

    public static final int RULES_EMPTY_HEADLINE_DY = 6;
    public static final int RULES_EMPTY_TIP_DY = 20;

    public static final int EDITOR_TITLE_DY = 1;
    public static final int EDITOR_INPUT_Y = 12;
    public static final int EDITOR_INPUT_STEP = 21;
    public static final int EDITOR_WHEN_LABEL_DY = 2;
    public static final int EDITOR_WHEN_STEP = 10;
    public static final int EDITOR_MODE_H = 14;
    public static final int EDITOR_MODE_STEP = 16;
    public static final int EDITOR_OVERFLOW_H = 14;
    public static final int EDITOR_OVERFLOW_STEP = 15;
    public static final int EDITOR_OUTPUT_STEP = 20;
    public static final int EDITOR_MAXJOBS_H = 14;
    public static final int EDITOR_MAXJOBS_STEP = 16;
    public static final int EDITOR_LABEL_X = 2;
    public static final int EDITOR_LABEL_W = 40;
    public static final int EDITOR_SLOT_X = 42;
    public static final int EDITOR_SLOT_SIZE = 18;
    public static final int EDITOR_FIELD_X = 64;
    public static final int EDITOR_FIELD_W = CONTENT_W - 66;
    public static final int EDITOR_FIELD_H = 16;
    public static final int EDITOR_PLACEHOLDER_W = EDITOR_FIELD_W - 8;
    public static final boolean EDITOR_SLOT_LIGHT = true;
    public static final int EDITOR_SAVE_W = 56;
    public static final int EDITOR_BUTTON_H = 15;
    public static final int EDITOR_ERROR_DY = 30;
    public static final int EDITOR_PRIORITY_EXTRA_DY = 20;
    public static final int EDITOR_PRIORITY_LINE_H = 10;

    public static final int RECIPE_EMPTY_MAX_LINES = 3;
    public static final int RECIPE_TIP_LINE_H = 10;
    public static final int RECIPES_NOENTRIES_MAX_LINES = 4;

    public static final int MATERIAL_CARD_W = CONTENT_W - 4;
    public static final int MATERIAL_TITLE_W = MATERIAL_CARD_W - 13 - 36;
    public static final int MATERIAL_EMPTY_W = MATERIAL_CARD_W - 12;
    public static final int MATERIAL_BUTTON_W = 170;
    public static final int MATERIAL_BUTTON_H = 15;
    public static final int MATERIAL_INTRO_MAX_LINES = 6;

    public static final int PICKER_W = 212;
    public static final int PICKER_CRAFTABLE_W = 80;
    public static final int PICKER_CRAFTABLE_H = 14;
    public static final int PICKER_RIGHT_MARGIN = 6;
    public static final int PICKER_SEARCH_X = 7;
    public static final int PICKER_SEARCH_GAP = 4;

    private ControllerTabsLayout() {}

    public static int pickerCraftableX() {
        return PICKER_W - PICKER_CRAFTABLE_W - PICKER_RIGHT_MARGIN;
    }

    public static int pickerSearchWidth() {
        return pickerCraftableX() - PICKER_SEARCH_X - PICKER_SEARCH_GAP;
    }

    /** Width left for a block row name after its right-aligned rate text. */
    public static int blockNameWidth(TextFit.Width metrics, String costText) {
        return Math.max(60, CONTENT_W - 8 - metrics.of(costText));
    }

    public static TextFit.Wrapped wrapRecipeEmpty(TextFit.Width metrics, String headline) {
        return TextFit.wrap(headline, CONTENT_W - 4, RECIPE_EMPTY_MAX_LINES, metrics);
    }

    public static TextFit.Wrapped wrapRulesEmptyHeadline(TextFit.Width metrics, String headline) {
        return TextFit.wrap(headline, CONTENT_W - 4, 3, metrics);
    }

    public static TextFit.Wrapped wrapRulesEmptyTip(TextFit.Width metrics, String tip, int maxLines) {
        return TextFit.wrap(tip, CONTENT_W - 6, maxLines, metrics);
    }

    public static TextFit.Wrapped wrapMapHelp(TextFit.Width metrics, String help) {
        return TextFit.wrap(help, MAP_TEXT_W, MAP_HELP_MAX_LINES, metrics);
    }

    public static TextFit.Wrapped wrapRecipesTip(TextFit.Width metrics, String tip, int maxLines) {
        return TextFit.wrap(tip, CONTENT_W - 6, maxLines, metrics);
    }

    public static TextFit.Wrapped wrapEditorNoEntries(TextFit.Width metrics, String text, int maxLines) {
        return TextFit.wrap(text, CONTENT_W - 6, Math.max(1, maxLines), metrics);
    }

    public static TextFit.Wrapped wrapMaterialIntro(TextFit.Width metrics, String intro) {
        return TextFit.wrap(intro, CONTENT_W - 4, MATERIAL_INTRO_MAX_LINES, metrics);
    }

    public static TextFit.Wrapped wrapMaterialNotags(TextFit.Width metrics, String text) {
        return TextFit.wrap(text, CONTENT_W - 4, 3, metrics);
    }

    public static TextFit.Wrapped wrapEditorPriority(TextFit.Width metrics, String priority, int maxLines) {
        return TextFit.wrap(priority, CONTENT_W - 4, Math.max(1, maxLines), metrics);
    }

    /** Top of the editor's priority paragraph relative to the tab content top. */
    public static int editorPriorityY(boolean overflow) {
        int y = EDITOR_INPUT_Y + EDITOR_INPUT_STEP + EDITOR_WHEN_STEP + EDITOR_MODE_STEP;
        if (overflow) {
            y += EDITOR_OVERFLOW_STEP;
        }
        return y + EDITOR_OUTPUT_STEP + EDITOR_MAXJOBS_STEP;
    }

    /** Number of priority lines that fit above the error line or the save buttons. */
    public static int editorPriorityMaxLines(boolean overflow, boolean error, int contentHeight) {
        int priorityY = editorPriorityY(overflow);
        int limit = contentHeight - (error ? EDITOR_ERROR_DY + 10 : EDITOR_PRIORITY_EXTRA_DY);
        return Math.max(1, (limit - 8 - priorityY) / EDITOR_PRIORITY_LINE_H + 1);
    }
}
