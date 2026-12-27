/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Distributor rules 8-11 (user report #193): a machine with its own buffer is never a
 * battery, small buffers both ways on the same sides are machines, known machine storages and
 * Industrial Foregoing / Garden Cloche are machines, player choices per block and per type win,
 * linked blocks are always fed, batteries feeding the network stay out of the loop.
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

    private static final String[] MACHINE_STORAGE_CLASSES = {
        "com.hrznstudio.titanium.component.energy.energystoragecomponent",
        "com.direwolf20.justdirethings.common.capabilities.machineenergystorage",
        "dev.ftb.mods.ftbstuffnthings.capabilities.emittingenergy" };

    private static final String[] MACHINE_CLASS_WORDS = { "industrialforegoing", "gardencloche", "cloche",
        "justdirethings", "ftbstuffnthings", "machineenergystorage", "energystoragecomponent", "tileentitymachine" };

    private static final String[] STORAGE_WORDS = { "battery", "batteries", "batterybox", "batterybuffer", "cell",
        "powercell", "energycell", "capacitor", "capacitorbank", "capbank", "accumulator", "energycube",
        "energy_cube", "induction", "flux_storage", "fluxstorage", "energystorage", "energy_storage",
        "powerstorage", "power_storage", "energycore", "energy_core", "energypylon", "energy_pylon", "powerbank",
        "power_bank", "energybank", "energy_bank", "lapotronic", "supercapacitor" };

    private DistributorClassifier() {}

    public static Kind classify(DistributorEndpoint entry, EnergyPolicy policy) {
        if (entry == null) {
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
        EnergyPolicy.BatteryChoice choice = rules.batteryChoice(entry.blockKey, entry.typeKey);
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
        if (isMachineStorage(info)) {
            return Kind.MACHINE;
        }
        if (isKnownMachineName(info)) {
            return Kind.MACHINE;
        }
        if (isNamedStorage(info.blockId) || isNamedStorage(info.typeId) || isNamedStorage(info.className)) {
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
            if (lower.equals(known)) {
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

    public static boolean isNamedStorage(String value) {
        if (value == null || value.isEmpty()) {
            return false;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        String spaced = lower.replaceAll("[^a-z0-9]+", " ");
        String compact = lower.replaceAll("[^a-z0-9]+", "");
        for (String word : STORAGE_WORDS) {
            if (spaced.contains(word.replace('_', ' ')) || compact.contains(word.replace("_", ""))) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasTag(EnergyInfo info, String tag) {
        if (info == null || tag == null) {
            return false;
        }
        String shortName = tag.substring(tag.indexOf(':') + 1);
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
        EnergyPolicy rules = policy == null ? new EnergyPolicy() : policy;
        EnergyInfo info = entry.info;
        if (hasTag(info, TAG_NEVER)) {
            return "never by tag";
        }
        if (hasTag(info, TAG_IGNORED)) {
            return "ignored by tag";
        }
        EnergyPolicy.BatteryChoice battery = rules.batteryChoice(entry.blockKey, entry.typeKey);
        EnergyPolicy.FeedMode feedMode = rules.feedMode(entry.blockKey, entry.typeKey);
        if (entry.linked && feed) {
            return "linked - always fed";
        }
        if (source) {
            if (battery == EnergyPolicy.BatteryChoice.YES) {
                return "player chose battery - feeds the network, kept out of the loop";
            }
            return "battery feeding the network - kept out of the loop";
        }
        if (!info.canReceive) {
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
        return feed ? "machine - not a battery" : "decide yourself - left alone";
    }
}
