package io.github.miguelsilvaporto.sccport.client;

import java.io.File;
import java.util.Arrays;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.sky.SkySettings;

/**
 * Client sky configuration stored in the normal Forge config file. The file modification time is checked once per
 * second on the client so edits take effect without restarting the game.
 */
@SideOnly(Side.CLIENT)
public final class SccClientConfig {

    private static final String CATEGORY = "sky";

    private static volatile SkySettings settings = SkySettings.defaults();
    private static File file;
    private static long lastModified;
    private static long lastLength;

    private SccClientConfig() {}

    public static SkySettings get() {
        return settings;
    }

    public static void init(File configFile) {
        file = configFile;
        load(true);
    }

    public static void reloadIfChanged() {
        File current = file;
        if (current == null) {
            return;
        }
        long modified = current.exists() ? current.lastModified() : 0L;
        long length = current.exists() ? current.length() : 0L;
        if (modified == lastModified && length == lastLength) {
            return;
        }
        load(false);
    }

    private static void load(boolean initial) {
        File current = file;
        if (current == null) {
            return;
        }
        try {
            Configuration config = new Configuration(current);
            Property enabledProperty = config.get(
                CATEGORY,
                "enabled",
                SkySettings.DEFAULT_ENABLED,
                "Draw the five Super Cool Calculator sky objects on top of the normal sky.");
            Property brightnessProperty = config.get(
                CATEGORY,
                "brightness",
                SkySettings.DEFAULT_BRIGHTNESS_PERCENT,
                "Brightness of the sky objects in percent (0-100, default 100).",
                0,
                100);
            Property dimensionsProperty = config.get(
                CATEGORY,
                "dimensions",
                new int[] { 0 },
                "Dimension ids where the SCC sky is drawn. Default: 0 (Overworld).");
            SkySettings loaded = new SkySettings(
                enabledProperty.getBoolean(SkySettings.DEFAULT_ENABLED),
                brightnessProperty.getInt(SkySettings.DEFAULT_BRIGHTNESS_PERCENT),
                dimensionsProperty.getIntList());
            if (config.hasChanged()) {
                config.save();
            }
            SkySettings previous = settings;
            settings = loaded;
            rememberFileState(current);
            if (!initial && !same(previous, loaded)) {
                SccPort.LOG.info(
                    "Reloaded sky config: enabled={}, brightness={}%, dimensions={}",
                    Boolean.valueOf(loaded.isEnabled()),
                    Integer.valueOf(loaded.brightnessPercent()),
                    Arrays.toString(loaded.dimensions()));
            }
        } catch (Throwable t) {
            rememberFileState(current);
            SccPort.LOG.error("Could not load sky config {}: {}", current.getName(), oneLine(t));
        }
    }

    private static void rememberFileState(File current) {
        lastModified = current.exists() ? current.lastModified() : 0L;
        lastLength = current.exists() ? current.length() : 0L;
    }

    private static boolean same(SkySettings a, SkySettings b) {
        return a.isEnabled() == b.isEnabled() && a.brightnessPercent() == b.brightnessPercent()
            && Arrays.equals(a.dimensions(), b.dimensions());
    }

    private static String oneLine(Throwable t) {
        if (t == null) {
            return "unknown error";
        }
        return String.valueOf(t)
            .replace('\n', ' ')
            .replace('\r', ' ');
    }
}
