package io.github.miguelsilvaporto.sccport.guide;

/** What a block is for, below its name. All steps of a block share one text, as in the original. */
public final class BlockTips {

    private static final String[] TIERS = { "_red_dwarf", "_yellow_star", "_blue_giant", "_neutron_star",
        "_singularity" };
    /** Longer than this in pixels, only the first sentence is shown until Shift is held. */
    public static final int LONG_TEXT = 640;

    private BlockTips() {}

    /** @return the text key for a registered name like "scc_vault:item_storage_red_dwarf", or null for other mods */
    public static String key(String registered) {
        if (registered == null || !registered.startsWith("scc_")) {
            return null;
        }
        String id = registered.substring(registered.indexOf(':') + 1);
        for (String tier : TIERS) {
            if (id.endsWith(tier)) {
                id = id.substring(0, id.length() - tier.length());
                break;
            }
        }
        return "scc.tip.block." + id;
    }

    /** @return where the first sentence ends, or -1 when there is hardly anything after it */
    public static int firstSentence(String text) {
        for (int i = 12; i < text.length() - 1; i++) {
            char sign = text.charAt(i);
            if ((sign == '.' || sign == '!' || sign == '?') && text.charAt(i + 1) == ' ') {
                return i + 1 <= text.length() - 20 ? i + 1 : -1;
            }
        }
        return -1;
    }
}
