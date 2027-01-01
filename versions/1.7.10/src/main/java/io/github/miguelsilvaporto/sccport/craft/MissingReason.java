package io.github.miguelsilvaporto.sccport.craft;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Why the network cannot get something that a plan lacks, as short text for the order window. */
public final class MissingReason {

    /** Nothing makes it: it has to be gathered and stored. */
    public static final String RAW = "raw";
    /** There are ways here, but none that works with what is stored. */
    public static final String NO_SOURCE = "nosource";
    /** Followed by the type of a machine that makes it and is not on this network. */
    public static final String MACHINE = "machine:";

    private static final String[] GATHERED = { "ore", "log", "crop", "sand", "gravel", "cobblestone", "treeSapling",
        "gem" };

    private MissingReason() {}

    /** The machine in a reason, or null. */
    public static String machineOf(String reason) {
        return reason != null && reason.startsWith(MACHINE) ? reason.substring(MACHINE.length()) : null;
    }

    /** Things a player digs, fells or grows, although some machine of a large pack can make them too. */
    public static boolean isGathered(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return false;
        }
        try {
            for (int id : OreDictionary.getOreIDs(new ItemStack(key.getItem(), 1, key.getDamage()))) {
                String name = OreDictionary.getOreName(id);
                for (String prefix : GATHERED) {
                    if (name.startsWith(prefix)
                        && (name.length() == prefix.length() || Character.isUpperCase(name.charAt(prefix.length())))) {
                        return true;
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
        return false;
    }
}
