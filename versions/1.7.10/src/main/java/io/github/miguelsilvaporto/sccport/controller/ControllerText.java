package io.github.miguelsilvaporto.sccport.controller;

import net.minecraft.util.StatCollector;

/** Tiny localization helper with an English fallback when the lang keys are not joined yet. */
final class ControllerText {

    private ControllerText() {}

    static String tr(String key, String fallback) {
        try {
            String translated = StatCollector.translateToLocal(key);
            if (translated != null && !translated.isEmpty() && !translated.equals(key)) {
                return translated;
            }
        } catch (Throwable ignored) {
            // fall back
        }
        return fallback;
    }

    static String tr(String key, String fallback, Object... args) {
        try {
            String translated = StatCollector.translateToLocalFormatted(key, args);
            if (translated != null && !translated.isEmpty() && !translated.equals(key)) {
                return translated;
            }
        } catch (Throwable ignored) {
            // fall back
        }
        try {
            return String.format(fallback, args);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    static String tier(ControllerTier tier) {
        return tr("scc.tier." + tier.id(), prettify(tier.id()));
    }

    static String shortTier(ControllerTier tier) {
        String fallback;
        switch (tier) {
            case RED_DWARF:
                fallback = "Red";
                break;
            case YELLOW_STAR:
                fallback = "Yellow";
                break;
            case BLUE_GIANT:
                fallback = "Blue";
                break;
            case NEUTRON_STAR:
                fallback = "Neutron";
                break;
            case SINGULARITY:
                fallback = "Singul.";
                break;
            default:
                fallback = "Basic";
                break;
        }
        return tr("scc.tier.short." + tier.id(), fallback);
    }

    static String prettify(String id) {
        if (id == null) {
            return "";
        }
        String[] parts = id.split("_");
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                out.append(part.substring(1));
            }
        }
        return out.toString();
    }

    static String blockName(String unlocalized) {
        if (unlocalized == null || unlocalized.isEmpty()) {
            return "?";
        }
        String translated = tr(unlocalized, unlocalized);
        if (translated.equals(unlocalized) && unlocalized.startsWith("tile.") && unlocalized.endsWith(".name")) {
            String middle = unlocalized.substring("tile.".length(), unlocalized.length() - ".name".length());
            return prettify(middle);
        }
        return translated;
    }

    static String groupName(String groupId) {
        String fallback;
        if ("cables".equals(groupId)) {
            fallback = "Cables";
        } else if ("storage".equals(groupId)) {
            fallback = "Storage";
        } else if ("terminals".equals(groupId)) {
            fallback = "Terminals";
        } else if ("wireless".equals(groupId)) {
            fallback = "Wireless";
        } else if ("logistics".equals(groupId)) {
            fallback = "Logistics";
        } else if ("harvesters".equals(groupId)) {
            fallback = "Sky Harvesters";
        } else if ("distributor".equals(groupId)) {
            fallback = "Stellar Distributor";
        } else if ("charging".equals(groupId)) {
            fallback = "Charging";
        } else if ("export".equals(groupId)) {
            fallback = "Export";
        } else if ("forge".equals(groupId)) {
            fallback = "Star Forge";
        } else if ("accelerators".equals(groupId)) {
            fallback = "Job Accelerators";
        } else if ("machines".equals(groupId)) {
            fallback = "Machines";
        } else if ("crafters".equals(groupId)) {
            fallback = "Crafters";
        } else if ("defense".equals(groupId)) {
            fallback = "Defense";
        } else if ("other".equals(groupId)) {
            fallback = "Other";
        } else {
            fallback = prettify(groupId);
        }
        return tr("scc.power.group." + groupId, fallback);
    }

    static String upgradeGroupName(String groupId) {
        return tr("scc.gui.upgrade.group." + groupId, prettify(groupId));
    }
}
