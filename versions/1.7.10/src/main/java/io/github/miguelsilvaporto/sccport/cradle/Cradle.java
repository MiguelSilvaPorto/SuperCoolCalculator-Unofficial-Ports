/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Registration entry point of the Stellar Cradle, great cradles, confinement coil, deck,
 * obelisk, Mini Sun and orbit light; adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/SccRegistry.java and star/StellarGear.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;

import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.breaking.BreakingChronon;
import io.github.miguelsilvaporto.sccport.orbit.OrbitLightSupport;

/** Registration of every block and item of the cradle package. */
public final class Cradle {

    public static CreativeTabs TAB;

    public static BlockStellarCradle STELLAR_CRADLE;
    public static BlockGreatCradle BIG_STELLAR_CRADLE;
    public static BlockGreatCradle HUGE_STELLAR_CRADLE;
    public static BlockConfinementCoil CONFINEMENT_COIL;
    public static BlockCradleDeck CRADLE_DECK;
    public static BlockCradleObelisk CRADLE_OBELISK;
    public static BlockMiniSun MINI_SUN;
    public static Item MINI_SUN_ITEM;
    public static BlockOrbitLight ORBIT_LIGHT;

    private static final OrbitLightSupport.LightKeeper MINI_SUN_LIGHTS = new OrbitLightSupport.LightKeeper() {

        @Override
        public boolean lightsHere(net.minecraft.world.World world, int x, int y, int z) {
            return SunLights.lightsHere(world, x, y, z);
        }
    };

    private static final Map<Block, Item> FALLBACK_BLOCKS = new IdentityHashMap<Block, Item>();
    private static boolean prepared;
    private static boolean initialized;

    static {
        prepare();
    }

    private Cradle() {}

    /** Creates blocks and items without registering them, so tests can use the fields. */
    private static synchronized void prepare() {
        if (prepared) {
            return;
        }
        prepared = true;
        TAB = SccPort.tabStorage;
        STELLAR_CRADLE = new BlockStellarCradle();
        STELLAR_CRADLE.setCreativeTab(TAB);
        BIG_STELLAR_CRADLE = new BlockGreatCradle(5);
        BIG_STELLAR_CRADLE.setCreativeTab(TAB);
        HUGE_STELLAR_CRADLE = new BlockGreatCradle(7);
        HUGE_STELLAR_CRADLE.setCreativeTab(TAB);
        CONFINEMENT_COIL = new BlockConfinementCoil();
        CONFINEMENT_COIL.setCreativeTab(TAB);
        CRADLE_DECK = new BlockCradleDeck();
        CRADLE_DECK.setCreativeTab(TAB);
        CRADLE_OBELISK = new BlockCradleObelisk();
        CRADLE_OBELISK.setCreativeTab(TAB);
        MINI_SUN = new BlockMiniSun();
        MINI_SUN.setCreativeTab(TAB);
        ORBIT_LIGHT = new BlockOrbitLight();
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        prepare();
        CradleLang.register();
        GameRegistry.registerBlock(STELLAR_CRADLE, "stellar_cradle");
        GameRegistry.registerBlock(BIG_STELLAR_CRADLE, "big_stellar_cradle");
        GameRegistry.registerBlock(HUGE_STELLAR_CRADLE, "huge_stellar_cradle");
        GameRegistry.registerBlock(CONFINEMENT_COIL, "confinement_coil");
        GameRegistry.registerBlock(CRADLE_DECK, "cradle_deck");
        GameRegistry.registerBlock(CRADLE_OBELISK, "cradle_obelisk");
        GameRegistry.registerBlock(MINI_SUN, MiniSunItem.class, "mini_sun");
        MINI_SUN_ITEM = Item.getItemFromBlock(MINI_SUN);
        OrbitLightSupport.registerKeeper(MINI_SUN_LIGHTS);
        GameRegistry.registerTileEntity(TileEntityStellarCradle.class, SccPort.MODID + ":stellar_cradle");
        GameRegistry.registerTileEntity(TileEntityMiniSun.class, SccPort.MODID + ":mini_sun");
        CradleActions.register();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new MiniSunSpawnGuard());
        if (SccPort.instance != null) {
            cpw.mods.fml.common.registry.EntityRegistry
                .registerModEntity(MiniSunEntity.class, "mini_sun", 2, SccPort.instance, 64, 5, true);
        }
        BreakingChronon.registerSource("stellar_cradle");
    }

    /** The registered ItemBlock in game, or a stable fallback for tests before pre-init. */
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
            item = new ItemBlock(block);
            FALLBACK_BLOCKS.put(block, item);
        }
        return item;
    }
}
