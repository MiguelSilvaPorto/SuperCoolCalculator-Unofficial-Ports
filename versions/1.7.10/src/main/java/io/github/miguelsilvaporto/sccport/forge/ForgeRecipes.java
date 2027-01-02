package io.github.miguelsilvaporto.sccport.forge;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.config.Configuration;

import io.github.miguelsilvaporto.sccport.block.BlockTransferCalculator;
import io.github.miguelsilvaporto.sccport.cradle.Cradle;
import io.github.miguelsilvaporto.sccport.crafter.CrafterBlocks;
import io.github.miguelsilvaporto.sccport.crafter.CrafterNames;
import io.github.miguelsilvaporto.sccport.distributor.DistributorBlocks;
import io.github.miguelsilvaporto.sccport.gear.Gear;
import io.github.miguelsilvaporto.sccport.gear.GearModules;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;
import io.github.miguelsilvaporto.sccport.gear.StellarModuleItem;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.sky.Sky;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.tier.TierItems;
import io.github.miguelsilvaporto.sccport.vault.VaultKind;
import io.github.miguelsilvaporto.sccport.vault.VaultStorage;

/**
 * Forging reactions (the Star Forge table) and crafting-table recipes of the Star Forge package,
 * translated from Super Cool Calculator 1.7.3 recipe JSON files (MIT, XxRonaldxX). The 100 forging
 * rows implemented here are every reaction whose result item exists in this branch (including the
 * 17 Calculation Crafter rows, the 25 machine/storage tier steps, the 5 Stellar Distributor tiers,
 * the Big and Huge Sky Harvester cores and the Big and Huge Stellar Cradle cores); the other rows
 * stay documented in
 * {@code docs/research/star-forge.md} and {@code docs/research/nei-pages.md}.
 */
public final class ForgeRecipes {

    private static List<ForgeRecipe> forging;
    private static final Map<String, Item> FALLBACK_CRAFTERS = new LinkedHashMap<String, Item>();

    private ForgeRecipes() {}

    /** Drops the cached table after blocks register (or after a test injects recipes). */
    public static synchronized void resetForgeCache() {
        forging = null;
    }

    /** Items needed to build the crafting definitions; injectable so tests avoid Forge startup. */
    public static final class GameItems {

        public final Item cable;
        public final Item starForge;
        public final Item starForgeFrame;
        public final Item focusPylon;
        public final Item starAnvil;
        public final Item drill;
        public final Item blade;
        public final Item bow;
        public final Item exoHelmet;
        public final Item exoChest;
        public final Item exoLegs;
        public final Item exoBoots;
        public Item lensBasic;
        public Item lensRed;
        public Item lensYellow;
        public Item lensBlue;
        public Item lensNeutron;
        public Item lensSingularity;
        public Item skyHarvester;
        public Item bigSkyHarvester;
        public Item hugeSkyHarvester;
        public Item harvesterMast;
        public Item harvesterMirror;
        public Item quarryBasic;
        public Item quarryRed;
        public Item quarryYellow;
        public Item quarryBlue;
        public Item quarryNeutron;
        public Item quarrySingularity;
        public Item cardVoid;
        public Item cardSilk;
        public Item cardFortune;
        public Item cardOres;
        public Item cardFluids;
        public Item cardFill;
        public Item cardOrbital;
        public Item cardFilter;
        public Item starChart;
        public Item surveyTool;
        public Item starShield;
        public Item stellarCradle;
        public Item bigStellarCradle;
        public Item hugeStellarCradle;
        public Item confinementCoil;
        public Item cradleDeck;
        public Item cradleObelisk;
        public Item miniSun;

        public GameItems(Item cable, Item starForge, Item starForgeFrame, Item focusPylon, Item starAnvil, Item drill,
            Item blade, Item bow, Item exoHelmet, Item exoChest, Item exoLegs, Item exoBoots) {
            this.cable = cable;
            this.starForge = starForge;
            this.starForgeFrame = starForgeFrame;
            this.focusPylon = focusPylon;
            this.starAnvil = starAnvil;
            this.drill = drill;
            this.blade = blade;
            this.bow = bow;
            this.exoHelmet = exoHelmet;
            this.exoChest = exoChest;
            this.exoLegs = exoLegs;
            this.exoBoots = exoBoots;
        }

        public static GameItems current(Item cableItem) {
            GameItems items = new GameItems(
                cableItem,
                Item.getItemFromBlock(ForgeBlocks.STAR_FORGE),
                Item.getItemFromBlock(ForgeBlocks.STAR_FORGE_FRAME),
                Item.getItemFromBlock(ForgeBlocks.FOCUS_PYLON),
                Item.getItemFromBlock(ForgeBlocks.STAR_ANVIL),
                Gear.DRILL,
                Gear.BLADE,
                Gear.BOW,
                Gear.EXO_HELMET,
                Gear.EXO_CHEST,
                Gear.EXO_LEGS,
                Gear.EXO_BOOTS);
            items.lensBasic = Sky.lens(SccTier.BASIC);
            items.lensRed = Sky.lens(SccTier.RED_DWARF);
            items.lensYellow = Sky.lens(SccTier.YELLOW_STAR);
            items.lensBlue = Sky.lens(SccTier.BLUE_GIANT);
            items.lensNeutron = Sky.lens(SccTier.NEUTRON_STAR);
            items.lensSingularity = Sky.lens(SccTier.SINGULARITY);
            items.skyHarvester = skyBlockItem(Sky.SKY_HARVESTER);
            items.bigSkyHarvester = skyBlockItem(Sky.BIG_SKY_HARVESTER);
            items.hugeSkyHarvester = skyBlockItem(Sky.HUGE_SKY_HARVESTER);
            items.harvesterMast = skyBlockItem(Sky.HARVESTER_MAST);
            items.harvesterMirror = skyBlockItem(Sky.HARVESTER_MIRROR);
            items.quarryBasic = skyBlockItem(Sky.STAR_QUARRIES[SccTier.BASIC.ordinal()]);
            items.quarryRed = skyBlockItem(Sky.STAR_QUARRIES[SccTier.RED_DWARF.ordinal()]);
            items.quarryYellow = skyBlockItem(Sky.STAR_QUARRIES[SccTier.YELLOW_STAR.ordinal()]);
            items.quarryBlue = skyBlockItem(Sky.STAR_QUARRIES[SccTier.BLUE_GIANT.ordinal()]);
            items.quarryNeutron = skyBlockItem(Sky.STAR_QUARRIES[SccTier.NEUTRON_STAR.ordinal()]);
            items.quarrySingularity = skyBlockItem(Sky.STAR_QUARRIES[SccTier.SINGULARITY.ordinal()]);
            items.cardVoid = Sky.CARDS[io.github.miguelsilvaporto.sccport.sky.QuarryCardItem.Kind.VOID.ordinal()];
            items.cardSilk = Sky.CARDS[io.github.miguelsilvaporto.sccport.sky.QuarryCardItem.Kind.SILK.ordinal()];
            items.cardFortune = Sky.CARDS[io.github.miguelsilvaporto.sccport.sky.QuarryCardItem.Kind.FORTUNE.ordinal()];
            items.cardOres = Sky.CARDS[io.github.miguelsilvaporto.sccport.sky.QuarryCardItem.Kind.ORES.ordinal()];
            items.cardFluids = Sky.CARDS[io.github.miguelsilvaporto.sccport.sky.QuarryCardItem.Kind.FLUIDS.ordinal()];
            items.cardFill = Sky.CARDS[io.github.miguelsilvaporto.sccport.sky.QuarryCardItem.Kind.FILL.ordinal()];
            items.cardOrbital = Sky.CARDS[io.github.miguelsilvaporto.sccport.sky.QuarryCardItem.Kind.ORBITAL.ordinal()];
            items.cardFilter = Sky.CARDS[io.github.miguelsilvaporto.sccport.sky.QuarryCardItem.Kind.FILTER.ordinal()];
            items.starChart = Sky.STAR_CHART;
            items.surveyTool = Sky.QUARRY_SURVEY_TOOL;
            items.starShield = Gear.SHIELD;
            items.stellarCradle = Cradle.blockItem(Cradle.STELLAR_CRADLE);
            items.bigStellarCradle = Cradle.blockItem(Cradle.BIG_STELLAR_CRADLE);
            items.hugeStellarCradle = Cradle.blockItem(Cradle.HUGE_STELLAR_CRADLE);
            items.confinementCoil = Cradle.blockItem(Cradle.CONFINEMENT_COIL);
            items.cradleDeck = Cradle.blockItem(Cradle.CRADLE_DECK);
            items.cradleObelisk = Cradle.blockItem(Cradle.CRADLE_OBELISK);
            items.miniSun = Cradle.blockItem(Cradle.MINI_SUN);
            return items;
        }
    }

    public static void register(Configuration config, Item cableItem) {
        ForgeCrafting.register(config, crafting(GameItems.current(cableItem)));
    }

    public static synchronized List<ForgeRecipe> forging() {
        if (forging == null) {
            forging = Collections.unmodifiableList(buildForging());
        }
        return forging;
    }

    public static ForgeRecipe byId(String id) {
        if (id != null) {
            for (ForgeRecipe recipe : forging()) {
                if (recipe.id()
                    .equals(id)) {
                    return recipe;
                }
            }
        }
        return null;
    }

    public static ForgeRecipe find(ItemStack work, ItemStack matter) {
        if (work == null || matter == null || work.getItem() == null || matter.getItem() == null) {
            return null;
        }
        for (ForgeRecipe recipe : forging()) {
            if (recipe.matches(work, matter)) {
                return recipe;
            }
        }
        return null;
    }

    public static boolean isStarMatter(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        Item item = stack.getItem();
        return item == ForgeMaterials.RED_DWARF_EMBER || item == ForgeMaterials.SUN_CORE
            || item == ForgeMaterials.BLUE_PLASMA
            || item == ForgeMaterials.NEUTRONIUM
            || item == ForgeMaterials.DARK_MATTER;
    }

    public static boolean acceptsMatter(ItemStack stack) {
        if (isStarMatter(stack)) {
            return true;
        }
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        for (ForgeRecipe recipe : forging()) {
            if (recipe.matter()
                .matches(stack)) {
                return true;
            }
        }
        return false;
    }

    public static boolean forgeable(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        for (ForgeRecipe recipe : forging()) {
            if (recipe.input()
                .matches(stack)) {
                return true;
            }
        }
        return false;
    }

    public static boolean pairs(ItemStack work, ItemStack matter) {
        if (work == null || matter == null) {
            return false;
        }
        for (ForgeRecipe recipe : forging()) {
            if (recipe.input()
                .matches(work)
                && recipe.matter()
                    .matches(matter)) {
                return true;
            }
        }
        return false;
    }

    private static List<ForgeRecipe> buildForging() {
        List<ForgeRecipe> list = new ArrayList<ForgeRecipe>();

        // Step stones: redstone block + 2/2/2/2/4 tier matter -> next tier's upgrade stone.
        Item redstoneBlock = blockItem(Blocks.redstone_block);
        ForgeIngredient redstone = ForgeIngredient.vanilla("minecraft:redstone_block", redstoneBlock);
        list.add(
            step(
                "upgrade_basic_to_red_dwarf",
                TierItems.UPGRADE_BASIC_TO_RED_DWARF,
                redstone,
                ForgeMaterials.RED_DWARF_EMBER,
                2,
                20000L,
                SccTier.RED_DWARF,
                ForgeRecipe.Event.NORMAL));
        list.add(
            step(
                "upgrade_red_dwarf_to_yellow_star",
                TierItems.UPGRADE_RED_DWARF_TO_YELLOW_STAR,
                redstone,
                ForgeMaterials.SUN_CORE,
                2,
                80000L,
                SccTier.YELLOW_STAR,
                ForgeRecipe.Event.NORMAL));
        list.add(
            step(
                "upgrade_yellow_star_to_blue_giant",
                TierItems.UPGRADE_YELLOW_STAR_TO_BLUE_GIANT,
                redstone,
                ForgeMaterials.BLUE_PLASMA,
                2,
                320000L,
                SccTier.BLUE_GIANT,
                ForgeRecipe.Event.NORMAL));
        list.add(
            step(
                "upgrade_blue_giant_to_neutron_star",
                TierItems.UPGRADE_BLUE_GIANT_TO_NEUTRON_STAR,
                redstone,
                ForgeMaterials.NEUTRONIUM,
                2,
                1280000L,
                SccTier.NEUTRON_STAR,
                ForgeRecipe.Event.SUPERNOVA));
        list.add(
            step(
                "upgrade_neutron_star_to_singularity",
                TierItems.UPGRADE_NEUTRON_STAR_TO_SINGULARITY,
                redstone,
                ForgeMaterials.DARK_MATTER,
                4,
                5120000L,
                SccTier.SINGULARITY,
                ForgeRecipe.Event.COLLAPSE));

        // Stellar steel: netherite ingot + 4 red dwarf ember.
        list.add(
            recipe(
                "stellar_steel_ingot",
                netheriteIngot(),
                1,
                our("red_dwarf_ember", ForgeMaterials.RED_DWARF_EMBER),
                4,
                new ItemStack(ForgeMaterials.STELLAR_STEEL_INGOT, 1),
                120000L,
                SccTier.RED_DWARF,
                ForgeRecipe.Event.NORMAL));

        // Seeds.
        list.add(
            recipe(
                "red_dwarf_seed",
                our("protostar_shell", ForgeMaterials.PROTOSTAR_SHELL),
                1,
                our("red_dwarf_ember", ForgeMaterials.RED_DWARF_EMBER),
                4,
                new ItemStack(ForgeMaterials.RED_DWARF_SEED, 1),
                20000L,
                SccTier.RED_DWARF,
                ForgeRecipe.Event.NORMAL));
        list.add(
            recipe(
                "yellow_star_seed",
                our("red_dwarf_seed", ForgeMaterials.RED_DWARF_SEED),
                1,
                our("sun_core", ForgeMaterials.SUN_CORE),
                4,
                new ItemStack(ForgeMaterials.YELLOW_STAR_SEED, 1),
                80000L,
                SccTier.YELLOW_STAR,
                ForgeRecipe.Event.NORMAL));
        list.add(
            recipe(
                "blue_giant_seed",
                our("yellow_star_seed", ForgeMaterials.YELLOW_STAR_SEED),
                1,
                our("blue_plasma", ForgeMaterials.BLUE_PLASMA),
                4,
                new ItemStack(ForgeMaterials.BLUE_GIANT_SEED, 1),
                320000L,
                SccTier.BLUE_GIANT,
                ForgeRecipe.Event.NORMAL));

        // Star Cores: 2 stellar steel + 4 matter.
        ForgeIngredient steel = our("stellar_steel_ingot", ForgeMaterials.STELLAR_STEEL_INGOT);
        list.add(
            recipe(
                "star_core_red_dwarf",
                steel,
                2,
                our("red_dwarf_ember", ForgeMaterials.RED_DWARF_EMBER),
                4,
                new ItemStack(ForgeMaterials.STAR_CORE_RED_DWARF, 1),
                80000L,
                SccTier.RED_DWARF,
                ForgeRecipe.Event.NORMAL));
        list.add(
            recipe(
                "star_core_yellow_star",
                steel,
                2,
                our("sun_core", ForgeMaterials.SUN_CORE),
                4,
                new ItemStack(ForgeMaterials.STAR_CORE_YELLOW_STAR, 1),
                240000L,
                SccTier.YELLOW_STAR,
                ForgeRecipe.Event.NORMAL));
        list.add(
            recipe(
                "star_core_blue_giant",
                steel,
                2,
                our("blue_plasma", ForgeMaterials.BLUE_PLASMA),
                4,
                new ItemStack(ForgeMaterials.STAR_CORE_BLUE_GIANT, 1),
                640000L,
                SccTier.BLUE_GIANT,
                ForgeRecipe.Event.NORMAL));
        list.add(
            recipe(
                "star_core_neutron_star",
                steel,
                2,
                our("neutronium", ForgeMaterials.NEUTRONIUM),
                4,
                new ItemStack(ForgeMaterials.STAR_CORE_NEUTRON_STAR, 1),
                1600000L,
                SccTier.NEUTRON_STAR,
                ForgeRecipe.Event.SUPERNOVA));
        list.add(
            recipe(
                "star_core_singularity",
                steel,
                2,
                our("dark_matter", ForgeMaterials.DARK_MATTER),
                4,
                new ItemStack(ForgeMaterials.STAR_CORE_SINGULARITY, 1),
                4000000L,
                SccTier.SINGULARITY,
                ForgeRecipe.Event.COLLAPSE));

        // Stellar Modules: each input + 2 tier matter.
        addModule(
            list,
            StellarModule.ARMOR_BREAKER,
            netheriteScrap(),
            ForgeMaterials.BLUE_PLASMA,
            400000L,
            SccTier.BLUE_GIANT);
        addModule(
            list,
            StellarModule.CLARITY,
            vanilla("golden_carrot", Items.golden_carrot),
            ForgeMaterials.SUN_CORE,
            120000L,
            SccTier.YELLOW_STAR);
        addModule(
            list,
            StellarModule.CRITICAL,
            vanilla("blaze_powder", Items.blaze_powder),
            ForgeMaterials.SUN_CORE,
            120000L,
            SccTier.YELLOW_STAR);
        addModule(
            list,
            StellarModule.DETOX,
            // not sugar: that is what the Speed Module is made of
            compat(
                "minecraft:honey_bottle",
                null,
                Items.milk_bucket,
                "minecraft:honey_bottle",
                "etfuturum:honey_bottle",
                "Forestry:honeyDrop"),
            ForgeMaterials.RED_DWARF_EMBER,
            40000L,
            SccTier.RED_DWARF);
        addModule(
            list,
            StellarModule.EFFICIENCY,
            vanilla("redstone", Items.redstone),
            ForgeMaterials.RED_DWARF_EMBER,
            40000L,
            SccTier.RED_DWARF);
        addModule(
            list,
            StellarModule.FORTUNE,
            ForgeIngredient.vanillaBlock("minecraft:lapis_block", Blocks.lapis_block),
            ForgeMaterials.BLUE_PLASMA,
            400000L,
            SccTier.BLUE_GIANT);
        addModule(
            list,
            StellarModule.JUMP,
            compat("minecraft:rabbit_foot", null, Items.slime_ball, "minecraft:rabbit_foot", "etfuturum:rabbit_foot"),
            ForgeMaterials.RED_DWARF_EMBER,
            40000L,
            SccTier.RED_DWARF);
        addModule(
            list,
            StellarModule.LIGHT,
            vanilla("glowstone_dust", Items.glowstone_dust),
            ForgeMaterials.RED_DWARF_EMBER,
            40000L,
            SccTier.RED_DWARF);
        addModule(
            list,
            StellarModule.LOOTING,
            vanilla("emerald", Items.emerald),
            ForgeMaterials.SUN_CORE,
            120000L,
            SccTier.YELLOW_STAR);
        addModule(
            list,
            StellarModule.POWER,
            vanilla("arrow", Items.arrow),
            ForgeMaterials.RED_DWARF_EMBER,
            40000L,
            SccTier.RED_DWARF);
        addModule(
            list,
            StellarModule.QUICK_DRAW,
            vanilla("string", Items.string),
            ForgeMaterials.SUN_CORE,
            120000L,
            SccTier.YELLOW_STAR);
        addModule(
            list,
            StellarModule.REGENERATION,
            vanilla("ghast_tear", Items.ghast_tear),
            ForgeMaterials.SUN_CORE,
            120000L,
            SccTier.YELLOW_STAR);
        addModule(
            list,
            StellarModule.SHARPNESS,
            vanilla("quartz", Items.quartz),
            ForgeMaterials.RED_DWARF_EMBER,
            40000L,
            SccTier.RED_DWARF);
        addModule(
            list,
            StellarModule.SPEED,
            vanilla("sugar", Items.sugar),
            ForgeMaterials.RED_DWARF_EMBER,
            40000L,
            SccTier.RED_DWARF);
        addModule(
            list,
            StellarModule.STAR_SIGHT,
            compat("minecraft:spyglass", null, Items.compass, "minecraft:spyglass", "etfuturum:spyglass"),
            ForgeMaterials.BLUE_PLASMA,
            400000L,
            SccTier.BLUE_GIANT);
        addModule(
            list,
            StellarModule.STEP_ASSIST,
            compat(
                "minecraft:scaffolding",
                null,
                blockItem(Blocks.ladder),
                "minecraft:scaffolding",
                "etfuturum:scaffolding"),
            ForgeMaterials.RED_DWARF_EMBER,
            40000L,
            SccTier.RED_DWARF);
        addModule(
            list,
            StellarModule.TRASH_FILTER,
            ForgeIngredient.vanillaBlock("minecraft:hopper", Blocks.hopper),
            ForgeMaterials.RED_DWARF_EMBER,
            40000L,
            SccTier.RED_DWARF);
        addModule(
            list,
            StellarModule.VITALITY,
            vanilla("golden_apple", Items.golden_apple),
            ForgeMaterials.RED_DWARF_EMBER,
            40000L,
            SccTier.RED_DWARF);
        addModule(
            list,
            StellarModule.WATER_BREATHING,
            compat(
                "minecraft:nautilus_shell",
                null,
                Items.fish,
                "minecraft:nautilus_shell",
                "etfuturum:nautilus_shell"),
            ForgeMaterials.RED_DWARF_EMBER,
            40000L,
            SccTier.RED_DWARF);
        addModule(
            list,
            StellarModule.WATER_WALK,
            ForgeIngredient.vanillaBlock("minecraft:lily_pad", Blocks.waterlily),
            ForgeMaterials.SUN_CORE,
            120000L,
            SccTier.YELLOW_STAR);

        Item lensBasic = Sky.lens(SccTier.BASIC);
        Item lensRed = Sky.lens(SccTier.RED_DWARF);
        Item lensYellow = Sky.lens(SccTier.YELLOW_STAR);
        Item lensBlue = Sky.lens(SccTier.BLUE_GIANT);
        Item lensNeutron = Sky.lens(SccTier.NEUTRON_STAR);
        Item lensSingularity = Sky.lens(SccTier.SINGULARITY);
        list.add(
            recipe(
                "lens_red_dwarf",
                ForgeIngredient.item("scc:lens_basic", lensBasic),
                1,
                matter(ForgeMaterials.RED_DWARF_EMBER),
                2,
                new ItemStack(lensRed, 1),
                20000L,
                SccTier.RED_DWARF,
                ForgeRecipe.Event.NORMAL));
        list.add(
            recipe(
                "lens_yellow_star",
                ForgeIngredient.item("scc:lens_red_dwarf", lensRed),
                1,
                matter(ForgeMaterials.SUN_CORE),
                1,
                new ItemStack(lensYellow, 1),
                80000L,
                SccTier.YELLOW_STAR,
                ForgeRecipe.Event.NORMAL));
        list.add(
            recipe(
                "lens_blue_giant",
                ForgeIngredient.item("scc:lens_yellow_star", lensYellow),
                1,
                matter(ForgeMaterials.BLUE_PLASMA),
                1,
                new ItemStack(lensBlue, 1),
                320000L,
                SccTier.BLUE_GIANT,
                ForgeRecipe.Event.NORMAL));
        list.add(
            recipe(
                "lens_neutron_star",
                ForgeIngredient.item("scc:lens_blue_giant", lensBlue),
                1,
                matter(ForgeMaterials.NEUTRONIUM),
                2,
                new ItemStack(lensNeutron, 1),
                1280000L,
                SccTier.NEUTRON_STAR,
                ForgeRecipe.Event.SUPERNOVA));
        list.add(
            recipe(
                "lens_singularity",
                ForgeIngredient.item("scc:lens_neutron_star", lensNeutron),
                1,
                matter(ForgeMaterials.DARK_MATTER),
                4,
                new ItemStack(lensSingularity, 1),
                5120000L,
                SccTier.SINGULARITY,
                ForgeRecipe.Event.COLLAPSE));

        Item skyHarvester = skyBlockItem(Sky.SKY_HARVESTER);
        Item bigSkyHarvester = skyBlockItem(Sky.BIG_SKY_HARVESTER);
        Item hugeSkyHarvester = skyBlockItem(Sky.HUGE_SKY_HARVESTER);
        list.add(
            recipe(
                "big_sky_harvester",
                ForgeIngredient.item("scc:sky_harvester", skyHarvester),
                1,
                matter(ForgeMaterials.RED_DWARF_EMBER),
                8,
                new ItemStack(bigSkyHarvester, 1),
                60000L,
                SccTier.RED_DWARF,
                ForgeRecipe.Event.NORMAL));
        list.add(
            recipe(
                "huge_sky_harvester",
                ForgeIngredient.item("scc:big_sky_harvester", bigSkyHarvester),
                1,
                matter(ForgeMaterials.BLUE_PLASMA),
                8,
                new ItemStack(hugeSkyHarvester, 1),
                400000L,
                SccTier.BLUE_GIANT,
                ForgeRecipe.Event.NORMAL));

        Item quarryBasic = skyBlockItem(Sky.STAR_QUARRIES[SccTier.BASIC.ordinal()]);
        Item quarryRed = skyBlockItem(Sky.STAR_QUARRIES[SccTier.RED_DWARF.ordinal()]);
        Item quarryYellow = skyBlockItem(Sky.STAR_QUARRIES[SccTier.YELLOW_STAR.ordinal()]);
        Item quarryBlue = skyBlockItem(Sky.STAR_QUARRIES[SccTier.BLUE_GIANT.ordinal()]);
        Item quarryNeutron = skyBlockItem(Sky.STAR_QUARRIES[SccTier.NEUTRON_STAR.ordinal()]);
        Item quarrySingularity = skyBlockItem(Sky.STAR_QUARRIES[SccTier.SINGULARITY.ordinal()]);
        list.add(
            recipe(
                "star_quarry_red_dwarf",
                ForgeIngredient.item("scc:star_quarry", quarryBasic),
                1,
                matter(ForgeMaterials.RED_DWARF_EMBER),
                2,
                new ItemStack(quarryRed, 1),
                20000L,
                SccTier.RED_DWARF,
                ForgeRecipe.Event.NORMAL));
        list.add(
            recipe(
                "star_quarry_yellow_star",
                ForgeIngredient.item("scc:star_quarry_red_dwarf", quarryRed),
                1,
                matter(ForgeMaterials.SUN_CORE),
                3,
                new ItemStack(quarryYellow, 1),
                80000L,
                SccTier.YELLOW_STAR,
                ForgeRecipe.Event.NORMAL));
        list.add(
            recipe(
                "star_quarry_blue_giant",
                ForgeIngredient.item("scc:star_quarry_yellow_star", quarryYellow),
                1,
                matter(ForgeMaterials.BLUE_PLASMA),
                4,
                new ItemStack(quarryBlue, 1),
                320000L,
                SccTier.BLUE_GIANT,
                ForgeRecipe.Event.NORMAL));
        list.add(
            recipe(
                "star_quarry_neutron_star",
                ForgeIngredient.item("scc:star_quarry_blue_giant", quarryBlue),
                1,
                matter(ForgeMaterials.NEUTRONIUM),
                4,
                new ItemStack(quarryNeutron, 1),
                1280000L,
                SccTier.NEUTRON_STAR,
                ForgeRecipe.Event.SUPERNOVA));
        list.add(
            recipe(
                "star_quarry_singularity",
                ForgeIngredient.item("scc:star_quarry_neutron_star", quarryNeutron),
                1,
                matter(ForgeMaterials.DARK_MATTER),
                6,
                new ItemStack(quarrySingularity, 1),
                5120000L,
                SccTier.SINGULARITY,
                ForgeRecipe.Event.COLLAPSE));

        appendDistributorForging(list);
        appendCrafterForging(list);
        appendMachineTierForging(list);
        return list;
    }

    private static void appendMachineTierForging(List<ForgeRecipe> list) {
        SccTier[] targets = { SccTier.RED_DWARF, SccTier.YELLOW_STAR, SccTier.BLUE_GIANT, SccTier.NEUTRON_STAR,
            SccTier.SINGULARITY };
        Item[] matters = { ForgeMaterials.RED_DWARF_EMBER, ForgeMaterials.SUN_CORE, ForgeMaterials.BLUE_PLASMA,
            ForgeMaterials.NEUTRONIUM, ForgeMaterials.DARK_MATTER };
        int[] matterCounts = { 2, 2, 2, 2, 4 };
        long[] energies = { 20000L, 80000L, 320000L, 1280000L, 5120000L };
        ForgeRecipe.Event[] events = { ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL,
            ForgeRecipe.Event.SUPERNOVA, ForgeRecipe.Event.COLLAPSE };
        String[] families = { "breaking_calculator", "processing_calculator", "transfer_calculator", "item_storage",
            "fluid_storage", "energy_storage", "growth_calculator" };
        for (String family : families) {
            SccTier previous = SccTier.BASIC;
            for (int i = 0; i < targets.length; i++) {
                SccTier target = targets[i];
                Item input = machineItem(family, previous);
                Item output = machineItem(family, target);
                String inputName = previous == SccTier.BASIC ? family : family + "_" + previous.id();
                list.add(
                    recipe(
                        family + "_" + target.id(),
                        our(inputName, input),
                        1,
                        matter(matters[i]),
                        matterCounts[i],
                        new ItemStack(output, 1),
                        energies[i],
                        target,
                        events[i]));
                previous = target;
            }
        }
    }

    private static Item machineItem(String family, SccTier tier) {
        String key = family + ":" + tier.id();
        Item item = null;
        try {
            if ("breaking_calculator".equals(family)) {
                item = io.github.miguelsilvaporto.sccport.breaking.BreakingBlocks.item(tier);
            } else if ("processing_calculator".equals(family)) {
                Block block = BlockProcessingCalculator.forTier(tier);
                item = block == null ? null : Item.getItemFromBlock(block);
            } else if ("transfer_calculator".equals(family)) {
                Block block = BlockTransferCalculator.forTier(tier);
                item = block == null ? null : Item.getItemFromBlock(block);
            } else if ("growth_calculator".equals(family)) {
                Block block = io.github.miguelsilvaporto.sccport.growth.BlockGrowthCalculator.forTier(tier);
                item = block == null ? null : Item.getItemFromBlock(block);
            } else {
                VaultKind kind = "item_storage".equals(family) ? VaultKind.ITEM
                    : "fluid_storage".equals(family) ? VaultKind.FLUID : VaultKind.ENERGY;
                Block block = VaultStorage.block(kind, StorageTier.values()[tier.ordinal()]);
                item = block == null ? null : Item.getItemFromBlock(block);
            }
        } catch (Throwable ignored) {
            item = null;
        }
        if (item != null) {
            return item;
        }
        Item fallback = FALLBACK_CRAFTERS.get(key);
        if (fallback == null) {
            fallback = new Item();
            FALLBACK_CRAFTERS.put(key, fallback);
        }
        return fallback;
    }

    private static void appendDistributorForging(List<ForgeRecipe> list) {
        SccTier[] targets = { SccTier.RED_DWARF, SccTier.YELLOW_STAR, SccTier.BLUE_GIANT, SccTier.NEUTRON_STAR,
            SccTier.SINGULARITY };
        SccTier[] inputs = { SccTier.BASIC, SccTier.RED_DWARF, SccTier.YELLOW_STAR, SccTier.BLUE_GIANT,
            SccTier.NEUTRON_STAR };
        Item[] matters = { ForgeMaterials.RED_DWARF_EMBER, ForgeMaterials.SUN_CORE, ForgeMaterials.BLUE_PLASMA,
            ForgeMaterials.NEUTRONIUM, ForgeMaterials.DARK_MATTER };
        int[] matterCounts = { 2, 2, 2, 2, 4 };
        long[] energies = { 20000L, 80000L, 320000L, 1280000L, 5120000L };
        ForgeRecipe.Event[] events = { ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL,
            ForgeRecipe.Event.SUPERNOVA, ForgeRecipe.Event.COLLAPSE };
        for (int i = 0; i < targets.length; i++) {
            String inputName = "stellar_distributor" + (inputs[i] == SccTier.BASIC ? "" : "_" + inputs[i].id());
            Item input = DistributorBlocks.item(inputs[i]);
            Item output = DistributorBlocks.item(targets[i]);
            list.add(
                recipe(
                    "stellar_distributor_" + targets[i].id(),
                    our(inputName, input),
                    1,
                    matter(matters[i]),
                    matterCounts[i],
                    new ItemStack(output, 1),
                    energies[i],
                    targets[i],
                    events[i]));
        }
    }

    private static void appendCrafterForging(List<ForgeRecipe> list) {
        SccTier[] targets = { SccTier.RED_DWARF, SccTier.YELLOW_STAR, SccTier.BLUE_GIANT, SccTier.NEUTRON_STAR,
            SccTier.SINGULARITY };
        Item[] matters = { ForgeMaterials.RED_DWARF_EMBER, ForgeMaterials.SUN_CORE, ForgeMaterials.BLUE_PLASMA,
            ForgeMaterials.NEUTRONIUM, ForgeMaterials.DARK_MATTER };
        int[] calcMatter = { 2, 2, 2, 2, 4 };
        long[] calcEnergy = { 20000L, 80000L, 320000L, 1280000L, 5120000L };
        ForgeRecipe.Event[] calcEvents = { ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL,
            ForgeRecipe.Event.SUPERNOVA, ForgeRecipe.Event.COLLAPSE };
        // Single crafters: Basic -> Red Dwarf -> ... -> Singularity.
        SccTier previous = SccTier.BASIC;
        for (int i = 0; i < targets.length; i++) {
            SccTier target = targets[i];
            Item input = crafterItem("calculation", previous);
            Item output = crafterItem("calculation", target);
            list.add(
                recipe(
                    "calculation_crafter_" + target.id(),
                    our(
                        previous == SccTier.BASIC ? "calculation_crafter" : "calculation_crafter_" + previous.id(),
                        input),
                    1,
                    matter(matters[i]),
                    calcMatter[i],
                    new ItemStack(output, 1),
                    calcEnergy[i],
                    target,
                    calcEvents[i]));
            previous = target;
        }

        // Big crafters: base from the Basic Calculation Crafter + 8 Sun Cores, then the ladder.
        list.add(
            recipe(
                "big_calculation_crafter",
                our("calculation_crafter", crafterItem("calculation", SccTier.BASIC)),
                1,
                matter(ForgeMaterials.SUN_CORE),
                8,
                new ItemStack(crafterItem("big", SccTier.BASIC), 1),
                100000L,
                SccTier.YELLOW_STAR,
                ForgeRecipe.Event.NORMAL));
        appendBigHuge(
            list,
            "big",
            SccTier.BASIC,
            new int[] { 18, 18, 18, 18, 36 },
            new long[] { 180000L, 720000L, 2880000L, 11520000L, 46080000L },
            targets,
            matters);

        // Huge crafters: base from the Basic Big Calculation Crafter + 8 Blue Plasma, then the ladder.
        list.add(
            recipe(
                "huge_calculation_crafter",
                our("big_calculation_crafter", crafterItem("big", SccTier.BASIC)),
                1,
                matter(ForgeMaterials.BLUE_PLASMA),
                8,
                new ItemStack(crafterItem("huge", SccTier.BASIC), 1),
                400000L,
                SccTier.BLUE_GIANT,
                ForgeRecipe.Event.NORMAL));
        appendBigHuge(
            list,
            "huge",
            SccTier.BASIC,
            new int[] { 50, 50, 50, 50, 64 },
            new long[] { 500000L, 2000000L, 8000000L, 32000000L, 128000000L },
            targets,
            matters);

        // Stellar Cradle tiers.
        list.add(
            recipe(
                "big_stellar_cradle",
                our("stellar_cradle", Cradle.blockItem(Cradle.STELLAR_CRADLE)),
                1,
                our("neutronium", ForgeMaterials.NEUTRONIUM),
                8,
                new ItemStack(Cradle.blockItem(Cradle.BIG_STELLAR_CRADLE), 1),
                2000000L,
                SccTier.NEUTRON_STAR,
                ForgeRecipe.Event.NORMAL));
        list.add(
            recipe(
                "huge_stellar_cradle",
                our("big_stellar_cradle", Cradle.blockItem(Cradle.BIG_STELLAR_CRADLE)),
                1,
                our("dark_matter", ForgeMaterials.DARK_MATTER),
                4,
                new ItemStack(Cradle.blockItem(Cradle.HUGE_STELLAR_CRADLE), 1),
                8000000L,
                SccTier.SINGULARITY,
                ForgeRecipe.Event.NORMAL));
    }

    private static void appendBigHuge(List<ForgeRecipe> list, String family, SccTier baseTier, int[] matterCounts,
        long[] energies, SccTier[] targets, Item[] matters) {
        SccTier previous = baseTier;
        for (int i = 0; i < targets.length; i++) {
            SccTier target = targets[i];
            String id = (family.equals("big") ? "big_calculation_crafter_" : "huge_calculation_crafter_") + target.id();
            list.add(
                recipe(
                    id,
                    our(
                        (family.equals("big") ? "big_calculation_crafter" : "huge_calculation_crafter")
                            + (previous == SccTier.BASIC ? "" : "_" + previous.id()),
                        crafterItem(family, previous)),
                    1,
                    matter(matters[i]),
                    matterCounts[i],
                    new ItemStack(crafterItem(family, target), 1),
                    energies[i],
                    target,
                    ForgeRecipe.Event.NORMAL));
            previous = target;
        }
    }

    /** Resolves the registered block item, falling back to a stable test item before registration. */
    private static Item crafterItem(String family, SccTier tier) {
        String key = family + ":" + tier.id();
        String name = family.equals("calculation") ? CrafterNames.calculation(tier)
            : family.equals("big") ? CrafterNames.big(tier) : CrafterNames.huge(tier);
        Block block = null;
        try {
            if (family.equals("calculation")) {
                block = CrafterBlocks.CALCULATION.get(tier);
            } else if (family.equals("big")) {
                block = CrafterBlocks.BIG.get(tier);
            } else {
                block = CrafterBlocks.HUGE.get(tier);
            }
        } catch (Throwable ignored) {
            block = null;
        }
        Item item = block == null ? null : Item.getItemFromBlock(block);
        if (item != null) {
            return item;
        }
        Item fallback = FALLBACK_CRAFTERS.get(key);
        if (fallback == null) {
            fallback = new Item();
            FALLBACK_CRAFTERS.put(key, fallback);
        }
        return fallback;
    }

    private static void addModule(List<ForgeRecipe> list, StellarModule module, ForgeIngredient input, Item matterItem,
        long energy, SccTier tier) {
        Item outputItem = GearModules.item(module);
        if (outputItem == null) {
            outputItem = new StellarModuleItem(module);
        }
        list.add(
            recipe(
                "stellar_module_" + module.id,
                input,
                1,
                matter(matterItem),
                2,
                new ItemStack(outputItem, 1),
                energy,
                tier,
                ForgeRecipe.Event.NORMAL));
    }

    private static ForgeRecipe step(String id, Item output, ForgeIngredient input, Item matter, int matterCount,
        long energy, SccTier tier, ForgeRecipe.Event event) {
        return recipe(id, input, 1, matter(matter), matterCount, new ItemStack(output, 1), energy, tier, event);
    }

    private static ForgeIngredient matter(Item item) {
        String id = item == ForgeMaterials.RED_DWARF_EMBER ? "red_dwarf_ember"
            : item == ForgeMaterials.SUN_CORE ? "sun_core"
                : item == ForgeMaterials.BLUE_PLASMA ? "blue_plasma"
                    : item == ForgeMaterials.NEUTRONIUM ? "neutronium" : "dark_matter";
        return ForgeIngredient.item("scc:" + id, item);
    }

    private static ForgeRecipe recipe(String id, ForgeIngredient input, int inputCount, ForgeIngredient matter,
        int matterCount, ItemStack result, long energy, SccTier tier, ForgeRecipe.Event event) {
        return new ForgeRecipe(id, input, inputCount, matter, matterCount, result, energy, tier, event);
    }

    private static ForgeIngredient our(String id, Item item) {
        return ForgeIngredient.item("scc:" + id, item);
    }

    private static ForgeIngredient vanilla(String id, Item item) {
        return ForgeIngredient.vanilla("minecraft:" + id, item);
    }

    private static ForgeIngredient compat(String label, String oreName, Item fallback, String... registryNames) {
        return ForgeIngredient.compat(label, oreName, fallback, registryNames);
    }

    private static Item blockItem(Block block) {
        return block == null ? null : Item.getItemFromBlock(block);
    }

    /** The registered ItemBlock in game, or a stable wrapper when unit tests skip Sky.init. */
    private static Item skyBlockItem(Block block) {
        return Sky.blockItem(block);
    }

    private static ForgeIngredient netheriteIngot() {
        return ForgeIngredient.compat(
            "minecraft:netherite_ingot",
            "ingotNetherite",
            Items.diamond,
            "minecraft:netherite_ingot",
            "etfuturum:netherite_ingot");
    }

    private static ForgeIngredient netheriteScrap() {
        return ForgeIngredient.compat(
            "minecraft:netherite_scrap",
            "scrapDebris",
            Items.quartz,
            "minecraft:netherite_scrap",
            "etfuturum:netherite_scrap");
    }

    private static ForgeIngredient amethystShard() {
        return ForgeIngredient.compat(
            "minecraft:amethyst_shard",
            "gemAmethyst",
            Items.quartz,
            "minecraft:amethyst_shard",
            "etfuturum:amethyst_shard");
    }

    private static ForgeIngredient lightningRod() {
        return ForgeIngredient.compat(
            "minecraft:lightning_rod",
            "ingotCopper",
            Items.gold_ingot,
            "minecraft:lightning_rod",
            "etfuturum:lightning_rod");
    }

    private static ForgeIngredient amethystBlock() {
        return ForgeIngredient.compat(
            "minecraft:amethyst_block",
            "blockAmethyst",
            blockItem(Blocks.quartz_block),
            "minecraft:amethyst_block",
            "etfuturum:amethyst_block");
    }

    private static ForgeIngredient lodestone() {
        return ForgeIngredient.compat(
            "minecraft:lodestone",
            null,
            blockItem(Blocks.iron_block),
            "minecraft:lodestone",
            "etfuturum:lodestone");
    }

    private static ForgeIngredient copperBlock() {
        return ForgeIngredient.compat(
            "minecraft:copper_block",
            "blockCopper",
            blockItem(Blocks.iron_block),
            "minecraft:copper_block",
            "etfuturum:copper_block");
    }

    private static ForgeIngredient dragonBreath() {
        return ForgeIngredient.compat(
            "minecraft:dragon_breath",
            null,
            Items.ghast_tear,
            "minecraft:dragon_breath",
            "etfuturum:dragon_breath");
    }

    private static ForgeIngredient echoShard() {
        return ForgeIngredient
            .compat("minecraft:echo_shard", null, Items.nether_star, "minecraft:echo_shard", "etfuturum:echo_shard");
    }

    private static ForgeIngredient blastFurnace() {
        return ForgeIngredient.compat(
            "minecraft:blast_furnace",
            null,
            blockItem(Blocks.furnace),
            "minecraft:blast_furnace",
            "etfuturum:blast_furnace");
    }

    private static ForgeIngredient smoothStone() {
        return ForgeIngredient
            .compat("minecraft:smooth_stone", null, blockItem(Blocks.stone), "minecraft:smooth_stone");
    }

    private static ForgeIngredient rawIron() {
        return ForgeIngredient
            .compat("minecraft:raw_iron", "oreIron", blockItem(Blocks.iron_ore), "minecraft:raw_iron");
    }

    private static ForgeIngredient rawGold() {
        return ForgeIngredient
            .compat("minecraft:raw_gold", "oreGold", blockItem(Blocks.gold_ore), "minecraft:raw_gold");
    }

    private static ForgeIngredient destructor() {
        return ForgeIngredient.compat("scc:destructor", null, blockItem(Blocks.piston), "scc:destructor");
    }

    private static ForgeIngredient netheriteTool(String kind, Item fallback) {
        return ForgeIngredient.compat(
            "minecraft:netherite_" + kind,
            null,
            fallback,
            "etfuturum:netherite_" + kind,
            "minecraft:netherite_" + kind);
    }

    // ------------------------------------------------------------------ crafting table

    public static List<ForgeCrafting.Definition> crafting(GameItems items) {
        if (items == null) {
            throw new IllegalArgumentException("items");
        }
        Item cable = items.cable != null ? items.cable : new Item();
        Item starForge = items.starForge != null ? items.starForge : new Item();
        Item frame = items.starForgeFrame != null ? items.starForgeFrame : new Item();
        Item pylon = items.focusPylon != null ? items.focusPylon : new Item();
        Item anvil = items.starAnvil != null ? items.starAnvil : new Item();
        Item drill = items.drill != null ? items.drill : new Item();
        Item blade = items.blade != null ? items.blade : new Item();
        Item bow = items.bow != null ? items.bow : new Item();
        Item exoHelmet = items.exoHelmet != null ? items.exoHelmet : new Item();
        Item exoChest = items.exoChest != null ? items.exoChest : new Item();
        Item exoLegs = items.exoLegs != null ? items.exoLegs : new Item();
        Item exoBoots = items.exoBoots != null ? items.exoBoots : new Item();
        Item lensBasic = items.lensBasic != null ? items.lensBasic : new Item();
        Item skyHarvester = items.skyHarvester != null ? items.skyHarvester : new Item();
        Item harvesterMast = items.harvesterMast != null ? items.harvesterMast : new Item();
        Item harvesterMirror = items.harvesterMirror != null ? items.harvesterMirror : new Item();
        Item quarryBasic = items.quarryBasic != null ? items.quarryBasic : new Item();
        Item cardVoid = items.cardVoid != null ? items.cardVoid : new Item();
        Item cardSilk = items.cardSilk != null ? items.cardSilk : new Item();
        Item cardFortune = items.cardFortune != null ? items.cardFortune : new Item();
        Item cardOres = items.cardOres != null ? items.cardOres : new Item();
        Item cardFluids = items.cardFluids != null ? items.cardFluids : new Item();
        Item cardFill = items.cardFill != null ? items.cardFill : new Item();
        Item cardOrbital = items.cardOrbital != null ? items.cardOrbital : new Item();
        Item cardFilter = items.cardFilter != null ? items.cardFilter : new Item();
        Item starChart = items.starChart != null ? items.starChart : new Item();
        Item surveyTool = items.surveyTool != null ? items.surveyTool : new Item();
        Item starShield = items.starShield != null ? items.starShield : new Item();
        Item stellarCradle = items.stellarCradle != null ? items.stellarCradle : new Item();
        Item confinementCoil = items.confinementCoil != null ? items.confinementCoil : new Item();
        Item cradleDeck = items.cradleDeck != null ? items.cradleDeck : new Item();
        Item cradleObelisk = items.cradleObelisk != null ? items.cradleObelisk : new Item();
        Item miniSun = items.miniSun != null ? items.miniSun : new Item();

        List<ForgeCrafting.Definition> list = new ArrayList<ForgeCrafting.Definition>();

        Map<Character, ForgeIngredient> forgeKey = new LinkedHashMap<Character, ForgeIngredient>();
        forgeKey.put('O', vanillaBlock("obsidian", Blocks.obsidian));
        forgeKey.put('S', vanilla("nether_star", Items.nether_star));
        forgeKey.put('D', vanilla("diamond", Items.diamond));
        forgeKey.put('B', blastFurnace());
        forgeKey.put('C', ForgeIngredient.item("scc:cable", cable));
        list.add(
            ForgeCrafting
                .shaped("star_forge", new ItemStack(starForge, 1), Arrays.asList("OSO", "DBD", "OCO"), forgeKey));

        Map<Character, ForgeIngredient> frameKey = new LinkedHashMap<Character, ForgeIngredient>();
        frameKey.put('I', vanilla("iron_ingot", Items.iron_ingot));
        frameKey.put('S', smoothStone());
        list.add(
            ForgeCrafting
                .shaped("star_forge_frame", new ItemStack(frame, 4), Arrays.asList("ISI", "S S", "ISI"), frameKey));

        Map<Character, ForgeIngredient> pylonKey = new LinkedHashMap<Character, ForgeIngredient>();
        pylonKey.put('A', amethystShard());
        pylonKey.put('G', vanillaBlock("glass", Blocks.glass));
        pylonKey.put('R', lightningRod());
        pylonKey.put('I', vanillaBlock("iron_block", Blocks.iron_block));
        list.add(
            ForgeCrafting.shaped("focus_pylon", new ItemStack(pylon, 1), Arrays.asList(" A ", "GRG", " I "), pylonKey));

        Map<Character, ForgeIngredient> cradleKey = new LinkedHashMap<Character, ForgeIngredient>();
        cradleKey.put('G', vanillaBlock("gold_block", Blocks.gold_block));
        cradleKey.put('A', amethystBlock());
        cradleKey.put('D', vanilla("diamond", Items.diamond));
        cradleKey.put('L', lodestone());
        cradleKey.put('O', vanillaBlock("obsidian", Blocks.obsidian));
        cradleKey.put('C', ForgeIngredient.item("scc:cable", cable));
        list.add(
            ForgeCrafting.shaped(
                "stellar_cradle",
                new ItemStack(stellarCradle, 1),
                Arrays.asList("GAG", "DLD", "OCO"),
                cradleKey));

        Map<Character, ForgeIngredient> coilKey = new LinkedHashMap<Character, ForgeIngredient>();
        coilKey.put('I', vanilla("iron_ingot", Items.iron_ingot));
        coilKey.put('L', lightningRod());
        coilKey.put('C', copperBlock());
        coilKey.put('R', vanillaBlock("redstone_block", Blocks.redstone_block));
        coilKey.put('G', vanilla("gold_ingot", Items.gold_ingot));
        list.add(
            ForgeCrafting.shaped(
                "confinement_coil",
                new ItemStack(confinementCoil, 1),
                Arrays.asList("ILI", "CRC", "IGI"),
                coilKey));

        Map<Character, ForgeIngredient> deckKey = new LinkedHashMap<Character, ForgeIngredient>();
        deckKey.put('G', vanilla("gold_ingot", Items.gold_ingot));
        deckKey.put('F', our("star_forge_frame", frame));
        deckKey.put('Q', vanillaBlock("quartz_block", Blocks.quartz_block));
        list.add(
            ForgeCrafting
                .shaped("cradle_deck", new ItemStack(cradleDeck, 2), Arrays.asList("GFG", "FQF", "GFG"), deckKey));

        Map<Character, ForgeIngredient> obeliskKey = new LinkedHashMap<Character, ForgeIngredient>();
        obeliskKey.put('A', amethystShard());
        obeliskKey.put('C', our("confinement_coil", confinementCoil));
        obeliskKey.put('F', our("star_forge_frame", frame));
        list.add(
            ForgeCrafting
                .shaped("cradle_obelisk", new ItemStack(cradleObelisk, 2), Arrays.asList("A", "C", "F"), obeliskKey));

        Map<Character, ForgeIngredient> sunKey = new LinkedHashMap<Character, ForgeIngredient>();
        sunKey.put('G', vanilla("gold_ingot", Items.gold_ingot));
        sunKey.put('L', vanillaBlock("glowstone", Blocks.glowstone));
        sunKey.put('C', our("sun_core", ForgeMaterials.SUN_CORE));
        list.add(
            ForgeCrafting.shaped("mini_sun", new ItemStack(miniSun, 1), Arrays.asList("GLG", "LCL", "GLG"), sunKey));

        Map<Character, ForgeIngredient> anvilKey = new LinkedHashMap<Character, ForgeIngredient>();
        anvilKey.put('S', our("stellar_steel_ingot", ForgeMaterials.STELLAR_STEEL_INGOT));
        anvilKey.put('A', vanillaBlock("anvil", Blocks.anvil));
        anvilKey.put('O', vanillaBlock("obsidian", Blocks.obsidian));
        list.add(
            ForgeCrafting.shaped("star_anvil", new ItemStack(anvil, 1), Arrays.asList("SSS", " A ", "OOO"), anvilKey));

        Map<Character, ForgeIngredient> protoKey = new LinkedHashMap<Character, ForgeIngredient>();
        protoKey.put('G', vanillaBlock("glass", Blocks.glass));
        protoKey.put('I', vanilla("gold_ingot", Items.gold_ingot));
        protoKey.put('A', amethystShard());
        protoKey.put('R', vanillaBlock("redstone_block", Blocks.redstone_block));
        list.add(
            ForgeCrafting.shaped(
                "protostar_shell",
                new ItemStack(ForgeMaterials.PROTOSTAR_SHELL, 1),
                Arrays.asList("GIG", "ARA", "GIG"),
                protoKey));

        Map<Character, ForgeIngredient> overclockKey = new LinkedHashMap<Character, ForgeIngredient>();
        overclockKey.put('S', our("sun_core", ForgeMaterials.SUN_CORE));
        overclockKey.put('R', vanilla("redstone", Items.redstone));
        overclockKey.put('P', our("focus_pylon", pylon));
        list.add(
            ForgeCrafting.shaped(
                "forge_overclock",
                new ItemStack(ForgeMaterials.FORGE_OVERCLOCK, 1),
                Arrays.asList("SRS", "RPR", "SRS"),
                overclockKey));

        Map<Character, ForgeIngredient> regulatorKey = new LinkedHashMap<Character, ForgeIngredient>();
        regulatorKey.put('B', our("blue_plasma", ForgeMaterials.BLUE_PLASMA));
        regulatorKey.put('Q', vanilla("quartz", Items.quartz));
        regulatorKey.put('P', our("focus_pylon", pylon));
        list.add(
            ForgeCrafting.shaped(
                "forge_regulator",
                new ItemStack(ForgeMaterials.FORGE_REGULATOR, 1),
                Arrays.asList("BQB", "QPQ", "BQB"),
                regulatorKey));

        List<ForgeIngredient> shards = new ArrayList<ForgeIngredient>();
        for (int i = 0; i < 9; i++) {
            shards.add(our("star_shard", ForgeMaterials.STAR_SHARD));
        }
        list.add(
            ForgeCrafting.shapeless(
                "red_dwarf_ember_from_star_shards",
                new ItemStack(ForgeMaterials.RED_DWARF_EMBER, 1),
                shards));

        List<ForgeIngredient> solar = new ArrayList<ForgeIngredient>();
        for (int i = 0; i < 4; i++) {
            solar.add(our("sun_core", ForgeMaterials.SUN_CORE));
        }
        for (int i = 0; i < 3; i++) {
            solar.add(vanilla("blaze_powder", Items.blaze_powder));
        }
        solar.add(vanilla("blaze_rod", Items.blaze_rod));
        list.add(ForgeCrafting.shapeless("solar_prism", new ItemStack(ForgeMaterials.SOLAR_PRISM, 1), solar));

        List<ForgeIngredient> plasma = new ArrayList<ForgeIngredient>();
        for (int i = 0; i < 8; i++) {
            plasma.add(our("blue_plasma", ForgeMaterials.BLUE_PLASMA));
        }
        plasma.add(dragonBreath());
        list.add(ForgeCrafting.shapeless("plasma_prism", new ItemStack(ForgeMaterials.PLASMA_PRISM, 1), plasma));

        List<ForgeIngredient> pulsar = new ArrayList<ForgeIngredient>();
        for (int i = 0; i < 8; i++) {
            pulsar.add(our("neutronium", ForgeMaterials.NEUTRONIUM));
        }
        pulsar.add(echoShard());
        list.add(ForgeCrafting.shapeless("pulsar_prism", new ItemStack(ForgeMaterials.PULSAR_PRISM, 1), pulsar));

        List<ForgeIngredient> horizon = new ArrayList<ForgeIngredient>();
        for (int i = 0; i < 8; i++) {
            horizon.add(our("dark_matter", ForgeMaterials.DARK_MATTER));
        }
        horizon.add(our("chronon", ForgeMaterials.CHRONON));
        list.add(ForgeCrafting.shapeless("horizon_prism", new ItemStack(ForgeMaterials.HORIZON_PRISM, 1), horizon));

        Map<Character, ForgeIngredient> omniKey = new LinkedHashMap<Character, ForgeIngredient>();
        omniKey.put('X', netheriteIngot());
        omniKey.put('S', our("stellar_steel_ingot", ForgeMaterials.STELLAR_STEEL_INGOT));
        omniKey.put('N', our("neutronium", ForgeMaterials.NEUTRONIUM));
        omniKey.put('C', our("star_core_neutron_star", ForgeMaterials.STAR_CORE_NEUTRON_STAR));
        list.add(
            ForgeCrafting.shaped(
                "omni_mining_upgrade",
                new ItemStack(TierItems.OMNI_MINING_UPGRADE, 1),
                Arrays.asList("XSX", "NCN", "XSX"),
                omniKey));

        List<ForgeIngredient> drillParts = new ArrayList<ForgeIngredient>();
        drillParts.add(netheriteTool("pickaxe", Items.diamond_pickaxe));
        drillParts.add(netheriteTool("axe", Items.diamond_axe));
        drillParts.add(netheriteTool("shovel", Items.diamond_shovel));
        drillParts.add(our("stellar_steel_ingot", ForgeMaterials.STELLAR_STEEL_INGOT));
        drillParts.add(our("stellar_steel_ingot", ForgeMaterials.STELLAR_STEEL_INGOT));
        list.add(ForgeCrafting.shapeless("stellar_drill", new ItemStack(drill, 1), drillParts));

        list.add(
            ForgeCrafting.shapeless(
                "stellar_blade",
                new ItemStack(blade, 1),
                Arrays.asList(
                    netheriteTool("sword", Items.diamond_sword),
                    our("stellar_steel_ingot", ForgeMaterials.STELLAR_STEEL_INGOT),
                    our("stellar_steel_ingot", ForgeMaterials.STELLAR_STEEL_INGOT))));

        list.add(
            ForgeCrafting.shapeless(
                "stellar_bow",
                new ItemStack(bow, 1),
                Arrays.asList(
                    vanilla("bow", Items.bow),
                    netheriteIngot(),
                    our("stellar_steel_ingot", ForgeMaterials.STELLAR_STEEL_INGOT),
                    our("stellar_steel_ingot", ForgeMaterials.STELLAR_STEEL_INGOT))));

        addExo(list, "stellar_exo_helmet", new ItemStack(exoHelmet, 1), netheriteTool("helmet", Items.diamond_helmet));
        addExo(
            list,
            "stellar_exo_chestplate",
            new ItemStack(exoChest, 1),
            netheriteTool("chestplate", Items.diamond_chestplate));
        addExo(
            list,
            "stellar_exo_leggings",
            new ItemStack(exoLegs, 1),
            netheriteTool("leggings", Items.diamond_leggings));
        addExo(list, "stellar_exo_boots", new ItemStack(exoBoots, 1), netheriteTool("boots", Items.diamond_boots));

        Map<Character, ForgeIngredient> shieldKey = new LinkedHashMap<Character, ForgeIngredient>();
        shieldKey.put('G', vanilla("gold_ingot", Items.gold_ingot));
        shieldKey.put('S', our("stellar_steel_ingot", ForgeMaterials.STELLAR_STEEL_INGOT));
        shieldKey.put(
            'H',
            ForgeIngredient.compat(
                "minecraft:shield",
                null,
                Items.iron_ingot,
                "minecraft:shield",
                "etfuturum:shield",
                "battlegear2:shield"));
        list.add(
            ForgeCrafting
                .shaped("star_shield", new ItemStack(starShield, 1), Arrays.asList("GSG", "GHG", " S "), shieldKey));

        Map<Character, ForgeIngredient> lensKey = new LinkedHashMap<Character, ForgeIngredient>();
        lensKey.put('A', amethystShard());
        lensKey.put('G', vanillaBlock("glass", Blocks.glass));
        lensKey.put('I', vanilla("gold_ingot", Items.gold_ingot));
        list.add(
            ForgeCrafting
                .shaped("lens_basic", new ItemStack(lensBasic, 1), Arrays.asList("AGA", "GIG", "AGA"), lensKey));

        Map<Character, ForgeIngredient> harvesterKey = new LinkedHashMap<Character, ForgeIngredient>();
        harvesterKey.put('G', vanillaBlock("glass", Blocks.glass));
        harvesterKey.put('D', vanillaBlock("daylight_detector", Blocks.daylight_detector));
        harvesterKey.put('I', vanilla("iron_ingot", Items.iron_ingot));
        harvesterKey.put('C', ForgeIngredient.item("scc:cable", cable));
        list.add(
            ForgeCrafting.shaped(
                "sky_harvester",
                new ItemStack(skyHarvester, 1),
                Arrays.asList("GDG", "ICI", "III"),
                harvesterKey));

        Map<Character, ForgeIngredient> mastKey = new LinkedHashMap<Character, ForgeIngredient>();
        mastKey.put('B', vanillaBlock("iron_bars", Blocks.iron_bars));
        mastKey.put('L', lightningRod());
        list.add(
            ForgeCrafting
                .shaped("harvester_mast", new ItemStack(harvesterMast, 2), Arrays.asList("B", "L", "B"), mastKey));

        Map<Character, ForgeIngredient> mirrorKey = new LinkedHashMap<Character, ForgeIngredient>();
        mirrorKey.put('G', vanillaBlock("glass", Blocks.glass));
        mirrorKey.put('I', vanilla("iron_ingot", Items.iron_ingot));
        mirrorKey.put('E', matter(ForgeMaterials.RED_DWARF_EMBER));
        mirrorKey.put('D', vanillaBlock("daylight_detector", Blocks.daylight_detector));
        list.add(
            ForgeCrafting.shaped(
                "harvester_mirror",
                new ItemStack(harvesterMirror, 4),
                Arrays.asList("GGG", "IEI", "IDI"),
                mirrorKey));

        Map<Character, ForgeIngredient> quarryKey = new LinkedHashMap<Character, ForgeIngredient>();
        quarryKey.put('G', vanilla("gold_ingot", Items.gold_ingot));
        quarryKey.put('L', vanillaBlock("glowstone", Blocks.glowstone));
        quarryKey.put('I', vanilla("iron_ingot", Items.iron_ingot));
        quarryKey.put('D', destructor());
        quarryKey.put('R', vanilla("redstone", Items.redstone));
        quarryKey.put('P', vanilla("iron_pickaxe", Items.iron_pickaxe));
        list.add(
            ForgeCrafting
                .shaped("star_quarry", new ItemStack(quarryBasic, 1), Arrays.asList("GLG", "IDI", "RPR"), quarryKey));

        list.add(
            ForgeCrafting.shapeless(
                "quarry_card_void",
                new ItemStack(cardVoid, 1),
                Arrays.asList(
                    vanilla("paper", Items.paper),
                    vanilla("redstone", Items.redstone),
                    vanilla("ender_pearl", Items.ender_pearl),
                    vanillaBlock("cactus", Blocks.cactus))));
        list.add(
            ForgeCrafting.shapeless(
                "quarry_card_silk",
                new ItemStack(cardSilk, 1),
                Arrays.asList(
                    vanilla("paper", Items.paper),
                    vanilla("redstone", Items.redstone),
                    vanilla("emerald", Items.emerald),
                    vanilla("string", Items.string),
                    vanilla("string", Items.string))));
        list.add(
            ForgeCrafting.shapeless(
                "quarry_card_fortune",
                new ItemStack(cardFortune, 1),
                Arrays.asList(
                    vanilla("paper", Items.paper),
                    vanilla("redstone", Items.redstone),
                    vanilla("diamond", Items.diamond),
                    vanillaBlock("lapis_block", Blocks.lapis_block))));
        list.add(
            ForgeCrafting.shapeless(
                "quarry_card_ores",
                new ItemStack(cardOres, 1),
                Arrays
                    .asList(vanilla("paper", Items.paper), vanilla("redstone", Items.redstone), rawIron(), rawGold())));
        list.add(
            ForgeCrafting.shapeless(
                "quarry_card_fluids",
                new ItemStack(cardFluids, 1),
                Arrays.asList(
                    vanilla("paper", Items.paper),
                    vanilla("redstone", Items.redstone),
                    vanilla("bucket", Items.bucket),
                    vanillaBlock("sponge", Blocks.sponge))));
        list.add(
            ForgeCrafting.shapeless(
                "quarry_card_fill",
                new ItemStack(cardFill, 1),
                Arrays.asList(
                    vanilla("paper", Items.paper),
                    vanilla("redstone", Items.redstone),
                    vanillaBlock("dispenser", Blocks.dispenser),
                    vanillaBlock("cobblestone", Blocks.cobblestone))));
        list.add(
            ForgeCrafting.shapeless(
                "quarry_card_orbital",
                new ItemStack(cardOrbital, 1),
                Arrays.asList(
                    vanilla("paper", Items.paper),
                    vanilla("redstone", Items.redstone),
                    our("neutronium", ForgeMaterials.NEUTRONIUM),
                    our("neutronium", ForgeMaterials.NEUTRONIUM),
                    vanilla("ender_eye", Items.ender_eye),
                    vanillaBlock("diamond_block", Blocks.diamond_block))));
        list.add(
            ForgeCrafting.shapeless(
                "quarry_card_filter",
                new ItemStack(cardFilter, 1),
                Arrays.asList(
                    vanilla("paper", Items.paper),
                    vanilla("redstone", Items.redstone),
                    vanilla("comparator", Items.comparator),
                    vanillaBlock("hopper", Blocks.hopper))));

        Map<Character, ForgeIngredient> chartKey = new LinkedHashMap<Character, ForgeIngredient>();
        chartKey.put('A', amethystShard());
        chartKey.put('G', vanilla("gold_nugget", Items.gold_nugget));
        chartKey.put('M', vanilla("map", Items.map));
        list.add(
            ForgeCrafting
                .shaped("star_chart", new ItemStack(starChart, 1), Arrays.asList(" A ", "GMG", " A "), chartKey));

        Map<Character, ForgeIngredient> surveyKey = new LinkedHashMap<Character, ForgeIngredient>();
        surveyKey
            .put('S', compat("minecraft:spyglass", null, Items.compass, "minecraft:spyglass", "etfuturum:spyglass"));
        surveyKey.put('I', vanilla("iron_ingot", Items.iron_ingot));
        surveyKey.put('C', vanilla("compass", Items.compass));
        surveyKey.put('R', vanilla("redstone", Items.redstone));
        list.add(
            ForgeCrafting.shaped(
                "quarry_survey_tool",
                new ItemStack(surveyTool, 1),
                Arrays.asList(" S ", "ICI", " R "),
                surveyKey));

        return Collections.unmodifiableList(list);
    }

    private static void addExo(List<ForgeCrafting.Definition> list, String id, ItemStack output,
        ForgeIngredient armor) {
        list.add(
            ForgeCrafting.shapeless(
                id,
                output,
                Arrays.asList(
                    armor,
                    our("stellar_steel_ingot", ForgeMaterials.STELLAR_STEEL_INGOT),
                    our("stellar_steel_ingot", ForgeMaterials.STELLAR_STEEL_INGOT))));
    }

    private static ForgeIngredient vanillaBlock(String id, Block block) {
        return ForgeIngredient.vanillaBlock("minecraft:" + id, block);
    }
}
