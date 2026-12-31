/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Read-only recipe page data for the optional NEI integration. The pages are built from the
 * same tables the machines and recipes use (ForgeRecipes, AnvilLogic, GearModules, SkyObject)
 * and are never added to the CraftingManager or the port's recipe cache. Adapted from Super
 * Cool Calculator 1.7.3 (MIT, XxRonaldxX), compat/jei/StarForgingCategory.java,
 * compat/jei/StarAnvilCategory.java and compat/emi/StarForgingEmi.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.nei;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.cradle.Cradle;
import io.github.miguelsilvaporto.sccport.facade.FacadeBlocks;
import io.github.miguelsilvaporto.sccport.facade.FacadeItem;
import io.github.miguelsilvaporto.sccport.facade.FacadeRecipe;
import io.github.miguelsilvaporto.sccport.forge.ForgeBlocks;
import io.github.miguelsilvaporto.sccport.forge.ForgeCompatibility;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipe;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipes;
import io.github.miguelsilvaporto.sccport.gear.Gear;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.GearModules;
import io.github.miguelsilvaporto.sccport.gear.StellarBladeItem;
import io.github.miguelsilvaporto.sccport.gear.StellarBowItem;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.gear.StellarExoItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;
import io.github.miguelsilvaporto.sccport.gear.StellarModuleItem;
import io.github.miguelsilvaporto.sccport.sky.LensItem;
import io.github.miguelsilvaporto.sccport.sky.Sky;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierItems;
import io.github.miguelsilvaporto.sccport.tools.ItemStellarPocket;
import io.github.miguelsilvaporto.sccport.tools.StellarPocket;
import io.github.miguelsilvaporto.sccport.tools.ToolsItems;

/**
 * Immutable index of the Star Forging, Star Anvil and Sky Harvester pages. Safe for concurrent
 * lookups: all lists are immutable and a lookup only allocates result lists.
 */
public final class NeiRecipePages {

    public static final String HANDLER_STAR_FORGING = "scc_star_forging";
    public static final String HANDLER_STAR_ANVIL = "scc_star_anvil";
    public static final String HANDLER_HARVESTER = "scc_harvester";
    public static final String HANDLER_CRADLE = "scc_cradle";
    public static final String HANDLER_FACADE = "scc_facade";

    private static final String[] FACADE_SAMPLES = { "stone", "planks", "glass", "stonebrick" };

    /** Named items of SccTab that have no obtainable way in this port (see docs/research/nei-pages.md). */
    public static final Set<String> NO_WAY_EXCEPTIONS = Collections
        .unmodifiableSet(new LinkedHashSet<String>(Arrays.asList("star_shard", "starlight")));

    private static final String[] GEAR_NAMES = { "stellar_drill", "stellar_blade", "stellar_bow", "stellar_exo_helmet",
        "stellar_exo_chestplate", "stellar_exo_leggings", "stellar_exo_boots", "star_shield" };
    private static final GearEffect.Kind[] GEAR_KINDS = { GearEffect.Kind.DRILL, GearEffect.Kind.BLADE,
        GearEffect.Kind.BOW, GearEffect.Kind.EXO_HELMET, GearEffect.Kind.EXO_CHEST, GearEffect.Kind.EXO_LEGS,
        GearEffect.Kind.EXO_BOOTS, GearEffect.Kind.SHIELD };
    private static final String[] CORE_NAMES = { "star_core_red_dwarf", "star_core_yellow_star", "star_core_blue_giant",
        "star_core_neutron_star", "star_core_singularity" };
    private static final SccTier[] TIERS = SccTier.values();
    private static final Item[] GEAR_FALLBACK = new Item[GEAR_NAMES.length];
    private static final Item[] MODULE_FALLBACK = new Item[StellarModule.values().length];
    private static final Map<Block, Item> FALLBACK_BLOCKS = new IdentityHashMap<Block, Item>();
    private static Item pocketFallback;
    private static Item facadeFallback;
    private static volatile NeiRecipePages shared;

    private final List<NeiPage> forging;
    private final List<NeiPage> anvil;
    private final List<NeiPage> harvester;
    private final List<NeiPage> cradle;
    private final List<NeiPage> facade;
    private final List<NeiPage> all;
    private final Item facadeItem;
    private final ItemStack catalystForge;
    private final ItemStack catalystAnvil;
    private final ItemStack catalystHarvester;
    private final ItemStack catalystCradle;
    private final ItemStack catalystFacade;

    public NeiRecipePages() {
        facadeItem = resolveFacadeItem();
        forging = Collections.unmodifiableList(buildForging());
        anvil = Collections.unmodifiableList(buildAnvil());
        harvester = Collections.unmodifiableList(buildHarvester());
        cradle = Collections.unmodifiableList(buildCradle());
        facade = Collections.unmodifiableList(buildFacade(facadeItem));
        List<NeiPage> pages = new ArrayList<NeiPage>(
            forging.size() + anvil.size() + harvester.size() + cradle.size() + facade.size());
        pages.addAll(forging);
        pages.addAll(anvil);
        pages.addAll(harvester);
        pages.addAll(cradle);
        pages.addAll(facade);
        all = Collections.unmodifiableList(pages);
        catalystForge = blockStack(ForgeBlocks.STAR_FORGE);
        catalystAnvil = blockStack(ForgeBlocks.STAR_ANVIL);
        catalystHarvester = skyBlockStack();
        catalystCradle = blockStack(Cradle.STELLAR_CRADLE);
        catalystFacade = facadeItem == null ? null : new ItemStack(facadeItem, 1, 0);
    }

    /** Shared index, built once after post-initialisation. */
    public static NeiRecipePages shared() {
        NeiRecipePages value = shared;
        if (value == null) {
            synchronized (NeiRecipePages.class) {
                value = shared;
                if (value == null) {
                    value = new NeiRecipePages();
                    shared = value;
                }
            }
        }
        return value;
    }

    /** Drops the cached shared index after a test changes the recipe tables. */
    public static synchronized void resetShared() {
        shared = null;
    }

    public List<NeiPage> all() {
        return all;
    }

    public List<NeiPage> pages(NeiPage.Kind kind) {
        if (kind == NeiPage.Kind.STAR_FORGING) {
            return forging;
        }
        if (kind == NeiPage.Kind.STAR_ANVIL) {
            return anvil;
        }
        if (kind == NeiPage.Kind.FACADE) {
            return facade;
        }
        if (kind == NeiPage.Kind.CRADLE) {
            return cradle;
        }
        return harvester;
    }

    public List<NeiPage> forging() {
        return forging;
    }

    public List<NeiPage> anvil() {
        return anvil;
    }

    public List<NeiPage> harvester() {
        return harvester;
    }

    public List<NeiPage> cradle() {
        return cradle;
    }

    public List<NeiPage> facade() {
        return facade;
    }

    public String handlerId(NeiPage.Kind kind) {
        if (kind == NeiPage.Kind.STAR_FORGING) {
            return HANDLER_STAR_FORGING;
        }
        if (kind == NeiPage.Kind.STAR_ANVIL) {
            return HANDLER_STAR_ANVIL;
        }
        if (kind == NeiPage.Kind.FACADE) {
            return HANDLER_FACADE;
        }
        if (kind == NeiPage.Kind.CRADLE) {
            return HANDLER_CRADLE;
        }
        return HANDLER_HARVESTER;
    }

    /** Copy of the machine item that opens every page of this kind, or null in headless tests. */
    public ItemStack catalyst(NeiPage.Kind kind) {
        ItemStack value = kind == NeiPage.Kind.STAR_FORGING ? catalystForge
            : kind == NeiPage.Kind.STAR_ANVIL ? catalystAnvil
                : kind == NeiPage.Kind.FACADE ? catalystFacade
                    : kind == NeiPage.Kind.CRADLE ? catalystCradle : catalystHarvester;
        return value == null ? null : value.copy();
    }

    public boolean isCatalyst(NeiPage.Kind kind, ItemStack target) {
        ItemStack value = kind == NeiPage.Kind.STAR_FORGING ? catalystForge
            : kind == NeiPage.Kind.STAR_ANVIL ? catalystAnvil
                : kind == NeiPage.Kind.FACADE ? catalystFacade
                    : kind == NeiPage.Kind.CRADLE ? catalystCradle : catalystHarvester;
        return value != null && target != null && value.getItem() != null && value.getItem() == target.getItem();
    }

    /** Pages that produce the target item, ignoring damage and NBT (every gear/NBT variant). */
    public List<NeiPage> forResult(ItemStack target) {
        if (target == null || target.getItem() == null) {
            return Collections.emptyList();
        }
        List<NeiPage> result = new ArrayList<NeiPage>();
        for (NeiPage page : all) {
            if (page.matchesResult(target)) {
                result.add(page);
            }
        }
        return Collections.unmodifiableList(result);
    }

    public List<NeiPage> forResult(NeiPage.Kind kind, ItemStack target) {
        if (target == null || target.getItem() == null) {
            return Collections.emptyList();
        }
        List<NeiPage> result = new ArrayList<NeiPage>();
        for (NeiPage page : pages(kind)) {
            if (page.matchesResult(target)) {
                result.add(page);
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** Pages where the target is any ingredient, or every page when the target is the catalyst. */
    public List<NeiPage> forUsage(ItemStack target) {
        if (target == null || target.getItem() == null) {
            return Collections.emptyList();
        }
        Set<NeiPage> result = new LinkedHashSet<NeiPage>();
        for (NeiPage.Kind kind : NeiPage.Kind.values()) {
            if (isCatalyst(kind, target)) {
                result.addAll(pages(kind));
            }
            for (NeiPage page : pages(kind)) {
                if (page.matchesIngredient(target)) {
                    result.add(page);
                }
            }
        }
        return Collections.unmodifiableList(new ArrayList<NeiPage>(result));
    }

    public List<NeiPage> forUsage(NeiPage.Kind kind, ItemStack target) {
        if (target == null || target.getItem() == null) {
            return Collections.emptyList();
        }
        Set<NeiPage> result = new LinkedHashSet<NeiPage>();
        if (isCatalyst(kind, target)) {
            result.addAll(pages(kind));
        }
        for (NeiPage page : pages(kind)) {
            if (page.matchesIngredient(target)) {
                result.add(page);
            }
        }
        return Collections.unmodifiableList(new ArrayList<NeiPage>(result));
    }

    /** Result names of all pages, for the SccTab coverage test and diagnostics. */
    public Set<String> resultNames() {
        Set<String> names = new LinkedHashSet<String>();
        for (NeiPage page : all) {
            names.add(page.resultName());
        }
        return Collections.unmodifiableSet(names);
    }

    // ------------------------------------------------------------------ builders

    private static List<NeiPage> buildForging() {
        List<NeiPage> pages = new ArrayList<NeiPage>();
        for (ForgeRecipe recipe : ForgeRecipes.forging()) {
            NeiPage.Slot input = forgeSlot(recipe.input(), recipe.inputCount());
            NeiPage.Slot matter = forgeSlot(recipe.matter(), recipe.matterCount());
            pages.add(
                new NeiPage(
                    NeiPage.Kind.STAR_FORGING,
                    "forge:" + recipe.id(),
                    recipe.id(),
                    Arrays.asList(input, matter),
                    recipe.result(),
                    recipe.energy(),
                    recipe.tier(),
                    recipe.event(),
                    null,
                    null,
                    null,
                    null));
        }
        return pages;
    }

    private static NeiPage.Slot forgeSlot(io.github.miguelsilvaporto.sccport.forge.ForgeIngredient ingredient,
        int count) {
        return new NeiPage.Slot(
            ingredient.label(),
            ingredient.isFixed() ? ingredient.fixedItem() : null,
            ingredient,
            ingredient.displayStacks(count),
            count);
    }

    private static List<NeiPage> buildAnvil() {
        List<NeiPage> pages = new ArrayList<NeiPage>();
        Item[] gear = new Item[GEAR_NAMES.length];
        for (int i = 0; i < gear.length; i++) {
            gear[i] = resolveGear(i);
        }

        // 40 tier steps: gear at tier n + Star Core of tier n+1 -> same gear at tier n+1.
        for (int g = 0; g < gear.length; g++) {
            for (int tier = 0; tier < StellarGear.MAX_TIER; tier++) {
                ItemStack from = new ItemStack(gear[g], 1, tier);
                ItemStack core = new ItemStack(coreItem(tier + 1), 1, 0);
                ItemStack to = new ItemStack(gear[g], 1, tier + 1);
                pages.add(
                    new NeiPage(
                        NeiPage.Kind.STAR_ANVIL,
                        "anvil:" + GEAR_NAMES[g] + ":tier_" + (tier + 1),
                        GEAR_NAMES[g],
                        Arrays.asList(
                            stackSlot("scc:" + GEAR_NAMES[g], from),
                            stackSlot("scc:" + CORE_NAMES[tier], core)),
                        to,
                        0L,
                        TIERS[tier + 1],
                        ForgeRecipe.Event.NORMAL,
                        NeiPage.AnvilAction.TIER,
                        null,
                        null,
                        null));
            }
        }

        // Star Wings: tier 5 chestplate + elytra -> same chestplate with the wings mode bits.
        Item chest = gear[4];
        ItemStack wingFrom = new ItemStack(chest, 1, StellarGear.MAX_TIER);
        ItemStack wingTo = wingFrom.copy();
        StellarGear.setMode(wingTo, StellarGear.mode(wingTo) | StellarGear.MODE_WINGS | StellarGear.MODE_WINGS_ELYTRA);
        Item elytra = ForgeCompatibility.elytra();
        pages.add(
            new NeiPage(
                NeiPage.Kind.STAR_ANVIL,
                "anvil:" + GEAR_NAMES[4] + ":wings",
                GEAR_NAMES[4],
                Arrays.asList(
                    stackSlot("scc:" + GEAR_NAMES[4], wingFrom),
                    stackSlot("minecraft:elytra", new ItemStack(elytra, 1, 0))),
                wingTo,
                0L,
                TIERS[StellarGear.MAX_TIER],
                ForgeRecipe.Event.NORMAL,
                NeiPage.AnvilAction.WINGS,
                null,
                null,
                null));

        // Omni Mining: Stellar Drill + Omni Mining Upgrade -> drill with Omni Mining.
        Item drill = gear[0];
        ItemStack omniFrom = new ItemStack(drill, 1, 0);
        ItemStack omniTo = omniFrom.copy();
        StellarGear.installOmni(omniTo);
        pages.add(
            new NeiPage(
                NeiPage.Kind.STAR_ANVIL,
                "anvil:" + GEAR_NAMES[0] + ":omni",
                GEAR_NAMES[0],
                Arrays.asList(
                    stackSlot("scc:" + GEAR_NAMES[0], omniFrom),
                    stackSlot("scc:omni_mining_upgrade", new ItemStack(TierItems.OMNI_MINING_UPGRADE, 1, 0))),
                omniTo,
                0L,
                TIERS[0],
                ForgeRecipe.Event.NORMAL,
                NeiPage.AnvilAction.OMNI,
                null,
                null,
                null));

        // 2 pocket upgrades: 9 -> 18 -> 27 using the Star Anvil as the 1.7.10 smithing substitute.
        Item pocket = resolvePocket();
        for (int fromSize : new int[] { 9, 18 }) {
            int toSize = fromSize == 9 ? 18 : 27;
            ItemStack fromPocket = new ItemStack(pocket, 1, 0);
            StellarPocket.setSlots(fromPocket, fromSize);
            ItemStack toPocket = new ItemStack(pocket, 1, 0);
            StellarPocket.setSlots(toPocket, toSize);
            ItemStack shard = new ItemStack(ForgeMaterials.STAR_SHARD, 1, 0);
            ItemStack ingot = new ItemStack(ForgeMaterials.STELLAR_STEEL_INGOT, 1, 0);
            pages.add(
                new NeiPage(
                    NeiPage.Kind.STAR_ANVIL,
                    "anvil:stellar_pocket:slots_" + toSize,
                    "stellar_pocket",
                    Arrays.asList(
                        new NeiPage.Slot("scc:stellar_pocket", pocket, null, Collections.singletonList(fromPocket), 1),
                        stackSlot("scc:star_shard", shard),
                        stackSlot("scc:stellar_steel_ingot", ingot)),
                    toPocket,
                    0L,
                    TIERS[0],
                    ForgeRecipe.Event.NORMAL,
                    NeiPage.AnvilAction.POCKET,
                    null,
                    null,
                    null));
        }

        // 21 module installs: one page per fitting gear item for each of the 20 module items.
        for (StellarModule module : StellarModule.values()) {
            Item moduleItem = resolveModule(module);
            ItemStack addon = new ItemStack(moduleItem, 1, 0);
            SccTier moduleTier = TIERS[Math.max(0, Math.min(TIERS.length - 1, module.forgeTier))];
            for (int g = 0; g < gear.length; g++) {
                if (!module.fits(GEAR_KINDS[g])) {
                    continue;
                }
                ItemStack from = new ItemStack(gear[g], 1, 0);
                ItemStack to = from.copy();
                GearModules.install(to, module);
                pages.add(
                    new NeiPage(
                        NeiPage.Kind.STAR_ANVIL,
                        "anvil:" + GEAR_NAMES[g] + ":module_" + module.id,
                        GEAR_NAMES[g],
                        Arrays.asList(
                            stackSlot("scc:" + GEAR_NAMES[g], from),
                            stackSlot("scc:stellar_module_" + module.id, addon)),
                        to,
                        0L,
                        moduleTier,
                        ForgeRecipe.Event.NORMAL,
                        NeiPage.AnvilAction.MODULE,
                        module,
                        null,
                        null));
            }
        }
        return pages;
    }

    private static List<NeiPage> buildFacade(Item facade) {
        List<NeiPage> pages = new ArrayList<NeiPage>();
        if (facade == null) {
            return pages;
        }
        ItemStack nugget = FacadeRecipe.nuggetDisplay();
        NeiPage.Slot nuggetSlot = new NeiPage.Slot(
            FacadeRecipe.NUGGET_ORE,
            nugget == null ? null : nugget.getItem(),
            null,
            nugget == null ? Collections.<ItemStack>emptyList() : Collections.singletonList(nugget),
            1);
        ItemStack blank = new ItemStack(facade, 4, 0);
        pages.add(
            new NeiPage(
                NeiPage.Kind.FACADE,
                "facade:cross:blank",
                "facade",
                Arrays.asList(nuggetSlot, nuggetSlot, nuggetSlot, nuggetSlot),
                blank,
                0L,
                TIERS[0],
                ForgeRecipe.Event.NORMAL,
                null,
                null,
                null,
                null));
        for (String id : FACADE_SAMPLES) {
            Block block = Block.getBlockFromName("minecraft:" + id);
            if (block == null) {
                block = Block.getBlockFromName(id);
            }
            if (block != null && !FacadeBlocks.canCover(block, 0)) {
                continue;
            }
            String label = block == null ? "minecraft:" + id : FacadeBlocks.nameOf(block);
            if (label == null) {
                label = "minecraft:" + id;
            }
            NeiPage.Slot center = facadeBlockSlot(label, block);
            ItemStack crossResult = stampedFacade(facade, block, label, 4);
            ItemStack stampResult = stampedFacade(facade, block, label, 1);
            NeiPage.Slot blankSlot = new NeiPage.Slot(
                "scc:facade",
                facade,
                null,
                Collections.singletonList(new ItemStack(facade, 1, 0)),
                1);
            pages.add(
                new NeiPage(
                    NeiPage.Kind.FACADE,
                    "facade:cross:" + id,
                    "facade",
                    Arrays.asList(nuggetSlot, nuggetSlot, nuggetSlot, nuggetSlot, center),
                    crossResult,
                    0L,
                    TIERS[0],
                    ForgeRecipe.Event.NORMAL,
                    null,
                    null,
                    null,
                    null));
            pages.add(
                new NeiPage(
                    NeiPage.Kind.FACADE,
                    "facade:stamp:" + id,
                    "facade",
                    Arrays.asList(blankSlot, center),
                    stampResult,
                    0L,
                    TIERS[0],
                    ForgeRecipe.Event.NORMAL,
                    null,
                    null,
                    null,
                    null));
        }
        return pages;
    }

    private static NeiPage.Slot facadeBlockSlot(String label, Block block) {
        if (block == null) {
            return new NeiPage.Slot(label, null, null, Collections.<ItemStack>emptyList(), 1);
        }
        Item item = Item.getItemFromBlock(block);
        if (item == null) {
            item = new ItemBlock(block);
        }
        return new NeiPage.Slot(label, item, null, Collections.singletonList(new ItemStack(item, 1, 0)), 1);
    }

    private static ItemStack stampedFacade(Item facade, Block block, String label, int count) {
        ItemStack stack = new ItemStack(facade, count, 0);
        if (block != null) {
            FacadeItem.stamp(stack, block, 0);
        } else {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString(FacadeItem.TAG_BLOCK, label);
            tag.setInteger(FacadeItem.TAG_META, 0);
            stack.setTagCompound(tag);
        }
        return stack;
    }

    private static Item resolveFacadeItem() {
        if (SccPort.facade != null) {
            return SccPort.facade;
        }
        synchronized (NeiRecipePages.class) {
            if (facadeFallback == null) {
                facadeFallback = new FacadeItem();
            }
            return facadeFallback;
        }
    }

    private static List<NeiPage> buildCradle() {
        List<NeiPage> pages = new ArrayList<NeiPage>();
        Item cradleItem = Cradle.blockItem(Cradle.STELLAR_CRADLE);
        if (cradleItem != null) {
            pages.add(
                new NeiPage(
                    NeiPage.Kind.CRADLE,
                    "cradle:build",
                    "stellar_cradle",
                    Collections.<NeiPage.Slot>emptyList(),
                    new ItemStack(cradleItem, 1, 0),
                    0L,
                    TIERS[0],
                    ForgeRecipe.Event.NORMAL,
                    null,
                    null,
                    null,
                    null));
        }
        pages.add(
            new NeiPage(
                NeiPage.Kind.CRADLE,
                "cradle:chronon",
                "chronon",
                Collections.<NeiPage.Slot>emptyList(),
                new ItemStack(ForgeMaterials.CHRONON, 1, 0),
                0L,
                TIERS[0],
                ForgeRecipe.Event.NORMAL,
                null,
                null,
                null,
                null));
        pages.add(
            new NeiPage(
                NeiPage.Kind.CRADLE,
                "cradle:star_life",
                "red_dwarf_seed",
                Collections.<NeiPage.Slot>emptyList(),
                new ItemStack(ForgeMaterials.RED_DWARF_SEED, 1, 0),
                0L,
                SccTier.RED_DWARF,
                ForgeRecipe.Event.NORMAL,
                null,
                null,
                null,
                null));
        return pages;
    }

    private static List<NeiPage> buildHarvester() {
        List<NeiPage> pages = new ArrayList<NeiPage>();
        for (SkyObject object : SkyObject.values()) {
            Item matter = object.matterItem();
            if (matter == null) {
                continue;
            }
            ItemStack result = new ItemStack(matter, 1, 0);
            String resultName = ForgeMaterials.name(matter);
            if (resultName == null) {
                resultName = object.id() + "_matter";
            }
            for (SccTier lensTier : TIERS) {
                LensItem lens = Sky.lens(lensTier);
                if (lens == null || !lens.reaches(object)) {
                    continue;
                }
                ItemStack lensStack = new ItemStack(lens, 1, 0);
                pages.add(
                    new NeiPage(
                        NeiPage.Kind.HARVESTER,
                        "harvester:" + object.id() + ":lens_" + lensTier.id(),
                        resultName,
                        Collections.singletonList(stackSlot("scc:lens_" + lensTier.id(), lensStack)),
                        result,
                        0L,
                        object.tier(),
                        ForgeRecipe.Event.NORMAL,
                        null,
                        null,
                        object,
                        lens));
            }
        }
        return pages;
    }

    private static NeiPage.Slot stackSlot(String label, ItemStack stack) {
        ItemStack copy = stack.copy();
        if (copy.stackSize <= 0) {
            copy.stackSize = 1;
        }
        return new NeiPage.Slot(label, copy.getItem(), null, Collections.singletonList(copy), 1);
    }

    private static Item coreItem(int tier) {
        switch (tier) {
            case 1:
                return ForgeMaterials.STAR_CORE_RED_DWARF;
            case 2:
                return ForgeMaterials.STAR_CORE_YELLOW_STAR;
            case 3:
                return ForgeMaterials.STAR_CORE_BLUE_GIANT;
            case 4:
                return ForgeMaterials.STAR_CORE_NEUTRON_STAR;
            default:
                return ForgeMaterials.STAR_CORE_SINGULARITY;
        }
    }

    private static Item resolveGear(int index) {
        Item item = null;
        switch (index) {
            case 0:
                item = Gear.DRILL;
                break;
            case 1:
                item = Gear.BLADE;
                break;
            case 2:
                item = Gear.BOW;
                break;
            case 3:
                item = Gear.EXO_HELMET;
                break;
            case 4:
                item = Gear.EXO_CHEST;
                break;
            case 5:
                item = Gear.EXO_LEGS;
                break;
            case 6:
                item = Gear.EXO_BOOTS;
                break;
            default:
                item = Gear.SHIELD;
                break;
        }
        if (item != null) {
            return item;
        }
        synchronized (GEAR_FALLBACK) {
            Item fallback = GEAR_FALLBACK[index];
            if (fallback == null) {
                switch (index) {
                    case 0:
                        fallback = new StellarDrillItem();
                        break;
                    case 1:
                        fallback = new StellarBladeItem();
                        break;
                    case 2:
                        fallback = new StellarBowItem();
                        break;
                    case 3:
                        fallback = new StellarExoItem(GearEffect.Kind.EXO_HELMET);
                        break;
                    case 4:
                        fallback = new StellarExoItem(GearEffect.Kind.EXO_CHEST);
                        break;
                    case 5:
                        fallback = new StellarExoItem(GearEffect.Kind.EXO_LEGS);
                        break;
                    case 6:
                        fallback = new StellarExoItem(GearEffect.Kind.EXO_BOOTS);
                        break;
                    default:
                        fallback = new io.github.miguelsilvaporto.sccport.gear.StarShieldItem();
                        break;
                }
                GEAR_FALLBACK[index] = fallback;
            }
            return fallback;
        }
    }

    private static Item resolvePocket() {
        Item item = ToolsItems.STELLAR_POCKET;
        if (item != null) {
            return item;
        }
        synchronized (NeiRecipePages.class) {
            if (pocketFallback == null) {
                pocketFallback = new ItemStellarPocket();
            }
            return pocketFallback;
        }
    }

    private static Item resolveModule(StellarModule module) {
        Item item = GearModules.item(module);
        if (item != null) {
            return item;
        }
        synchronized (MODULE_FALLBACK) {
            int index = module.ordinal();
            Item fallback = MODULE_FALLBACK[index];
            if (fallback == null) {
                fallback = new StellarModuleItem(module);
                MODULE_FALLBACK[index] = fallback;
            }
            return fallback;
        }
    }

    private static ItemStack blockStack(Block block) {
        if (block == null) {
            return null;
        }
        try {
            Item item = Item.getItemFromBlock(block);
            if (item == null) {
                synchronized (FALLBACK_BLOCKS) {
                    item = FALLBACK_BLOCKS.get(block);
                    if (item == null) {
                        item = new ItemBlock(block);
                        FALLBACK_BLOCKS.put(block, item);
                    }
                }
            }
            return new ItemStack(item, 1, 0);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static ItemStack skyBlockStack() {
        try {
            Item item = Sky.blockItem(Sky.SKY_HARVESTER);
            return item == null ? null : new ItemStack(item, 1, 0);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** True when the kind has a machine catalyst item in this environment. */
    public boolean hasCatalyst(NeiPage.Kind kind) {
        return catalyst(kind) != null;
    }

    /** Ensures the gear fallback is a real gear item (used by tests without Gear.init). */
    static Item gearFallback(int index) {
        return resolveGear(index);
    }
}
