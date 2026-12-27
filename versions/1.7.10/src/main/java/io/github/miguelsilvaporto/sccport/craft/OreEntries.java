package io.github.miguelsilvaporto.sccport.craft;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

/** Read-only view of the ore dictionary entries used while snapshotting recipes. */
interface OreEntries {

    /** Returns live ore-entry lists by name; the lists are copied while reading recipes. */
    Map<String, List<ItemStack>> snapshot();

    /** Names of the ore entries, used for incremental capture. */
    default String[] oreNames() {
        Map<String, List<ItemStack>> all = snapshot();
        if (all == null || all.isEmpty()) {
            return new String[0];
        }
        return all.keySet()
            .toArray(new String[all.size()]);
    }

    /** Live list for one ore entry; empty when the entry does not exist. */
    default List<ItemStack> ores(String name) {
        if (name == null) {
            return Collections.emptyList();
        }
        Map<String, List<ItemStack>> all = snapshot();
        if (all == null) {
            return Collections.emptyList();
        }
        List<ItemStack> stacks = all.get(name);
        return stacks == null ? Collections.<ItemStack>emptyList() : stacks;
    }

    static OreEntries none() {
        return Collections::emptyMap;
    }

    static OreEntries oreDictionary() {
        return new OreDictionaryEntries();
    }

    final class OreDictionaryEntries implements OreEntries {

        private OreDictionaryEntries() {}

        @Override
        public Map<String, List<ItemStack>> snapshot() {
            Map<String, List<ItemStack>> result = new LinkedHashMap<String, List<ItemStack>>();
            String[] names = oreNames();
            for (String name : names) {
                if (name == null) {
                    continue;
                }
                List<ItemStack> stacks = ores(name);
                if (stacks != null) {
                    result.put(name, stacks);
                }
            }
            return result;
        }

        @Override
        public String[] oreNames() {
            try {
                String[] names = OreDictionary.getOreNames();
                return names == null ? new String[0] : names;
            } catch (LinkageError e) {
                // Unit tests run without the Forge/vanilla bootstrap; the live game never takes this path.
                return new String[0];
            } catch (RuntimeException e) {
                return new String[0];
            }
        }

        @Override
        public List<ItemStack> ores(String name) {
            if (name == null) {
                return Collections.emptyList();
            }
            try {
                List<ItemStack> stacks = OreDictionary.getOres(name, false);
                return stacks == null ? Collections.<ItemStack>emptyList() : stacks;
            } catch (LinkageError e) {
                return Collections.emptyList();
            } catch (RuntimeException e) {
                return Collections.emptyList();
            }
        }
    }
}
