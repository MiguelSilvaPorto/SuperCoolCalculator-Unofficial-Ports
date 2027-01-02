/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The port items that use the original 1.7.3 item models (MIT, XxRonaldxX) and the root model
 * each one names under assets/scc_unofficial/models/.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.itemmodel;

/** Registry of every port item that uses the copied original item models. */
public final class ItemModelCatalog {

    public enum Kind {
        WIRELESS_TERMINAL,
        WIRELESS_CRAFTING_TERMINAL,
        WRENCH,
        NETWORK_TOOL,
        SETTINGS_CARD,
        DRILL,
        BLADE,
        BOW,
        GUIDE,
        DESIGN_BRUSH,
        PORTABLE_SCANNER,
        WORMHOLE_REMOTE,
        FACADE,
        /** A plain icon; only its size and place in the hand come from the model. */
        FLAT
    }

    public static final class Entry {

        public final String unlocalizedName;
        public final String rootPath;
        /** True when the original model is a flat generated icon in the GUI, not a 3D model. */
        public final boolean flatGui;
        public final Kind kind;

        private Entry(String unlocalizedName, String rootPath, boolean flatGui, Kind kind) {
            this.unlocalizedName = unlocalizedName;
            this.rootPath = rootPath;
            this.flatGui = flatGui;
            this.kind = kind;
        }
    }

    public static final Entry WIRELESS_TERMINAL = new Entry(
        "wireless_terminal",
        "item/wireless_terminal",
        false,
        Kind.WIRELESS_TERMINAL);
    public static final Entry WIRELESS_CRAFTING_TERMINAL = new Entry(
        "wireless_crafting_terminal",
        "item/wireless_crafting_terminal",
        false,
        Kind.WIRELESS_CRAFTING_TERMINAL);
    public static final Entry WRENCH = new Entry("wrench", "item/wrench", false, Kind.WRENCH);
    public static final Entry NETWORK_TOOL = new Entry("network_tool", "item/network_tool", false, Kind.NETWORK_TOOL);
    public static final Entry SETTINGS_CARD = new Entry(
        "settings_card",
        "item/settings_card",
        false,
        Kind.SETTINGS_CARD);
    public static final Entry DRILL = new Entry("stellar_drill", "item/stellar_drill", true, Kind.DRILL);
    public static final Entry BLADE = new Entry("stellar_blade", "item/stellar_blade", true, Kind.BLADE);
    public static final Entry BOW = new Entry("stellar_bow", "item/stellar_bow", true, Kind.BOW);
    public static final Entry GUIDE = new Entry("guide", "item/guide", false, Kind.GUIDE);
    public static final Entry DESIGN_BRUSH = new Entry("design_brush", "item/design_brush", false, Kind.DESIGN_BRUSH);
    public static final Entry PORTABLE_SCANNER = new Entry(
        "portable_scanner",
        "item/portable_scanner",
        false,
        Kind.PORTABLE_SCANNER);
    public static final Entry WORMHOLE_REMOTE = new Entry(
        "wormhole_remote",
        "item/wormhole_remote",
        false,
        Kind.WORMHOLE_REMOTE);
    /** The facade item: the original builtin/entity renderer draws facade_frame.json plus a stamped block cube. */
    public static final Entry FACADE = new Entry("facade", "item/facade_frame", false, Kind.FACADE);

    public static final Entry SURVEY_TOOL = new Entry("quarry_survey_tool", "item/quarry_survey_tool", true, Kind.FLAT);
    public static final Entry STAR_CHART = new Entry("star_chart", "item/star_chart", true, Kind.FLAT);
    public static final Entry STAR_LOGBOOK = new Entry("star_logbook", "item/star_logbook", true, Kind.FLAT);

    public static final Entry[] ALL = { WIRELESS_TERMINAL, WIRELESS_CRAFTING_TERMINAL, WRENCH, NETWORK_TOOL,
        SETTINGS_CARD, DRILL, BLADE, BOW, GUIDE, DESIGN_BRUSH, PORTABLE_SCANNER, WORMHOLE_REMOTE, FACADE, SURVEY_TOOL,
        STAR_CHART, STAR_LOGBOOK };

    private ItemModelCatalog() {}

    public static Entry byRootPath(String rootPath) {
        if (rootPath == null) {
            return null;
        }
        for (Entry entry : ALL) {
            if (entry.rootPath.equals(rootPath)) {
                return entry;
            }
        }
        return null;
    }
}
