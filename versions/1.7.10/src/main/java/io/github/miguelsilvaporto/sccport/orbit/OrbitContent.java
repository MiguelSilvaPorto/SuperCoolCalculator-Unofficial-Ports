/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Blocks and items of the orbit package,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/StarGadgets.java and
 * gear/ConstellationPedestalBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;

import cpw.mods.fml.common.registry.GameRegistry;

public final class OrbitContent {

    public static OrbitFormationItem FORMATION;
    public static final Map<OrbitRole, OrbitSatelliteItem> SATELLITES = new EnumMap<OrbitRole, OrbitSatelliteItem>(
        OrbitRole.class);
    public static ConstellationExpansionItem EXPANSION_I;
    public static ConstellationExpansionItem EXPANSION_II;
    public static ConstellationPedestalBlock PEDESTAL;
    public static OrbitLightBlock ORBIT_LIGHT;

    private OrbitContent() {}

    static void register(CreativeTabs tab) {
        FORMATION = (OrbitFormationItem) item(new OrbitFormationItem(), "orbit_formation", tab);
        boolean magic = OrbitMagic.anyLoaded();
        for (OrbitRole role : OrbitRole.values()) {
            OrbitSatelliteItem satellite = new OrbitSatelliteItem(role);
            if (role != OrbitRole.MAGIC || magic) {
                satellite.setCreativeTab(tab);
            }
            GameRegistry.registerItem(satellite, "orbit_satellite_" + role.id);
            SATELLITES.put(role, satellite);
        }
        EXPANSION_I = (ConstellationExpansionItem) item(
            new ConstellationExpansionItem(5, false),
            "constellation_expansion_i",
            tab);
        EXPANSION_II = (ConstellationExpansionItem) item(
            new ConstellationExpansionItem(6, true),
            "constellation_expansion_ii",
            tab);
        PEDESTAL = new ConstellationPedestalBlock();
        PEDESTAL.setCreativeTab(tab);
        GameRegistry.registerBlock(PEDESTAL, ItemConstellationPedestal.class, "constellation_pedestal");
        GameRegistry
            .registerTileEntity(TileEntityConstellationPedestal.class, OrbitMod.MODID + ":constellation_pedestal");
        ORBIT_LIGHT = io.github.miguelsilvaporto.sccport.cradle.Cradle.ORBIT_LIGHT != null
            ? io.github.miguelsilvaporto.sccport.cradle.Cradle.ORBIT_LIGHT
            : new OrbitLightBlock();
        GameRegistry.registerBlock(ORBIT_LIGHT, "orbit_light");
    }

    private static Item item(Item item, String name, CreativeTabs tab) {
        item.setCreativeTab(tab);
        GameRegistry.registerItem(item, name);
        return item;
    }

    public static Map<OrbitRole, OrbitSatelliteItem> satellites() {
        return Collections.unmodifiableMap(SATELLITES);
    }
}
