/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Distributor classification: a machine with its own buffer is never a battery, the
 * kind never depends on the fill level, player choices per block, type and mod win, linked
 * blocks are always consumers, batteries and generators are sources and never fed by default,
 * and GT battery buffers / transformers / cables / dynamo hatches count as batteries.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.Locale;

import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.controller.EnergyPolicy;

/** Classifies energy endpoints and decides what the distributor feeds and what it drains. */
public final class DistributorClassifier {

    public enum Kind {
        BATTERY,
        MACHINE,
        IGNORED,
        NEVER
    }

    public static final long SMALL_BUFFER = 25000L;
    public static final String TAG_BATTERY = "scc:distributor_battery";
    public static final String TAG_CONSUMER = "scc:distributor_consumer";
    public static final String TAG_IGNORED = "scc:distributor_ignored";
    public static final String TAG_NEVER = "scc:distributor_never";

    private static final String[] MACHINE_STORAGE_CLASSES = { "titanium.component.energy.energystoragecomponent",
        "justdirethings.common.capabilities.machineenergystorage", "ftbstuffnthings.capabilities.emittingenergy" };

    /**
     * Words that make a block a machine even when its name mentions a buffer/storage. "metatileentity"
     * and "multiblock" are deliberately absent: every GregTech meta class package has the first and
     * multiblock capacitor banks extend MTEMultiBlockBase, so both must stay batteries.
     */
    private static final String[] MACHINE_CLASS_WORDS = { "industrialforegoing", "gardencloche", "cloche",
        "justdirethings", "ftbstuffnthings", "machineenergystorage", "energystoragecomponent", "tileentitymachine",
        "electricmachine", "standardmachine", "machinebase", "abstractmachine", "poweredmachine", "poweredtask",
        "machinerecipe", "basicmachine", "tileentities.machines", "alloysmelter", "sagmill", "slicer", "crusher",
        "pulverizer", "sawmill", "furnace", "smelter", "compressor", "extractor", "macerator", "centrifuge",
        "electrolyzer", "miningwell", "quarry", "assemblytable", "energizer", "electricfurnace", "metalformer",
        "liquidheatexchanger", "fermenter", "canner", "cropmatron", "magnetizer", "recycler", "replicator",
        "teleporter", "patternstorage", "orewashing", "matter", "miner", "pump", "testsupport" };

    private static final String[] STORAGE_WORDS = { "battery", "batteries", "batterybox", "battery_buffer",
        "batterybuffer", "cell", "cells", "powercell", "energycell", "capacitor", "capacitorbank", "capbank",
        "accumulator", "accumulators", "energycube", "energy_cube", "induction", "flux_storage", "fluxstorage",
        "energystorage", "energy_storage", "powerstorage", "power_storage", "energycore", "energy_core", "energypylon",
        "energy_pylon", "powerbank", "power_bank", "energybank", "energy_bank", "lapotronic", "supercapacitor", "mfe",
        "mfesu", "mfsu", "cesu", "batbox", "bat_box", "generator", "dynamo", "transformer", "mtecable", "gtppmtcable",
        "enginebase", "engineiron", "enginestone", "enginewood", "enginecreative", "steamengine", "combustionengine",
        "stirlingengine", "photovoltaic", "solarpanel" };

    /** Entry points of other energy networks: never fed nor linked (like the original ignored tag). */
    private static final String[] IGNORED_WORDS = { "fluxplug", "fluxpoint", "fluxaccessor", "quantumentangloporter",
        "entangloporter", "mekanismgenerators", "mtewireless", "wirelessenergy", "hatchwireless", "wirelessdynamo",
        "wireless_dynamo", "wireless_energy" };

    /** Generators/batteries that must never be fed by default. */
    private static final String[] BATTERY_CLASS_WORDS = { "batterybuffer", "mtebasicbatterybuffer", "mtelapotronic",
        "lapotronic", "supercapacitor", "mtetransformer", "mtecable", "gtppmtcable", "capbank", "tilecapbank",
        "energycell", "tilecell", "mtehatchdynamo", "mtedynamo", "dynamoh", "generator", "combustiongenerator",
        "stirlinggenerator", "zombiegenerator", "photovoltaic", "tileengine", "enginebase", "engineiron", "enginestone",
        "enginewood", "enginecreative", "tileentityelectricbatbox", "tileentityelectriccesu", "tileentityelectricmfe",
        "tileentityelectricmfsu", "tileentitychargepad" };

    /** Things that must never be touched even when linked (wireless hatches, other networks). */
    private static final String[] NEVER_WORDS = {};

    private DistributorClassifier() {}

    public static Kind classify(DistributorEndpoint entry, EnergyPolicy policy) {
        if (entry == null || entry.endpoint == null) {
            return Kind.IGNORED;
        }
        EnergyPolicy rules = policy == null ? new EnergyPolicy() : policy;
        EnergyInfo info = entry.info;
        if (hasTag(info, TAG_NEVER)) {
            return Kind.NEVER;
        }
        if (hasTag(info, TAG_IGNORED)) {
            return Kind.IGNORED;
        }
        if (isNeverName(info)) {
            return Kind.NEVER;
        }
        if (isIgnoredName(info)) {
            return Kind.IGNORED;
        }
        EnergyPolicy.ClassRule rule = rules.classRule(entry.ruleBlockKey, entry.typeKey, entry.modKey);
        if (rule == EnergyPolicy.ClassRule.NEVER) {
            return Kind.NEVER;
        }
        if (rule == EnergyPolicy.ClassRule.MACHINE) {
            return Kind.MACHINE;
        }
        if (rule == EnergyPolicy.ClassRule.BATTERY) {
            return Kind.BATTERY;
        }
        EnergyPolicy.BatteryChoice choice = rules.batteryChoice(entry.ruleBlockKey, entry.typeKey);
        if (choice == EnergyPolicy.BatteryChoice.YES) {
            return Kind.BATTERY;
        }
        if (choice == EnergyPolicy.BatteryChoice.NO) {
            return Kind.MACHINE;
        }
        if (hasTag(info, TAG_CONSUMER)) {
            return Kind.MACHINE;
        }
        if (hasTag(info, TAG_BATTERY)) {
            return Kind.BATTERY;
        }
        if (isMachineStorage(info) || isKnownMachineName(info)) {
            return Kind.MACHINE;
        }
        if (isNamedStorage(info.blockId) || isNamedStorage(info.typeId)
            || isNamedStorage(info.className)
            || isBatteryClassName(info.className)) {
            return Kind.BATTERY;
        }
        if (info.hasItemsOrFluids) {
            return Kind.MACHINE;
        }
        if (info.sameSidesBothWays && info.canReceive && info.canExtract && isSmallBuffer(entry.endpoint)) {
            return Kind.MACHINE;
        }
        if (info.canExtract && !info.canReceive) {
            return Kind.BATTERY;
        }
        if (info.canReceive) {
            return Kind.MACHINE;
        }
        if (info.canExtract) {
            return Kind.BATTERY;
        }
        return Kind.IGNORED;
    }

    private static boolean isSmallBuffer(EnergyEndpoint endpoint) {
        try {
            long capacity = endpoint == null ? 0L : endpoint.capacity();
            return capacity > 0L && capacity <= SMALL_BUFFER;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isMachineStorage(EnergyInfo info) {
        if (info == null) {
            return false;
        }
        if (info.machineStorage) {
            return true;
        }
        String lower = info.className.toLowerCase(Locale.ROOT);
        for (String known : MACHINE_STORAGE_CLASSES) {
            if (lower.equals(known) || lower.contains(known)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isKnownMachineName(EnergyInfo info) {
        if (info == null) {
            return false;
        }
        String all = (info.blockId + " " + info.typeId + " " + info.className).toLowerCase(Locale.ROOT);
        for (String word : MACHINE_CLASS_WORDS) {
            if (all.contains(word)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isBatteryClassName(String value) {
        if (value == null || value.isEmpty()) {
            return false;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        for (String word : BATTERY_CLASS_WORDS) {
            if (lower.contains(word)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isIgnoredName(EnergyInfo info) {
        if (info == null) {
            return false;
        }
        String all = (info.blockId + " " + info.typeId + " " + info.className).toLowerCase(Locale.ROOT);
        for (String word : IGNORED_WORDS) {
            if (all.contains(word)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNeverName(EnergyInfo info) {
        if (info == null) {
            return false;
        }
        String all = (info.blockId + " " + info.typeId + " " + info.className).toLowerCase(Locale.ROOT);
        for (String word : NEVER_WORDS) {
            if (all.contains(word)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isNamedStorage(String value) {
        if (value == null || value.isEmpty()) {
            return false;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        String spaced = " " + lower.replaceAll("[^a-z0-9]+", " ") + " ";
        String compact = lower.replaceAll("[^a-z0-9]+", "");
        for (String word : STORAGE_WORDS) {
            String spacedWord = " " + word.replace('_', ' ') + " ";
            String compactWord = word.replace("_", "");
            if (spaced.contains(spacedWord) || compact.endsWith(compactWord) || compact.contains(compactWord)) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasTag(EnergyInfo info, String tag) {
        if (info == null || tag == null) {
            return false;
        }
        int split = tag.indexOf(':');
        String shortName = split >= 0 ? tag.substring(split + 1) : tag;
        for (String each : info.tags) {
            if (tag.equalsIgnoreCase(each) || shortName.equalsIgnoreCase(each)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Human-readable reason for the list/tooltip. English text is returned here; the window maps
     * or shows it directly.
     */
    public static String reason(DistributorEndpoint entry, EnergyPolicy policy, boolean source, boolean feed) {
        if (entry == null) {
            return "unknown";
        }
        if (entry.networkSource) {
            return "network source";
        }
        EnergyPolicy rules = policy == null ? new EnergyPolicy() : policy;
        EnergyInfo info = entry.info;
        if (hasTag(info, TAG_NEVER)) {
            return "never by tag";
        }
        if (hasTag(info, TAG_IGNORED)) {
            return "ignored by tag";
        }
        if (isNeverName(info)) {
            return "never supplied - makes power";
        }
        if (isIgnoredName(info)) {
            return "other network - never supplied";
        }
        EnergyPolicy.ClassRule rule = rules.classRule(entry.ruleBlockKey, entry.typeKey, entry.modKey);
        if (rule == EnergyPolicy.ClassRule.NEVER) {
            return "player chose never - left alone";
        }
        if (rule == EnergyPolicy.ClassRule.BATTERY) {
            if (source) {
                return "player chose always battery - feeds the network, kept out of the loop";
            }
            if (feed) {
                return "player chose always battery - included";
            }
            return "player chose always battery";
        }
        if (rule == EnergyPolicy.ClassRule.MACHINE) {
            if (feed) {
                return "player chose always machine - not a battery";
            }
            if (source) {
                return "player chose always machine - used as source";
            }
            return "player chose always machine";
        }
        EnergyPolicy.BatteryChoice battery = rules.batteryChoice(entry.ruleBlockKey, entry.typeKey);
        EnergyPolicy.FeedMode feedMode = rules.feedMode(entry.ruleBlockKey, entry.typeKey);
        if (entry.linked && feed) {
            if (entry.networkSource) {
                return "network source";
            }
            return "linked - always fed";
        }
        if (source) {
            if (battery == EnergyPolicy.BatteryChoice.YES) {
                return "player chose battery - feeds the network, kept out of the loop";
            }
            return "battery feeding the network - kept out of the loop";
        }
        if (!info.canReceive) {
            if (battery == EnergyPolicy.BatteryChoice.NO) {
                return "player chose not battery - machine fed";
            }
            if (info.canExtract) {
                return "battery generator - kept out of the loop";
            }
            return "cannot receive power";
        }
        if (feedMode == EnergyPolicy.FeedMode.NEVER) {
            return "player chose never feed";
        }
        if (feedMode == EnergyPolicy.FeedMode.ALWAYS) {
            return "player chose always feed";
        }
        if (battery == EnergyPolicy.BatteryChoice.NO) {
            return "player chose not battery - machine fed";
        }
        if (info.machineStorage || isMachineStorage(info) || isKnownMachineName(info)) {
            return "machine with its own buffer - not a battery";
        }
        if (info.sameSidesBothWays && isSmallBuffer(entry.endpoint)) {
            return "small buffer machine - not a battery";
        }
        if (isNamedStorage(info.blockId) || isNamedStorage(info.typeId)
            || isNamedStorage(info.className)
            || isBatteryClassName(info.className)) {
            if (feed) {
                return "battery included - fed";
            }
            return "battery storage - kept out of the loop";
        }
        return feed ? "machine - not a battery" : "decide yourself - left alone";
    }
}
