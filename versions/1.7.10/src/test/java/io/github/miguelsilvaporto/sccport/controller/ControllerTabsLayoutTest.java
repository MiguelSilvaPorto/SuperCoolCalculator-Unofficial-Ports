package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerTabsTestSupport.Font;
import io.github.miguelsilvaporto.sccport.controller.ControllerTabsTestSupport.Lang;
import io.github.miguelsilvaporto.sccport.window.TextFit;

/**
 * Every fixed text of every controller tab, in English and Portuguese, at the smallest window
 * the game allows. Each string is checked against the width its layout gives it.
 */
class ControllerTabsLayoutTest {

    private static final Font FONT = new Font();
    private static final int W = ControllerTabsLayout.WIDTH;
    private static final int CONTENT_W = ControllerTabsLayout.CONTENT_W;
    private static final int CONTENT_H = ControllerTabsLayout.CONTENT_H;

    private static void fit(String where, String text, int width, boolean shrink) {
        TextFit.Fit wrapped = TextFit.single(text, width, FONT, shrink);
        assertFalse(wrapped.cut, where + " is cut: '" + text + "' needs " + FONT.of(text) + " > " + width);
        if (shrink) {
            assertTrue(wrapped.scale >= 0.75F, where + " shrunk too much: " + wrapped.scale);
        }
    }

    private static void wrap(String where, TextFit.Wrapped wrapped, int width) {
        assertFalse(wrapped.cut, where + " is cut");
        for (String line : wrapped.lines) {
            assertTrue(FONT.of(line) <= width, where + " line too wide: " + FONT.of(line) + " > " + width);
        }
    }

    private static void frame(Lang lang) {
        fit("title", lang.text("scc.gui.controller.title"), ControllerTabsLayout.HEADER_TITLE_W, true);
        for (String key : Arrays.asList(
            "scc.gui.controller.running",
            "scc.gui.controller.stopped",
            "scc.gui.controller.nopowermode",
            "scc.gui.controller.off",
            "scc.gui.controller.idle.short")) {
            fit(key, lang.text(key), ControllerTabsLayout.HEADER_STATUS_W, true);
        }
        fit("draw", lang.text("scc.gui.controller.draw", "99.99 FE/t"), ControllerTabsLayout.HEADER_INFO_W, false);
        fit("blocks", lang.text("scc.gui.controller.blocks", "999"), ControllerTabsLayout.HEADER_INFO_W, false);
        String num = "4,000,000";
        fit(
            "energy",
            lang.text("scc.gui.controller.energy.buffer.short", num, num),
            ControllerTabsLayout.HEADER_INFO_W - 6,
            true);
        assertTrue(
            ControllerTabsLayout.ENERGY_BAR_H >= ControllerTabsLayout.ENERGY_TEXT_DY + 9,
            "energy bar too short for the text");
        assertTrue(
            ControllerTabsLayout.ENERGY_BAR_Y + ControllerTabsLayout.ENERGY_BAR_H <= ControllerTabsLayout.TAB_Y - 2,
            "energy bar overlaps tabs");
        for (String key : Arrays.asList(
            "scc.gui.controller.tab.blocks",
            "scc.gui.controller.tab.map",
            "scc.gui.controller.tab.power",
            "scc.gui.controller.tab.rules",
            "scc.gui.controller.tab.recipes")) {
            fit(key, lang.text(key), ControllerTabsLayout.TAB_W - 4, true);
        }
    }

    private static void blocksTab(Lang lang) {
        String cost = "0.50 FE/t";
        int nameW = ControllerTabsLayout.blockNameWidth(FONT, cost);
        String row = "1\u00d7 " + lang.text("tile.storage_terminal.name");
        assertTrue(FONT.of(row) <= nameW, "block row clipped: " + FONT.of(row) + " > " + nameW);
        int costX = CONTENT_W - 4 - FONT.of(cost);
        assertTrue(costX - nameW >= 4, "block row name and rate overlap");
        assertTrue(costX >= 0 && costX + FONT.of(cost) <= CONTENT_W, "block row exceeds panel");
        fit("blocks empty", lang.text("scc.gui.controller.empty"), CONTENT_W, true);
        fit("upgrade none", lang.text("scc.gui.controller.upgrade.none"), CONTENT_W, true);
        fit("upgrade nothing", lang.text("scc.gui.controller.upgrade.nothing"), CONTENT_W, true);
        String shortTier = lang.text("scc.tier.short.neutron_star");
        String fullTier = lang.text("scc.tier.neutron_star");
        String running = lang.text("scc.gui.controller.upgrade.running", shortTier, "12", "30");
        fit("upgrade running", running, W - 76, true);
        fit(
            "upgrade running skipped",
            running + " " + lang.text("scc.gui.controller.upgrade.skipped", "5"),
            W - 76,
            true);
        wrap(
            "upgrade last done",
            TextFit.wrap(lang.text("scc.gui.controller.upgrade.last.done", "12", "30", fullTier), CONTENT_W, 2, FONT),
            CONTENT_W);
        wrap(
            "upgrade last halt",
            TextFit.wrap(lang.text("scc.gui.controller.upgrade.last.halt", "12", "30", fullTier), CONTENT_W, 2, FONT),
            CONTENT_W);
        fit("upgrade skipped", lang.text("scc.gui.controller.upgrade.skipped", "5"), CONTENT_W, true);
        for (String tierKey : Arrays
            .asList("basic", "red_dwarf", "yellow_star", "blue_giant", "neutron_star", "singularity")) {
            fit("tier " + tierKey, lang.text("scc.tier.short." + tierKey), ControllerTabsLayout.TAB_W - 4, false);
        }
        fit("upgrade caption", lang.text("scc.gui.controller.upgrade"), CONTENT_W, true);
        wrap(
            "upgrade hint",
            TextFit.wrap(lang.text("scc.gui.controller.upgrade.hint", "30", "14", "Neutron Star"), 200, 20, FONT),
            200);
        fit("timeout", lang.text("scc.gui.controller.timeout", "5 min"), CONTENT_W, true);
    }

    private static void mapTab(Lang lang) {
        TextFit.Wrapped help = ControllerTabsLayout.wrapMapHelp(FONT, lang.text("scc.constellation.help"));
        wrap("map help", help, ControllerTabsLayout.MAP_TEXT_W);
        fit("map none", lang.text("scc.constellation.none"), ControllerTabsLayout.MAP_TEXT_W, true);
        fit(
            "map truncated",
            lang.text("scc.constellation.truncated", "512", "9999"),
            ControllerTabsLayout.MAP_TEXT_W,
            false);
        fit("map asleep", lang.text("scc.gui.controller.asleep", "4"), ControllerTabsLayout.MAP_TEXT_W, true);
        fit("map waiting", lang.text("scc.constellation.waiting"), ControllerTabsLayout.MAP_TEXT_W, true);
        fit("map fit", lang.text("scc.constellation.btn.fit"), ControllerTabsLayout.FULL_MAP_FIT_W - 4, true);
        fit("map top", lang.text("scc.constellation.btn.top"), ControllerTabsLayout.FULL_MAP_TOP_W - 4, true);
        fit("full map title", lang.text("scc.constellation.title"), 308 - 60, true);
    }

    private static void powerTab(Lang lang) {
        fit("gen", lang.text("scc.gui.power.gen", "999 FE/s"), CONTENT_W, false);
        fit("use", lang.text("scc.gui.power.use", "999 FE/s"), CONTENT_W, false);
        fit("balanced", lang.text("scc.gui.power.balanced"), CONTENT_W, true);
        fit("nopowermode", lang.text("scc.gui.power.nopowermode"), CONTENT_W, true);
        fit("surplus", lang.text("scc.gui.power.surplus", "999 FE/s"), CONTENT_W, true);
        fit("deficit", lang.text("scc.gui.power.deficit", "999 FE/s", "12 min"), CONTENT_W, true);
        fit("buffer", lang.text("scc.gui.power.buffer", "4,000,000", "4,000,000"), CONTENT_W, true);
        fit("storages", lang.text("scc.gui.power.storages", "4,000,000", "4,000,000"), CONTENT_W, true);
        wrap(
            "nostorage",
            TextFit.wrap(lang.text("scc.gui.controller.energy.nostorage"), CONTENT_W, 3, FONT),
            CONTENT_W);
        fit("groups title", lang.text("scc.gui.power.use.title"), CONTENT_W, true);
        fit("power empty", lang.text("scc.gui.controller.empty"), CONTENT_W, true);
    }

    private static void rulesTab(Lang lang) {
        wrap(
            "rules empty headline",
            ControllerTabsLayout.wrapRulesEmptyHeadline(FONT, lang.text("scc.gui.rules.empty")),
            CONTENT_W - 4);
        wrap(
            "rules empty tip",
            ControllerTabsLayout.wrapRulesEmptyTip(FONT, lang.text("scc.gui.rules.empty.tip"), 14),
            CONTENT_W - 6);
        for (String key : Arrays.asList("scc.gui.rules.mode.inflow.short", "scc.gui.rules.mode.overflow.short")) {
            fit(key, lang.text(key, "1.000.000.000"), 121, true);
        }
        for (String key : Arrays.asList(
            "scc.gui.rules.status.off",
            "scc.gui.rules.status.idle",
            "scc.gui.rules.status.busy",
            "scc.gui.rules.status.nocraft",
            "scc.gui.rules.status.waiting")) {
            wrap(key, TextFit.wrap(lang.text(key), 200, 10, FONT), 200);
        }
        String title = lang.text("tile.storage_terminal.name") + " -> Pedra  \u00b7  "
            + lang.text("scc.gui.rules.mode.inflow.short");
        assertTrue(title.indexOf("->") > 0, "arrow must use ASCII characters the font has");
    }

    private static void rulesEditor(Lang lang) {
        fit("editor title", lang.text("scc.gui.rules.new"), CONTENT_W, true);
        fit("editor input", lang.text("scc.gui.rules.input"), ControllerTabsLayout.EDITOR_LABEL_W, false);
        fit("editor output", lang.text("scc.gui.rules.output"), ControllerTabsLayout.EDITOR_LABEL_W, false);
        fit(
            "placeholder",
            lang.text("scc.gui.connector.filter.pattern"),
            ControllerTabsLayout.EDITOR_PLACEHOLDER_W,
            false);
        fit("when", lang.text("scc.gui.rules.when"), CONTENT_W, false);
        fit("mode inflow", lang.text("scc.gui.rules.mode.inflow"), (CONTENT_W - 4) / 2 - 4, true);
        fit("mode overflow", lang.text("scc.gui.rules.mode.overflow"), (CONTENT_W - 4) / 2 - 4, true);
        fit("threshold", lang.text("scc.gui.rules.threshold", "1.000.000.000"), CONTENT_W - 70, false);
        fit("smelt", lang.text("scc.gui.rules.smelt"), CONTENT_W - 66 - 4, true);
        fit("maxjobs", lang.text("scc.gui.rules.maxjobs", "8"), CONTENT_W - 70, false);
        fit("save", lang.text("scc.gui.rules.save"), 56 - 4, true);
        fit("cancel", lang.text("scc.gui.rules.cancel"), CONTENT_W - 60 - 4, true);
        for (String key : Arrays.asList(
            "scc.msg.rules.bad",
            "scc.msg.rules.full",
            "scc.msg.rules.input",
            "scc.msg.rules.loop",
            "scc.msg.rules.output")) {
            wrap(key, TextFit.wrap(lang.text(key), CONTENT_W - 4, 2, FONT), CONTENT_W - 4);
        }
        for (boolean overflow : new boolean[] { false, true }) {
            int maxLines = ControllerTabsLayout.editorPriorityMaxLines(overflow, false, CONTENT_H);
            TextFit.Wrapped priority = ControllerTabsLayout
                .wrapEditorPriority(FONT, lang.text("scc.gui.rules.priority"), maxLines);
            assertFalse(
                priority.cut,
                "priority cut in overflow=" + overflow + " lang=" + lang.text("scc.gui.rules.input"));
            for (String line : priority.lines) {
                assertTrue(FONT.of(line) <= CONTENT_W - 4, "priority line too wide");
            }
        }
        assertTrue(ControllerTabsLayout.EDITOR_SLOT_LIGHT, "editor slots must use the visible slot style");
    }

    private static void recipes(Lang lang) {
        wrap(
            "recipes empty",
            ControllerTabsLayout.wrapRecipeEmpty(FONT, lang.text("scc.gui.reciperules.empty")),
            CONTENT_W - 4);
        wrap(
            "recipes tip",
            ControllerTabsLayout.wrapRecipesTip(FONT, lang.text("scc.gui.reciperules.empty.tip"), 12),
            CONTENT_W - 6);
        fit("recipes subtab", lang.text("scc.gui.reciperules.tab.recipes"), (CONTENT_W - 2) / 2 - 4, true);
        fit("materials subtab", lang.text("scc.gui.reciperules.tab.materials"), (CONTENT_W - 2) / 2 - 4, true);
        fit("pick label", lang.text("scc.gui.reciperules.pick.recipe"), CONTENT_W - 20, true);
        fit("nopick", lang.text("scc.gui.reciperules.nopick"), CONTENT_W - 20, false);
        wrap(
            "noentries",
            ControllerTabsLayout.wrapEditorNoEntries(FONT, lang.text("scc.gui.reciperules.noentries"), 8),
            CONTENT_W - 6);
        wrap(
            "material intro",
            ControllerTabsLayout.wrapMaterialIntro(FONT, lang.text("scc.gui.material.intro")),
            CONTENT_W - 4);
        fit("material card title", lang.text("scc.gui.material.all"), ControllerTabsLayout.MATERIAL_TITLE_W, false);
        fit("material empty", lang.text("scc.gui.material.empty"), ControllerTabsLayout.MATERIAL_EMPTY_W, false);
        fit("material addtag", lang.text("scc.gui.material.addtag"), ControllerTabsLayout.MATERIAL_BUTTON_W - 4, false);
        wrap(
            "material notags",
            ControllerTabsLayout.wrapMaterialNotags(FONT, lang.text("scc.gui.material.notags")),
            CONTENT_W - 4);
        String tagTitle = lang.text("scc.gui.material.choosetag", "Cobblestone");
        fit("choosetag", tagTitle, CONTENT_W - 44, true);
    }

    private static void picker(Lang lang) {
        fit("picker title", lang.text("scc.gui.pick.title"), ControllerTabsLayout.PICKER_W - 50, false);
        fit("picker search", lang.text("scc.gui.pick.search"), ControllerTabsLayout.pickerSearchWidth() - 8, false);
        fit(
            "picker craftable",
            lang.text("scc.gui.pick.craftable"),
            ControllerTabsLayout.PICKER_CRAFTABLE_W - 4,
            false);
        fit("picker count", lang.text("scc.gui.pick.count", "123", "456"), ControllerTabsLayout.PICKER_W - 16, false);
    }

    @Test
    void everyTabTextFitsAtTheSmallestWindowInBothLanguages() {
        for (String language : new String[] { "en_US", "pt_BR" }) {
            Lang lang = new Lang(language);
            frame(lang);
            blocksTab(lang);
            mapTab(lang);
            powerTab(lang);
            rulesTab(lang);
            rulesEditor(lang);
            recipes(lang);
            picker(lang);
        }
    }
}
