package io.github.miguelsilvaporto.sccport;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

/** Unofficial 1.7.10 port of Super Cool Calculator by XxRonaldxX, based on version 1.7.3. */
@Mod(modid = SccPort.MODID, version = Tags.VERSION, name = SccPort.NAME, acceptedMinecraftVersions = "[1.7.10]")
public class SccPort {

    public static final String MODID = "scc_unofficial";
    public static final String NAME = "Super Cool Calculator (Unofficial Port)";
    public static final Logger LOG = LogManager.getLogger(MODID);

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        LOG.info("{} {} loaded", NAME, Tags.VERSION);
    }
}
