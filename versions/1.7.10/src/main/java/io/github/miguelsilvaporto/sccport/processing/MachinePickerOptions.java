/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server-checked choices of the manual machine picker: the recipe categories the port knows
 * and the machine blocks it can offer as an icon/type.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.Block;

/** Entries and validation of the manual machine picker. */
public final class MachinePickerOptions {

    /** One picker row; machine is empty when no block icon is known. */
    public static final class Entry {

        public final String machine;
        public final String category;
        public final String search;

        Entry(String machine, String category) {
            this.machine = machine == null ? "" : machine;
            this.category = category == null ? "" : category;
            this.search = (this.machine + " " + this.category).toLowerCase(Locale.ROOT);
        }
    }

    private static final String INSCRIBER = "appliedenergistics2:tile.BlockInscriber";

    private MachinePickerOptions() {}

    /** The registry answers a name it does not know with air, so it has to be asked for the name itself. */
    private static boolean exists(String name) {
        return Block.blockRegistry.containsKey(name);
    }

    /** All known categories, including custom machine blocks with a tile entity. */
    public static List<String> categories() {
        Set<String> result = new LinkedHashSet<String>();
        result.add(FurnaceMachineTarget.TYPE);
        result.add(Ae2InscriberTarget.MACHINE_TYPE);
        try {
            result.addAll(MachineRecipeCatalog.knownListNames());
        } catch (Throwable ignored) {
            // GregTech / EnderIO / Railcraft absent
        }
        result.add(TaughtRecipe.ANY_MACHINE);
        return new ArrayList<String>(result);
    }

    /** Rows shown by the picker: known categories, then blocks that have a tile entity. */
    public static List<Entry> entries() {
        Map<String, Entry> byKey = new LinkedHashMap<String, Entry>();
        for (String category : categories()) {
            String machine = guessMachineBlock(category);
            if (TaughtRecipe.ANY_MACHINE.equals(category)
                || machine.isEmpty() && Ae2InscriberTarget.MACHINE_TYPE.equals(category)) {
                // Nothing to choose: no machine at all, or one of a mod that is not here.
                continue;
            }
            byKey.put(machine + "\t" + category, new Entry(machine, category));
        }
        try {
            for (Object nameObject : new ArrayList<Object>(Block.blockRegistry.getKeys())) {
                String name = String.valueOf(nameObject);
                Object block = Block.blockRegistry.getObject(name);
                if (!(block instanceof Block)) {
                    continue;
                }
                if (name.startsWith("scc_unofficial:") || name.startsWith("scc:")) {
                    continue;
                }
                if (!((Block) block).hasTileEntity(0)) {
                    continue;
                }
                String key = name + "\t" + name;
                if (!byKey.containsKey(key)) {
                    byKey.put(key, new Entry(name, name));
                }
            }
        } catch (Throwable ignored) {
            // block registry absent in a headless unit test
        }
        List<Entry> list = new ArrayList<Entry>(byKey.values());
        Collections.sort(list, new java.util.Comparator<Entry>() {

            @Override
            public int compare(Entry first, Entry second) {
                return first.search.compareTo(second.search);
            }
        });
        return list;
    }

    private static String guessMachineBlock(String category) {
        if (FurnaceMachineTarget.TYPE.equals(category)) {
            return "minecraft:furnace";
        }
        if (Ae2InscriberTarget.MACHINE_TYPE.equals(category)) {
            return exists(INSCRIBER) ? INSCRIBER : "";
        }
        int at = category.indexOf('@');
        String base = at >= 0 ? category.substring(0, at) : category;
        try {
            if (exists(base)) {
                return base;
            }
        } catch (Throwable ignored) {
            // registry absent
        }
        return "";
    }

    /** Server-side validation of a picker payload; empty machine and category means automatic. */
    public static boolean valid(String machine, String category) {
        String m = machine == null ? "" : machine.trim();
        String c = category == null ? "" : category.trim();
        if (m.isEmpty() && c.isEmpty()) {
            return true;
        }
        if (m.length() > 128 || c.length() > 128) {
            return false;
        }
        if (!m.isEmpty() && !known(m)) {
            return false;
        }
        if (!c.isEmpty() && !known(c) && !c.equals(m)) {
            return false;
        }
        return true;
    }

    private static boolean known(String value) {
        if (TaughtRecipe.ANY_MACHINE.equals(value)) {
            return true;
        }
        try {
            if (categories().contains(value)) {
                return true;
            }
        } catch (Throwable ignored) {
            // ignore
        }
        int at = value.indexOf('@');
        String base = at >= 0 ? value.substring(0, at) : value;
        if (at >= 0) {
            String suffix = value.substring(at + 1);
            if (suffix.isEmpty()) {
                return false;
            }
            for (int i = 0; i < suffix.length(); i++) {
                if (!Character.isDigit(suffix.charAt(i))) {
                    return false;
                }
            }
        }
        try {
            return exists(base);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
