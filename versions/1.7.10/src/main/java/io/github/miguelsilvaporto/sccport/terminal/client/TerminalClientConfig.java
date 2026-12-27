package io.github.miguelsilvaporto.sccport.terminal.client;

import java.io.File;
import java.nio.file.Path;

import net.minecraft.client.Minecraft;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;

/** Loads and saves the client-side terminal choices in the game's config folder. */
@SideOnly(Side.CLIENT)
public final class TerminalClientConfig {

    private static final String FILE_NAME = "scc_unofficial-client.properties";
    private static TerminalPreferences preferences;

    private TerminalClientConfig() {}

    public static TerminalPreferences get() {
        if (preferences == null) {
            preferences = new TerminalPreferences();
            Path path = path();
            preferences.load(path);
        }
        return preferences;
    }

    public static void save() {
        if (preferences != null) {
            if (!preferences.save(path())) {
                SccPort.LOG.warn("Could not save terminal choices to {}", path());
            }
        }
    }

    private static Path path() {
        Minecraft mc = Minecraft.getMinecraft();
        File dataDir = mc == null || mc.mcDataDir == null ? new File(".") : mc.mcDataDir;
        return new File(new File(dataDir, "config"), FILE_NAME).toPath();
    }
}
