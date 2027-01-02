package io.github.miguelsilvaporto.sccport.sky;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;

import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Registration entry point of the sky package (five objects, lenses, harvester, quarry). */
public final class Sky {

    public static final int GUI_SKY_HARVESTER = 12;
    public static final int GUI_STAR_QUARRY = 13;
    public static net.minecraft.creativetab.CreativeTabs TAB;
    public static StarChartItem STAR_CHART;
    public static final LensItem[] LENSES = new LensItem[SccTier.values().length];
    public static BlockSkyHarvester SKY_HARVESTER;
    public static BlockSkyHarvester BIG_SKY_HARVESTER;
    public static BlockSkyHarvester HUGE_SKY_HARVESTER;
    public static BlockHarvesterMast HARVESTER_MAST;
    public static BlockHarvesterMirror HARVESTER_MIRROR;
    public static final BlockStarQuarry[] STAR_QUARRIES = new BlockStarQuarry[SccTier.values().length];
    public static final QuarryCardItem[] CARDS = new QuarryCardItem[QuarryCardItem.Kind.values().length];
    public static QuarrySurveyItem QUARRY_SURVEY_TOOL;

    private static final Map<Block, Item> FALLBACK_BLOCKS = new IdentityHashMap<Block, Item>();
    private static boolean prepared;
    private static boolean initialized;

    static {
        prepare();
    }

    private Sky() {}

    /** Creates the items and blocks without touching the game registries; tests may call this via the fields. */
    private static synchronized void prepare() {
        if (prepared) {
            return;
        }
        prepared = true;
        TAB = io.github.miguelsilvaporto.sccport.SccPort.tabStorage;
        STAR_CHART = new StarChartItem();
        STAR_CHART.setCreativeTab(TAB);
        for (SccTier tier : SccTier.values()) {
            LensItem lens = new LensItem(tier);
            lens.setCreativeTab(TAB);
            LENSES[tier.ordinal()] = lens;
        }
        SKY_HARVESTER = new BlockSkyHarvester();
        SKY_HARVESTER.setCreativeTab(TAB);
        BIG_SKY_HARVESTER = new BlockGreatHarvester(3);
        BIG_SKY_HARVESTER.setCreativeTab(TAB);
        HUGE_SKY_HARVESTER = new BlockGreatHarvester(5);
        HUGE_SKY_HARVESTER.setCreativeTab(TAB);
        HARVESTER_MAST = new BlockHarvesterMast();
        HARVESTER_MAST.setCreativeTab(TAB);
        HARVESTER_MIRROR = new BlockHarvesterMirror();
        HARVESTER_MIRROR.setCreativeTab(TAB);
        for (SccTier tier : SccTier.values()) {
            BlockStarQuarry quarry = new BlockStarQuarry(tier);
            quarry.setCreativeTab(TAB);
            STAR_QUARRIES[tier.ordinal()] = quarry;
        }
        for (QuarryCardItem.Kind kind : QuarryCardItem.Kind.values()) {
            QuarryCardItem card = new QuarryCardItem(kind);
            card.setCreativeTab(TAB);
            CARDS[kind.ordinal()] = card;
        }
        QUARRY_SURVEY_TOOL = new QuarrySurveyItem();
        QUARRY_SURVEY_TOOL.setCreativeTab(TAB);
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        prepared = true;
        initialized = true;
        SkyLang.register();
        GameRegistry.registerItem(STAR_CHART, "star_chart");
        for (SccTier tier : SccTier.values()) {
            GameRegistry.registerItem(LENSES[tier.ordinal()], "lens_" + tier.id());
        }
        GameRegistry.registerBlock(SKY_HARVESTER, "sky_harvester");
        GameRegistry.registerBlock(BIG_SKY_HARVESTER, "big_sky_harvester");
        GameRegistry.registerBlock(HUGE_SKY_HARVESTER, "huge_sky_harvester");
        GameRegistry.registerBlock(HARVESTER_MAST, "harvester_mast");
        GameRegistry.registerBlock(HARVESTER_MIRROR, "harvester_mirror");
        GameRegistry.registerTileEntity(TileEntitySkyHarvester.class, SccPort.MODID + ":sky_harvester");
        for (SccTier tier : SccTier.values()) {
            String name = tier == SccTier.BASIC ? "star_quarry" : "star_quarry_" + tier.id();
            GameRegistry.registerBlock(STAR_QUARRIES[tier.ordinal()], name);
        }
        for (QuarryCardItem.Kind kind : QuarryCardItem.Kind.values()) {
            GameRegistry.registerItem(CARDS[kind.ordinal()], kind.itemName());
        }
        GameRegistry.registerItem(QUARRY_SURVEY_TOOL, "quarry_survey_tool");
        GameRegistry.registerTileEntity(TileEntityStarQuarry.class, SccPort.MODID + ":star_quarry");
        SkyNetwork.register();
        QuarryChunks.register(SccPort.instance);
    }

    public static LensItem lens(SccTier tier) {
        return tier == null ? LENSES[SccTier.BASIC.ordinal()] : LENSES[tier.ordinal()];
    }

    /**
     * The registered ItemBlock in game, or a stable fallback ItemBlock for recipe tables in
     * unit tests that do not run the pre-initialization registration.
     */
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
