package codechicken.nei;

import java.io.File;

/** Test fake of NEI's client settings file location. */
public final class NEIClientConfig {

    public static File configDir = new File(System.getProperty("java.io.tmpdir"), "scc-fake-nei-config");
    public static ConfigSet global = new ConfigSet();

    private NEIClientConfig() {}

    public static void reset() {
        configDir = new File(System.getProperty("java.io.tmpdir"), "scc-fake-nei-config");
        global = new ConfigSet();
    }

    public static final class ConfigSet {

        public final ConfigFile config = new ConfigFile();
    }

    public static final class ConfigFile {

        public File file = new File(configDir, "client.cfg");
    }
}
