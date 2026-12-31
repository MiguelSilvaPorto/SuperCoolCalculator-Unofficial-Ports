package io.github.miguelsilvaporto.sccport.proxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;

import cpw.mods.fml.relauncher.FMLLaunchHandler;

/** Changes to blocks of other mods; they are only asked for when that mod is there. */
@LateMixin
public class SccLateMixins implements ILateMixinLoader {

    @Override
    public String getMixinConfig() {
        return "mixins.scc_unofficial.late.json";
    }

    @Override
    public List<String> getMixins(Set<String> loadedMods) {
        List<String> mixins = new ArrayList<String>();
        if (loadedMods.contains("TConstruct") && FMLLaunchHandler.side()
            .isClient()) {
            mixins.add("TinkersGlassMixin");
            mixins.add("TinkersGlassMetaMixin");
        }
        return mixins;
    }
}
