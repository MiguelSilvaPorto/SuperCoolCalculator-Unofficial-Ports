/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Blocks and items of the cosmos package adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), cosmos/Cosmos.java and gear/StarGadgets.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.IdentityHashMap;
import java.util.Map;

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
    public static final BlockConstellationPedestal CONSTELLATION_PEDESTAL = new BlockConstellationPedestal();
    public static final BlockPlanetarium PLANETARIUM = new BlockPlanetarium();
    public static final BlockOrbitLight ORBIT_LIGHT = new BlockOrbitLight();
    public static final ItemOrbitFormation ORBIT_FORMATION = new ItemOrbitFormation();
    public static final ItemOrbitSatellite[] ORBIT_SATELLITES = new ItemOrbitSatellite[OrbitRole.values().length];
    public static final ItemConstellationExpansion EXPANSION_I = new ItemConstellationExpansion(
        5,
        net.minecraft.item.EnumRarity.uncommon);
    public static final ItemConstellationExpansion EXPANSION_II = new ItemConstellationExpansion(
        6,
        net.minecraft.item.EnumRarity.rare);

    static {
        for (OrbitRole role : OrbitRole.values()) {
            ORBIT_SATELLITES[role.ordinal()] = new ItemOrbitSatellite(role);
        }
    }

    private static final Map<Block, Item> FALLBACK_BLOCKS = new IdentityHashMap<Block, Item>();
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
            CONSTELLATION_PEDESTAL.setCreativeTab(tab);
            PLANETARIUM.setCreativeTab(tab);
            ORBIT_FORMATION.setCreativeTab(tab);
            EXPANSION_I.setCreativeTab(tab);
            EXPANSION_II.setCreativeTab(tab);
            for (ItemOrbitSatellite satellite : ORBIT_SATELLITES) {
                satellite.setCreativeTab(tab);
            }
        }
        GameRegistry.registerBlock(METEORITE, CosmosBlockItem.class, "meteorite");
        GameRegistry.registerBlock(SKY_SENSOR, CosmosBlockItem.class, "sky_sensor");
        GameRegistry.registerBlock(CHRONO_DIAL, CosmosBlockItem.class, "chrono_dial");
        GameRegistry.registerBlock(OBSERVATORY, CosmosBlockItem.class, "stellar_observatory");
        GameRegistry.registerItem(STAR_LOGBOOK, "star_logbook");
        GameRegistry.registerTileEntity(TileEntitySkySensor.class, CosmosMod.MODID + ":sky_sensor");
        GameRegistry.registerTileEntity(TileEntityChronoDial.class, CosmosMod.MODID + ":chrono_dial");
        GameRegistry.registerTileEntity(TileEntityObservatory.class, CosmosMod.MODID + ":stellar_observatory");
        GameRegistry.registerBlock(CONSTELLATION_PEDESTAL, CosmosBlockItem.class, "constellation_pedestal");
        GameRegistry.registerBlock(PLANETARIUM, CosmosBlockItem.class, "planetarium");
        GameRegistry.registerBlock(ORBIT_LIGHT, null, "orbit_light");
        GameRegistry
            .registerTileEntity(TileEntityConstellationPedestal.class, CosmosMod.MODID + ":constellation_pedestal");
        GameRegistry.registerTileEntity(TileEntityPlanetarium.class, CosmosMod.MODID + ":planetarium");
        GameRegistry.registerItem(ORBIT_FORMATION, "orbit_formation");
        for (OrbitRole role : OrbitRole.values()) {
            GameRegistry.registerItem(ORBIT_SATELLITES[role.ordinal()], "orbit_satellite_" + role.id());
        }
        GameRegistry.registerItem(EXPANSION_I, "constellation_expansion_i");
        GameRegistry.registerItem(EXPANSION_II, "constellation_expansion_ii");
    }

    public static Item orbitSatelliteFor(int role) {
        return ORBIT_SATELLITES[Math.floorMod(role, ORBIT_SATELLITES.length)];
    }

    /** The registered ItemBlock in game, or a stable fallback ItemBlock in unit tests. */
    public static synchronized Item blockItem(Block block) {
        if (block == null) {
            return null;
        }
        Item item = Item.getItemFromBlock(block);
        if (item != null) {
            return item;
        }
        item = FALLBACK_BLOCKS.get(block);
        if (item == null) {
            item = new CosmosBlockItem(block);
            FALLBACK_BLOCKS.put(block, item);
        }
        return item;
    }
}
