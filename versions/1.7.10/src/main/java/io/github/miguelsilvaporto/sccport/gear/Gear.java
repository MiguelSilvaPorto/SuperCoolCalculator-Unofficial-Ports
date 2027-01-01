package io.github.miguelsilvaporto.sccport.gear;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraftforge.common.MinecraftForge;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.gear.gravity.GravityServer;
import io.github.miguelsilvaporto.sccport.SccPort;

/** Registration entry point of the Stellar Gear package. */
public final class Gear {

    private Gear() {}

    public static net.minecraft.creativetab.CreativeTabs TAB;
    public static Item DRILL;
    public static Item BLADE;
    public static Item BOW;
    public static Item EXO_HELMET;
    public static Item EXO_CHEST;
    public static Item EXO_LEGS;
    public static Item EXO_BOOTS;
    public static Item SHIELD;
    public static Block STARLIGHT;

    private static boolean initialized;

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        GearLang.register();
        TAB = io.github.miguelsilvaporto.sccport.SccPort.tabStorage;
        STARLIGHT = new BlockStarlight();
        GameRegistry.registerBlock(STARLIGHT, "starlight");
        DRILL = register(new StellarDrillItem(), "stellar_drill");
        BLADE = register(new StellarBladeItem(), "stellar_blade");
        BOW = register(new StellarBowItem(), "stellar_bow");
        EXO_HELMET = register(new StellarExoItem(GearEffect.Kind.EXO_HELMET), "stellar_exo_helmet");
        EXO_CHEST = register(new StellarExoItem(GearEffect.Kind.EXO_CHEST), "stellar_exo_chestplate");
        EXO_LEGS = register(new StellarExoItem(GearEffect.Kind.EXO_LEGS), "stellar_exo_leggings");
        EXO_BOOTS = register(new StellarExoItem(GearEffect.Kind.EXO_BOOTS), "stellar_exo_boots");
        SHIELD = register(new StarShieldItem(), "star_shield");
        for (StellarModule module : StellarModule.values()) {
            Item item = register(new StellarModuleItem(module), "stellar_module_" + module.id);
            GearModules.ITEMS.put(module, item);
        }
        GearEvents events = new GearEvents();
        ExoEvents exo = new ExoEvents();
        ModuleEvents modules = new ModuleEvents();
        TimeStop timeStop = new TimeStop();
        ShieldEvents shield = new ShieldEvents();
        GearWirelessEvents wireless = new GearWirelessEvents();
        MinecraftForge.EVENT_BUS.register(events);
        MinecraftForge.EVENT_BUS.register(exo);
        MinecraftForge.EVENT_BUS.register(modules);
        MinecraftForge.EVENT_BUS.register(timeStop);
        MinecraftForge.EVENT_BUS.register(shield);
        FMLCommonHandler.instance()
            .bus()
            .register(shield);
        FMLCommonHandler.instance()
            .bus()
            .register(exo);
        FMLCommonHandler.instance()
            .bus()
            .register(modules);
        FMLCommonHandler.instance()
            .bus()
            .register(wireless);
        FMLCommonHandler.instance()
            .bus()
            .register(new QuietEffects());
        GearNetwork.init();
        GravityServer.init();
        GravityServer walls = new GravityServer();
        MinecraftForge.EVENT_BUS.register(walls);
        FMLCommonHandler.instance()
            .bus()
            .register(walls);
        if (SccPort.instance != null) {
            EntityRegistry.registerModEntity(StarArrowEntity.class, "star_arrow", 0, SccPort.instance, 64, 20, true);
            EntityRegistry
                .registerModEntity(PlasmaSickleEntity.class, "plasma_sickle", 1, SccPort.instance, 64, 1, true);
        }
    }

    private static Item register(Item item, String name) {
        item.setCreativeTab(TAB);
        GameRegistry.registerItem(item, name);
        return item;
    }
}
