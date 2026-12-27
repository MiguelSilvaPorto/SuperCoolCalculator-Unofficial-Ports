package io.github.miguelsilvaporto.sccport.forge;

/** Registration entry point of the Star Forge package. */
public final class Forge {

    public static ForgeCreativeTab TAB;

    private static boolean initialized;

    private Forge() {}

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        ForgeLang.register();
        TAB = new ForgeCreativeTab();
        ForgeMaterials.register(TAB);
        ForgeBlocks.init();
        ForgeNetwork.register();
    }
}
