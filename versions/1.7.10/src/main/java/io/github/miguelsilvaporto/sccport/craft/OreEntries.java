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

    static OreEntries none() {
        return Collections::emptyMap;
    }

    static OreEntries oreDictionary() {
        return OreDictionaryEntries::read;
    }

    final class OreDictionaryEntries {

        private OreDictionaryEntries() {}

        static Map<String, List<ItemStack>> read() {
            try {
                String[] names = OreDictionary.getOreNames();
                if (names == null || names.length == 0) {
                    return Collections.emptyMap();
                }
                Map<String, List<ItemStack>> result = new LinkedHashMap<String, List<ItemStack>>();
                for (String name : names) {
                    if (name == null) {
                        continue;
                    }
                    List<ItemStack> ores = OreDictionary.getOres(name);
                    if (ores != null) {
                        result.put(name, ores);
                    }
                }
                return result;
            } catch (LinkageError e) {
                // Unit tests run without the Forge/vanilla bootstrap; the live game never takes this path.
                return Collections.emptyMap();
            } catch (RuntimeException e) {
                return Collections.emptyMap();
            }
        }
    }
}
