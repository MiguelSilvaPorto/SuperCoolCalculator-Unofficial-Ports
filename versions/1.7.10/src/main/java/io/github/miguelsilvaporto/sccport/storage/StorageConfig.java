package io.github.miguelsilvaporto.sccport.storage;

import java.io.File;
import java.util.Arrays;

import net.minecraftforge.common.config.Configuration;

/**
 * Configuration for storage access. The refused list is a replacement list, not an addition: remove
 * the default entry to allow Botania's open crate, or add registry names / tile entity class names
 * of other blocks that drop or lose items.
 */
public final class StorageConfig {

    static final String CATEGORY = "storage";
    static final String REFUSED_KEY = "refusedStorages";
    static final String DEFAULT_REFUSED = "Botania:openCrate";

    private static final String REFUSED_COMMENT = "Blocks that StorageAccess refuses because they drop or lose items put into them. "
        + "Use block registry names (modid:name) or tile entity class names, one per entry, case-insensitive. "
        + "This list replaces the defaults: remove entries to allow a block or add entries to refuse more. "
        + "The default entry refuses Botania's open crate.";

    private StorageConfig() {}

    /** Current setting for the diagnostics report. */
    public static java.util.List<String> reportSettings() {
        java.util.List<String> lines = new java.util.ArrayList<String>();
        lines.add("storage.refusedStorages = " + StorageAccess.refusedStorages());
        return lines;
    }

    public static void load(File file) {
        if (file == null) {
            StorageAccess.resetRefusedStorages();
            return;
        }
        Configuration config = new Configuration(file);
        config.load();
        String[] names = config.getStringList(REFUSED_KEY, CATEGORY, new String[] { DEFAULT_REFUSED }, REFUSED_COMMENT);
        StorageAccess.setRefusedStorages(Arrays.asList(names));
        if (config.hasChanged()) {
            config.save();
        }
    }
}
