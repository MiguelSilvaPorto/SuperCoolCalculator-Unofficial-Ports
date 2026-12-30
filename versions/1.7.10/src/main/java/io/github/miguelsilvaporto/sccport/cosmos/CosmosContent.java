/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Blocks and items of the cosmos package adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), cosmos/Cosmos.java and gear/StarGadgets.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;

import cpw.mods.fml.common.registry.GameRegistry;

/** One registration entry point; static fields exist before Forge registers them for tests. */
public final class CosmosContent {

    public static final BlockMeteorite METEORITE = new BlockMeteorite();
    public static final BlockSkySensor SKY_SENSOR = new BlockSkySensor();
    public static final ItemStarLogbook STAR_LOGBOOK = new ItemStarLogbook();
    public static final BlockChronoDial CHRONO_DIAL = new BlockChronoDial();
    public static final BlockObservatory OBSERVATORY = new BlockObservatory();
    public static final BlockPlanetarium PLANETARIUM = new BlockPlanetarium();
    private static boolean registered;

    private CosmosContent() {}

    public static synchronized void register(CreativeTabs tab) {
        if (registered) {
            return;
        }
        registered = true;
        if (tab != null) {
            METEORITE.setCreativeTab(tab);
            SKY_SENSOR.setCreativeTab(tab);
            STAR_LOGBOOK.setCreativeTab(tab);
            CHRONO_DIAL.setCreativeTab(tab);
            OBSERVATORY.setCreativeTab(tab);
            PLANETARIUM.setCreativeTab(tab);
        }
        GameRegistry.registerBlock(METEORITE, CosmosBlockItem.class, "meteorite");
        GameRegistry.registerBlock(SKY_SENSOR, CosmosBlockItem.class, "sky_sensor");
        GameRegistry.registerBlock(CHRONO_DIAL, CosmosBlockItem.class, "chrono_dial");
        GameRegistry.registerBlock(OBSERVATORY, CosmosBlockItem.class, "stellar_observatory");
        GameRegistry.registerItem(STAR_LOGBOOK, "star_logbook");
        GameRegistry.registerTileEntity(TileEntitySkySensor.class, CosmosMod.MODID + ":sky_sensor");
        GameRegistry.registerTileEntity(TileEntityChronoDial.class, CosmosMod.MODID + ":chrono_dial");
        GameRegistry.registerTileEntity(TileEntityObservatory.class, CosmosMod.MODID + ":stellar_observatory");
        GameRegistry.registerBlock(PLANETARIUM, CosmosBlockItem.class, "planetarium");
        GameRegistry.registerTileEntity(TileEntityPlanetarium.class, CosmosMod.MODID + ":planetarium");
    }
}
