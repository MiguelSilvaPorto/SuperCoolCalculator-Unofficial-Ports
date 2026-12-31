/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Texts and missing-part summary for the crosshair hint, using the original Star Forge /
 * Sky Harvester / Great Crafter texts where they exist. Adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX) x/assets/scc/lang/en_us.json and pt_br.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.structure;

import java.util.Locale;

import net.minecraft.util.StatCollector;

/** Localised strings and missing-part grouping of the structure hint. */
public final class StructureHintText {

    public interface Names {

        String name(StructurePartKind kind);
    }

    private static final Names LOCALIZED = new Names() {

        @Override
        public String name(StructurePartKind kind) {
            return kind.localizedName();
        }
    };

    private StructureHintText() {}

    public static String tr(String key, String fallback) {
        try {
            String value = StatCollector.translateToLocal(key);
            if (value != null && !value.isEmpty() && !value.equals(key)) {
                return value;
            }
        } catch (Throwable ignored) {
            // fall through to the English fallback
        }
        return fallback;
    }

    public static String trf(String key, String fallback, Object... args) {
        try {
            String value = StatCollector.translateToLocalFormatted(key, args);
            if (value != null && !value.isEmpty() && !value.equals(key)) {
                return value;
            }
        } catch (Throwable ignored) {
            // fall through to the formatted English fallback
        }
        try {
            return String.format(Locale.ROOT, fallback, args);
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    /** "2x Crafter Lattice, 1x Crafter Spire" in definition order of the part kinds. */
    public static String summary(StructureSurvey survey) {
        return summary(survey, LOCALIZED);
    }

    public static String summary(StructureSurvey survey, Names names) {
        if (survey == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (StructurePartKind kind : StructurePartKind.values()) {
            int count = survey.missingCount(kind);
            if (count <= 0) {
                continue;
            }
            if (out.length() > 0) {
                out.append(", ");
            }
            out.append(count)
                .append("x ")
                .append(names.name(kind));
        }
        return out.toString();
    }

    public static String missingLine(StructureSurvey survey) {
        return trf("scc.hud.structure.missing", "Missing: %s", summary(survey));
    }

    /** Original screen/state title when one fits the missing parts, otherwise null. */
    public static String title(StructureKind kind, int size, StructureSurvey survey) {
        if (kind == null || survey == null
            || survey.missing()
                .isEmpty()) {
            return null;
        }
        switch (kind) {
            case STAR_FORGE:
                if (survey.missingCount(StructurePartKind.STAR_FORGE_FRAME) > 0) {
                    return tr("scc.gui.forge.state.incomplete", "Needs eight frames around the core");
                }
                return null;
            case SKY_HARVESTER:
                if (kind.normalizedSize(size) <= 1) {
                    return tr("scc.gui.harvester.state.incomplete", "Needs 2 harvester masts above");
                }
                return tr("scc.gui.harvester.state.incomplete.great", "Needs every deck mirror and mast");
            case GREAT_CRAFTER:
                return tr("scc.gui.greatcrafter.build", "Build the multiblock to craft");
            case CRADLE:
                if (kind.normalizedSize(size) <= 3) {
                    return tr("scc.gui.cradle.state.incomplete", "Needs eight frames and four confinement coils");
                }
                return tr("scc.gui.cradle.state.incomplete.great", "Needs every deck block and obelisk");
            default:
                return null;
        }
    }
}
