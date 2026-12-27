package io.github.miguelsilvaporto.sccport.forge;

import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;

/** Registration entry point of the Star Forge package. */
public final class Forge {

    public static net.minecraft.creativetab.CreativeTabs TAB;

    private static boolean initialized;

    private Forge() {}

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        ForgeLang.register();
        TAB = io.github.miguelsilvaporto.sccport.SccPort.tabStorage;
        ForgeMaterials.register(TAB);
        ForgeBlocks.init();
        GameRegistry.registerTileEntity(TileEntityStarAnvil.class, SccPort.MODID + ":star_anvil");
        GameRegistry.registerTileEntity(TileEntityStarForge.class, SccPort.MODID + ":star_forge");
        ForgeNetwork.register();
    }
}
