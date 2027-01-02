package io.github.miguelsilvaporto.sccport.nei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.accelerator.AcceleratorRecipes;
import io.github.miguelsilvaporto.sccport.block.TransferBootstrap;
import io.github.miguelsilvaporto.sccport.crafter.CrafterRecipes;
import io.github.miguelsilvaporto.sccport.deco.DecoRecipes;
import io.github.miguelsilvaporto.sccport.forge.BlockStarAnvil;
import io.github.miguelsilvaporto.sccport.forge.BlockStarForge;
import io.github.miguelsilvaporto.sccport.forge.ForgeBlocks;
import io.github.miguelsilvaporto.sccport.forge.ForgeCrafting;
import io.github.miguelsilvaporto.sccport.forge.ForgeIngredient;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipe;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipes;
import io.github.miguelsilvaporto.sccport.gear.GearModules;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;
import io.github.miguelsilvaporto.sccport.parts.PartsRecipes;
import io.github.miguelsilvaporto.sccport.processing.ProcessingWallBootstrap;
import io.github.miguelsilvaporto.sccport.sky.LensItem;
import io.github.miguelsilvaporto.sccport.sky.LensStats;
import io.github.miguelsilvaporto.sccport.sky.Sky;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.tier.SccRecipes;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierItems;
import io.github.miguelsilvaporto.sccport.tools.ToolsRecipes;
import io.github.miguelsilvaporto.sccport.wormhole.WormholeRecipes;

class NeiRecipePagesTest {

    @Test
    void forgePagesMirrorEveryStarForgeRecipeAndMatchInputsAndMatters() {
        NeiRecipePages index = new NeiRecipePages();
        List<ForgeRecipe> recipes = ForgeRecipes.forging();
        assertEquals(105, recipes.size());
        assertEquals(
            recipes.size(),
            index.forging()
                .size());
        assertEquals(
            105,
            index.pages(NeiPage.Kind.STAR_FORGING)
                .size());

        for (int i = 0; i < recipes.size(); i++) {
            ForgeRecipe recipe = recipes.get(i);
            NeiPage page = index.forging()
                .get(i);
            assertEquals(NeiPage.Kind.STAR_FORGING, page.kind(), recipe.id());
            assertEquals("forge:" + recipe.id(), page.id());
            assertEquals(recipe.id(), page.resultName());
            assertEquals(recipe.energy(), page.energy());
            assertEquals(recipe.tier(), page.tier());
            assertEquals(recipe.event(), page.event());
            assertNull(page.anvilAction());
            assertEquals(
                2,
                page.slots()
                    .size());
            NeiPage.Slot input = page.slot(0);
            NeiPage.Slot matter = page.slot(1);
            assertNotNull(input);
            assertNotNull(matter);
            assertEquals(
                recipe.input()
                    .label(),
                input.label());
            assertEquals(
                recipe.matter()
                    .label(),
                matter.label());
            assertEquals(recipe.inputCount(), input.count(), recipe.id());
            assertEquals(recipe.matterCount(), matter.count(), recipe.id());
            assertEquals(
                recipe.result()
                    .getItem(),
                page.result()
                    .getItem(),
                recipe.id());
            assertEquals(recipe.result().stackSize, page.result().stackSize, recipe.id());

            assertLookupContains(index.forResult(page.result()), page, "result " + page.id());
            assertLookupContains(
                index.forResult(NeiPage.Kind.STAR_FORGING, page.result()),
                page,
                "kind result " + page.id());

            ItemStack resultVariant = withVariant(page.result(), 3 + (i % 4), 7);
            assertTrue(page.matchesResult(resultVariant), page.id());
            assertLookupContains(index.forResult(resultVariant), page, "variant result " + page.id());
            assertLookupContains(
                index.forResult(NeiPage.Kind.STAR_FORGING, resultVariant),
                page,
                "kind variant result " + page.id());

            if (!input.stacks()
                .isEmpty()) {
                assertSlotVariants(index, page, input, "input");
            } else {
                assertFalse(
                    input.label()
                        .isEmpty(),
                    page.id() + " input label");
            }
            if (!matter.stacks()
                .isEmpty()) {
                assertSlotVariants(index, page, matter, "matter");
            } else {
                assertFalse(
                    matter.label()
                        .isEmpty(),
                    page.id() + " matter label");
            }

            ItemStack resultCopy = page.result();
            resultCopy.stackSize = 42;
            resultCopy.setTagCompound(new NBTTagCompound());
            assertNull(
                page.result()
                    .getTagCompound(),
                page.id());
            assertEquals(recipe.result().stackSize, page.result().stackSize, page.id());

            List<ItemStack> stacks = input.stacks();
            if (!stacks.isEmpty()) {
                stacks.get(0).stackSize = 1;
                assertEquals(recipe.inputCount(), input.count(), page.id());
            }
        }

        Item unrelated = new Item();
        assertEmpty(index.forResult(new ItemStack(unrelated, 1)));
        assertEmpty(index.forResult(null));
        assertEmpty(index.forUsage(null));
        assertEmpty(index.forUsage(new ItemStack(unrelated, 1)));
        assertThrows(
            UnsupportedOperationException.class,
            () -> index.forging()
                .add(
                    index.forging()
                        .get(0)));
        assertThrows(
            UnsupportedOperationException.class,
            () -> index.forging()
                .get(0)
                .slots()
                .add(
                    index.forging()
                        .get(0)
                        .slots()
                        .get(0)));
    }

    @Test
    void compatIngredientDisplaysItsFallbackAndMatchesDamageAndNbtVariants() {
        // In the headless test JVM OreDictionary cannot take its vanilla bootstrap; ForgeIngredient
        // catches that and falls back to the documented substitute. In game the OreDictionary
        // entries are listed by displayStacks and accepted by matches.
        Item fallback = new Item();
        ForgeIngredient ingredient = ForgeIngredient
            .compat("test:ore", "testUnregisteredOre", fallback, "missing:registry");
        List<ItemStack> displayed = ingredient.displayStacks(4);
        assertEquals(1, displayed.size());
        assertSame(
            fallback,
            displayed.get(0)
                .getItem());
        assertEquals(4, displayed.get(0).stackSize);
        assertTrue(ingredient.matches(withVariant(new ItemStack(fallback, 1), 3, 4)));
        assertFalse(ingredient.matches(new ItemStack(new Item(), 1)));

        NeiPage.Slot slot = new NeiPage.Slot("test:ore", null, ingredient, displayed, 4);
        assertTrue(slot.matches(withVariant(new ItemStack(fallback, 1), 5, 6)));
        assertEquals(4, slot.count());
        List<ItemStack> copies = slot.stacks();
        copies.get(0).stackSize = 1;
        assertEquals(
            4,
            slot.stacks()
                .get(0).stackSize);

        NeiPage page = findPage(new NeiRecipePages(), "forge:stellar_steel_ingot");
        assertNotNull(page);
        assertEquals(
            "minecraft:netherite_ingot",
            page.slot(0)
                .label());
        assertEquals(
            1,
            page.slot(0)
                .count());
    }

    @Test
    void anvilPagesCoverTierWingsOmniAndEveryFittingModule() {
        NeiRecipePages index = new NeiRecipePages();
        assertEquals(
            65,
            index.anvil()
                .size());
        assertEquals(
            65,
            index.pages(NeiPage.Kind.STAR_ANVIL)
                .size());

        Map<String, List<NeiPage>> byGear = new LinkedHashMap<String, List<NeiPage>>();
        for (NeiPage page : index.anvil()) {
            assertNotNull(page.anvilAction());
            assertNotNull(page.resultName());
            byGear.computeIfAbsent(page.resultName(), key -> new ArrayList<NeiPage>())
                .add(page);
        }
        String[] gearNames = { "stellar_drill", "stellar_blade", "stellar_bow", "stellar_exo_helmet",
            "stellar_exo_chestplate", "stellar_exo_leggings", "stellar_exo_boots", "star_shield" };
        int[] expectedModulePages = { 4, 4, 3, 4, 2, 2, 2, 0 };
        int[] expectedAll = { 10, 9, 8, 9, 8, 7, 7, 5 };
        for (int g = 0; g < gearNames.length; g++) {
            List<NeiPage> pages = byGear.get(gearNames[g]);
            assertNotNull(pages, gearNames[g]);
            assertEquals(expectedAll[g], pages.size(), gearNames[g]);
            int tiers = 0;
            int modules = 0;
            int omni = 0;
            int wings = 0;
            Item gearItem = null;
            for (NeiPage page : pages) {
                if (gearItem == null) {
                    gearItem = page.result()
                        .getItem();
                }
                assertSame(
                    gearItem,
                    page.result()
                        .getItem(),
                    page.id());
                if (page.anvilAction() == NeiPage.AnvilAction.TIER) {
                    tiers++;
                    assertEquals(NeiPage.Kind.STAR_ANVIL, page.kind());
                    assertNotNull(page.slot(0));
                    assertNotNull(page.slot(1));
                    assertEquals(
                        1,
                        page.slot(0)
                            .count(),
                        page.id());
                    assertEquals(
                        1,
                        page.slot(1)
                            .count(),
                        page.id());
                    int targetTier = page.tier()
                        .ordinal();
                    assertTrue(targetTier >= 1 && targetTier <= StellarGear.MAX_TIER, page.id());
                    assertEquals(
                        targetTier,
                        page.result()
                            .getItemDamage(),
                        page.id());
                    assertEquals(
                        targetTier - 1,
                        page.slot(0)
                            .stacks()
                            .get(0)
                            .getItemDamage(),
                        page.id());
                    assertTrue(
                        page.id()
                            .endsWith(":tier_" + targetTier),
                        page.id());
                    Item core = page.slot(1)
                        .stacks()
                        .get(0)
                        .getItem();
                    assertEquals(
                        "star_core_" + page.tier()
                            .id(),
                        ForgeMaterials.name(core),
                        page.id());
                } else if (page.anvilAction() == NeiPage.AnvilAction.MODULE) {
                    modules++;
                    assertNotNull(page.module());
                    assertNotNull(page.slot(1));
                    Item moduleItem = page.slot(1)
                        .stacks()
                        .get(0)
                        .getItem();
                    StellarModule module = GearModules.moduleOf(new ItemStack(moduleItem, 1));
                    assertNotNull(module, page.id());
                    assertSame(page.module(), module, page.id());
                    Item gearStackItem = page.slot(0)
                        .stacks()
                        .get(0)
                        .getItem();
                    assertTrue(GearModules.fits(new ItemStack(gearStackItem, 1), page.module()), page.id());
                    assertTrue(
                        GearModules.installed(page.result())
                            .contains(page.module()),
                        page.id());
                } else if (page.anvilAction() == NeiPage.AnvilAction.OMNI) {
                    omni++;
                    assertEquals("stellar_drill", page.resultName());
                    assertTrue(StellarGear.hasOmni(page.result()));
                    assertTrue(
                        page.slot(1)
                            .matches(new ItemStack(TierItems.OMNI_MINING_UPGRADE, 1)));
                } else if (page.anvilAction() == NeiPage.AnvilAction.WINGS) {
                    wings++;
                    assertEquals("stellar_exo_chestplate", page.resultName());
                    assertTrue(StellarGear.hasWings(page.result()));
                    assertEquals(
                        StellarGear.MAX_TIER,
                        page.result()
                            .getItemDamage());
                }
            }
            assertEquals(5, tiers, gearNames[g]);
            assertEquals(expectedModulePages[g], modules, gearNames[g]);
            assertEquals(g == 0 ? 1 : 0, omni, gearNames[g]);
            assertEquals(g == 4 ? 1 : 0, wings, gearNames[g]);

            ItemStack variant = withVariant(new ItemStack(gearItem, 1), 2, 3);
            assertEquals(
                pages.size(),
                index.forResult(variant)
                    .size(),
                gearNames[g]);
        }

        int tierPages = 0;
        int wingPages = 0;
        int omniPages = 0;
        int modulePages = 0;
        for (NeiPage page : index.anvil()) {
            if (page.anvilAction() == NeiPage.AnvilAction.TIER) {
                tierPages++;
            } else if (page.anvilAction() == NeiPage.AnvilAction.WINGS) {
                wingPages++;
            } else if (page.anvilAction() == NeiPage.AnvilAction.OMNI) {
                omniPages++;
            } else if (page.anvilAction() == NeiPage.AnvilAction.MODULE) {
                modulePages++;
            }
        }
        assertEquals(40, tierPages);
        assertEquals(1, wingPages);
        assertEquals(1, omniPages);
        assertEquals(21, modulePages);
        NeiPage looting = null;
        for (NeiPage page : index.anvil()) {
            if (page.anvilAction() == NeiPage.AnvilAction.MODULE && page.module() == StellarModule.LOOTING) {
                looting = page;
            }
        }
        assertNotNull(looting);
        Item lootingItem = looting.slot(1)
            .stacks()
            .get(0)
            .getItem();
        assertEquals(StellarModule.LOOTING, GearModules.moduleOf(new ItemStack(lootingItem, 1)));
        List<NeiPage> lootingPages = index.forUsage(NeiPage.Kind.STAR_ANVIL, new ItemStack(lootingItem, 1, 3));
        assertEquals(2, lootingPages.size());
        for (NeiPage page : lootingPages) {
            assertEquals(NeiPage.AnvilAction.MODULE, page.anvilAction());
            assertEquals(StellarModule.LOOTING, page.module());
            assertEquals(StellarModule.LOOTING, GearModules.moduleOf(new ItemStack(lootingItem, 1)));
            assertTrue(page.matchesIngredient(new ItemStack(lootingItem, 1)));
        }
    }

    @Test
    void harvesterPagesCoverEveryReachingLensAndObject() {
        NeiRecipePages index = new NeiRecipePages();
        assertEquals(
            20,
            index.harvester()
                .size());
        assertEquals(
            20,
            index.pages(NeiPage.Kind.HARVESTER)
                .size());

        int total = 0;
        for (SkyObject object : SkyObject.values()) {
            int expectedPages = 0;
            for (SccTier lensTier : SccTier.values()) {
                if (LensStats.reaches(lensTier, object)) {
                    expectedPages++;
                }
            }
            int actual = 0;
            for (NeiPage page : index.harvester()) {
                if (page.skyObject() != object) {
                    continue;
                }
                actual++;
                assertNotNull(page.lens());
                assertTrue(
                    page.lens()
                        .reaches(object));
                assertEquals(object.tier(), page.tier());
                assertEquals(ForgeMaterials.name(object.matterItem()), page.resultName());
                assertEquals(
                    object.matterItem(),
                    page.result()
                        .getItem());
                assertEquals(1, page.result().stackSize);
                assertEquals(
                    1,
                    page.slots()
                        .size());
                assertEquals(
                    page.lens(),
                    page.slot(0)
                        .stacks()
                        .get(0)
                        .getItem());
                assertEquals(
                    "scc:lens_" + page.lens()
                        .tier()
                        .id(),
                    page.slot(0)
                        .label());
                assertEquals(
                    1,
                    page.slot(0)
                        .count());
                assertEquals(ForgeRecipe.Event.NORMAL, page.event());
                assertEquals(0L, page.energy());
            }
            assertEquals(expectedPages, actual, object.id());
            total += actual;

            ItemStack variant = withVariant(new ItemStack(object.matterItem(), 1), 4, 9);
            List<NeiPage> resultPages = index.forResult(variant);
            assertEquals(expectedPages, countKind(resultPages, NeiPage.Kind.HARVESTER), object.id());
            for (NeiPage page : resultPages) {
                assertEquals(object, page.skyObject());
            }
        }
        assertEquals(20, total);

        for (SccTier lensTier : SccTier.values()) {
            LensItem lens = Sky.lens(lensTier);
            ItemStack variant = withVariant(new ItemStack(lens, 1), 5, 6);
            List<NeiPage> usage = index.forUsage(NeiPage.Kind.HARVESTER, variant);
            assertEquals(LensStats.objects(lensTier), usage.size(), lensTier.id());
            for (NeiPage page : usage) {
                assertSame(lens, page.lens());
                assertTrue(page.matchesIngredient(variant));
            }
        }
    }

    @Test
    void catalystsOpenEveryPageOfTheirKind() {
        NeiRecipePages plain = new NeiRecipePages();
        ItemStack harvester = plain.catalyst(NeiPage.Kind.HARVESTER);
        assertNotNull(harvester);
        assertSame(Sky.blockItem(Sky.SKY_HARVESTER), harvester.getItem());
        assertTrue(plain.isCatalyst(NeiPage.Kind.HARVESTER, withVariant(harvester, 2, 5)));
        assertEquals(
            21,
            plain.forUsage(withVariant(harvester, 2, 5))
                .size());
        assertEquals(
            20,
            plain.forUsage(NeiPage.Kind.HARVESTER, harvester)
                .size());
        assertFalse(plain.isCatalyst(NeiPage.Kind.STAR_FORGING, harvester));
        List<NeiPage> asForgingIngredient = plain.forUsage(NeiPage.Kind.STAR_FORGING, harvester);
        assertEquals(1, asForgingIngredient.size());
        assertEquals(
            "forge:big_sky_harvester",
            asForgingIngredient.get(0)
                .id());

        BlockStarForge oldForge = (BlockStarForge) ForgeBlocks.STAR_FORGE;
        BlockStarAnvil oldAnvil = (BlockStarAnvil) ForgeBlocks.STAR_ANVIL;
        try {
            ForgeBlocks.STAR_FORGE = new BlockStarForge();
            ForgeBlocks.STAR_ANVIL = new BlockStarAnvil();
            NeiRecipePages index = new NeiRecipePages();
            ItemStack forge = index.catalyst(NeiPage.Kind.STAR_FORGING);
            ItemStack anvil = index.catalyst(NeiPage.Kind.STAR_ANVIL);
            assertNotNull(forge);
            assertNotNull(anvil);
            assertTrue(index.isCatalyst(NeiPage.Kind.STAR_FORGING, forge));
            assertTrue(index.isCatalyst(NeiPage.Kind.STAR_ANVIL, anvil));
            assertEquals(
                105,
                index.forUsage(NeiPage.Kind.STAR_FORGING, forge)
                    .size());
            assertEquals(
                65,
                index.forUsage(NeiPage.Kind.STAR_ANVIL, anvil)
                    .size());
            assertEquals(
                105,
                index.forUsage(forge)
                    .size());
            assertEquals(
                65,
                index.forUsage(anvil)
                    .size());
            assertFalse(index.isCatalyst(NeiPage.Kind.STAR_ANVIL, forge));
            assertEmpty(index.forUsage(NeiPage.Kind.STAR_ANVIL, forge));
        } finally {
            ForgeBlocks.STAR_FORGE = oldForge;
            ForgeBlocks.STAR_ANVIL = oldAnvil;
        }
    }

    @Test
    void everyCreativeTabItemHasAWayExceptTheNamedExceptions() throws Exception {
        NeiRecipePages index = new NeiRecipePages();
        String[] order = tabOrder();
        assertEquals(264, order.length);
        Set<String> tabNames = new HashSet<String>(Arrays.asList(order));
        assertEquals(1, NeiRecipePages.NO_WAY_EXCEPTIONS.size());
        for (String exception : NeiRecipePages.NO_WAY_EXCEPTIONS) {
            assertTrue(tabNames.contains(exception), exception);
        }

        Set<String> covered = new HashSet<String>(index.resultNames());
        covered.add("guide"); // GuideMod.postInit adds it to the ordinary table recipes: book and redstone
        Item dummy = new Item();
        ForgeRecipes.GameItems gameItems = new ForgeRecipes.GameItems(
            dummy,
            dummy,
            dummy,
            dummy,
            dummy,
            dummy,
            dummy,
            dummy,
            dummy,
            dummy,
            dummy,
            dummy);
        for (ForgeCrafting.Definition definition : ForgeRecipes.crafting(gameItems)) {
            String id = definition.id();
            if ("red_dwarf_ember_from_star_shards".equals(id)) {
                id = "red_dwarf_ember";
            }
            covered.add(id);
        }
        for (SccRecipes.Definition definition : SccRecipes
            .definitions(dummy, dummy, dummy, dummy, dummy, dummy, dummy, dummy, dummy, dummy, dummy)) {
            covered.add(definition.id());
        }
        for (ForgeCrafting.Definition definition : AcceleratorRecipes
            .definitions(AcceleratorRecipes.GameItems.dummy())) {
            covered.add(definition.id());
        }
        for (ForgeCrafting.Definition definition : CrafterRecipes.definitions(CrafterRecipes.GameItems.dummy())) {
            covered.add(definition.id());
        }
        for (ForgeCrafting.Definition definition : io.github.miguelsilvaporto.sccport.growth.GrowthMod
            .recipes(dummy, dummy)) {
            covered.add(definition.id());
        }
        for (DecoRecipes.Definition definition : DecoRecipes.definitions(DecoRecipes.BlockItems.dummy())) {
            String id = definition.id();
            covered.add(id);
            if (id.endsWith("_dyeing")) {
                covered.add(id.substring(0, id.length() - "_dyeing".length()));
            }
        }
        for (ForgeCrafting.Definition definition : io.github.miguelsilvaporto.sccport.gravity.GravityRecipes
            .definitions(io.github.miguelsilvaporto.sccport.gravity.GravityRecipes.GameItems.dummy())) {
            covered.add(definition.id());
        }
        for (ForgeCrafting.Definition definition : io.github.miguelsilvaporto.sccport.orbit.OrbitRecipes
            .definitions(io.github.miguelsilvaporto.sccport.orbit.OrbitRecipes.GameItems.dummy())) {
            covered.add(definition.id());
        }
        for (PartsRecipes.Definition definition : PartsRecipes.definitions()) {
            covered.add(definition.id());
        }
        for (ForgeCrafting.Definition definition : WormholeRecipes.definitions(WormholeRecipes.GameItems.dummy())) {
            covered.add(definition.id());
        }
        for (io.github.miguelsilvaporto.sccport.distributor.DistributorRecipes.Definition definition : io.github.miguelsilvaporto.sccport.distributor.DistributorRecipes
            .definitions(dummy, dummy)) {
            covered.add(definition.id);
        }
        covered.addAll(ToolsRecipes.recipeIds());
        covered.addAll(ProcessingWallBootstrap.conversionRecipeNames());
        covered.addAll(TransferBootstrap.conversionRecipeNames());
        covered.addAll(io.github.miguelsilvaporto.sccport.cosmos.CosmosRecipes.obtainableIds());
        // Table recipes registered directly by SccPort, TerminalMod and ProcessingModules.
        covered.addAll(
            Arrays.asList(
                "storage_terminal",
                "crafting_terminal",
                "wall_terminal",
                "wall_crafting_terminal",
                "wireless_terminal",
                "wireless_crafting_terminal",
                "network_antenna",
                "wireless_transmitter",
                "wireless_receiver",
                "calculator_controller",
                "calculator_monitor",
                "storage_monitor",
                "crafting_monitor",
                "routing_module",
                "supply_module",
                "pattern_module",
                "security_terminal",
                "facade"));

        Set<String> missing = new HashSet<String>(tabNames);
        missing.removeAll(covered);
        missing.removeAll(NeiRecipePages.NO_WAY_EXCEPTIONS);
        assertEquals(Collections.emptySet(), missing);
        Set<String> accidentallyCoveredExceptions = new HashSet<String>(NeiRecipePages.NO_WAY_EXCEPTIONS);
        accidentallyCoveredExceptions.retainAll(covered);
        assertEquals(Collections.emptySet(), accidentallyCoveredExceptions);
    }

    @Test
    void facadePagesCoverBlankCrossAndTheFourSampleBlocks() {
        NeiRecipePages index = new NeiRecipePages();
        assertEquals(
            9,
            index.facade()
                .size());
        assertEquals(
            9,
            index.pages(NeiPage.Kind.FACADE)
                .size());
        NeiPage blank = findPage(index, "facade:cross:blank");
        assertNotNull(blank);
        assertEquals(NeiPage.Kind.FACADE, blank.kind());
        assertEquals("facade", blank.resultName());
        assertEquals(4, blank.result().stackSize);
        assertEquals(
            4,
            blank.slots()
                .size());
        for (int i = 0; i < 4; i++) {
            assertEquals(
                "nuggetIron",
                blank.slot(i)
                    .label());
        }
        assertFalse(
            blank.result()
                .hasTagCompound());

        String[] samples = { "stone", "planks", "glass", "stonebrick" };
        for (String sample : samples) {
            NeiPage cross = findPage(index, "facade:cross:" + sample);
            NeiPage stamp = findPage(index, "facade:stamp:" + sample);
            assertNotNull(cross, sample);
            assertNotNull(stamp, sample);
            assertEquals(
                5,
                cross.slots()
                    .size(),
                sample);
            assertEquals(
                2,
                stamp.slots()
                    .size(),
                sample);
            assertEquals(4, cross.result().stackSize, sample);
            assertEquals(1, stamp.result().stackSize, sample);
            assertEquals(
                "minecraft:" + sample,
                cross.result()
                    .getTagCompound()
                    .getString("FacadeBlock"),
                sample);
            assertEquals(
                "minecraft:" + sample,
                stamp.result()
                    .getTagCompound()
                    .getString("FacadeBlock"),
                sample);
            assertEquals(
                "minecraft:" + sample,
                cross.slot(4)
                    .label(),
                sample);
            assertEquals(
                "scc:facade",
                stamp.slot(0)
                    .label(),
                sample);
            assertEquals(
                "minecraft:" + sample,
                stamp.slot(1)
                    .label(),
                sample);
        }

        NeiPage first = index.facade()
            .get(0);
        assertEquals(NeiPage.Kind.FACADE, first.kind());
        assertEquals(
            9,
            index.forUsage(
                NeiPage.Kind.FACADE,
                new ItemStack(
                    first.result()
                        .getItem(),
                    1,
                    0))
                .size());
        assertTrue(index.hasCatalyst(NeiPage.Kind.FACADE));
        assertNotNull(index.catalyst(NeiPage.Kind.FACADE));
        assertTrue(
            index.isCatalyst(
                NeiPage.Kind.FACADE,
                new ItemStack(
                    first.result()
                        .getItem(),
                    1,
                    0)));
    }

    @Test
    void concurrentLookupsAreDeterministic() throws Exception {
        final NeiRecipePages index = new NeiRecipePages();
        final List<ItemStack> targets = Arrays.asList(
            new ItemStack(ForgeMaterials.STELLAR_STEEL_INGOT, 1),
            new ItemStack(ForgeMaterials.RED_DWARF_EMBER, 1, 3),
            new ItemStack(Sky.lens(SccTier.NEUTRON_STAR), 1, 4),
            new ItemStack(Sky.lens(SccTier.BASIC), 1),
            new ItemStack(TierItems.OMNI_MINING_UPGRADE, 1),
            index.anvil()
                .get(0)
                .result());
        final String expected = digest(index, targets);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<String>> futures = new ArrayList<Future<String>>();
            for (int i = 0; i < 24; i++) {
                futures.add(pool.submit(new Callable<String>() {

                    @Override
                    public String call() {
                        String previous = null;
                        for (int round = 0; round < 40; round++) {
                            String current = digest(index, targets);
                            if (previous != null) {
                                assertEquals(previous, current);
                            }
                            previous = current;
                        }
                        return previous;
                    }
                }));
            }
            for (Future<String> future : futures) {
                assertEquals(expected, future.get());
            }
        } finally {
            pool.shutdownNow();
        }
        assertSame(NeiRecipePages.shared(), NeiRecipePages.shared());
        NeiRecipePages.resetShared();
        assertFalse(index == NeiRecipePages.shared());
    }

    @Test
    void pagesAndAdapterDoNotTouchCraftingManagerRecipeCacheOrCalculators() throws Exception {
        List<String> classes = Arrays.asList(
            "io/github/miguelsilvaporto/sccport/nei/NeiPage.class",
            "io/github/miguelsilvaporto/sccport/nei/NeiRecipePages.class",
            "io/github/miguelsilvaporto/sccport/client/nei/NeiRecipeAdapter.class",
            "io/github/miguelsilvaporto/sccport/client/nei/NeiRecipeBridge.class");
        Set<String> forbidden = new HashSet<String>(
            Arrays.asList(
                "net/minecraft/item/crafting/CraftingManager",
                "io/github/miguelsilvaporto/sccport/craft/RecipeCache",
                "io/github/miguelsilvaporto/sccport/processing/BlockProcessingCalculator",
                "io/github/miguelsilvaporto/sccport/block/BlockTransferCalculator"));
        for (String resource : classes) {
            for (String owner : referencedOwners(readClass(resource))) {
                assertFalse(forbidden.contains(owner), resource + " references forbidden " + owner);
                assertFalse(owner.startsWith("codechicken/nei/"), resource + " directly uses " + owner);
            }
        }
    }

    @Test
    void allPortCraftingRecipesAreStandardNeiRecognisedTypes() throws Exception {
        Path root = Paths.get(
            SccPort.class.getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
        Path classesDir = root.resolve("io/github/miguelsilvaporto/sccport");
        assertTrue(Files.isDirectory(classesDir), classesDir.toString());
        List<String> custom = new ArrayList<String>();
        int scanned = 0;
        try (java.util.stream.Stream<Path> files = Files.walk(classesDir)) {
            List<Path> classFiles = new ArrayList<Path>();
            files.filter(
                path -> path.toString()
                    .endsWith(".class"))
                .forEach(classFiles::add);
            for (Path file : classFiles) {
                scanned++;
                ClassNode node = new ClassNode();
                new ClassReader(Files.readAllBytes(file)).accept(node, 0);
                if (node.interfaces != null && node.interfaces.contains("net/minecraft/item/crafting/IRecipe")
                    && !"io/github/miguelsilvaporto/sccport/facade/FacadeRecipe".equals(node.name)) {
                    custom.add(node.name);
                }
                if ("net/minecraft/item/crafting/ShapedRecipes".equals(node.superName)
                    || "net/minecraft/item/crafting/ShapelessRecipes".equals(node.superName)
                    || "net/minecraftforge/oredict/ShapedOreRecipe".equals(node.superName)
                    || "net/minecraftforge/oredict/ShapelessOreRecipe".equals(node.superName)) {
                    custom.add(node.name);
                }
            }
        }
        assertTrue(scanned > 100, "only " + scanned + " classes found");
        assertEquals(Collections.emptyList(), custom);
        assertTrue(
            referencedOwners(readClass("io/github/miguelsilvaporto/sccport/forge/ForgeCrafting.class"))
                .contains("net/minecraftforge/oredict/ShapedOreRecipe"));
        assertTrue(
            referencedOwners(readClass("io/github/miguelsilvaporto/sccport/forge/ForgeCrafting.class"))
                .contains("net/minecraftforge/oredict/ShapelessOreRecipe"));
    }

    @Test
    void newLanguageTextsMatchTheOriginalInBothLanguages() throws Exception {
        Map<String, String> en = loadLang("/assets/scc_unofficial/lang/en_US.lang");
        Map<String, String> pt = loadLang("/assets/scc_unofficial/lang/pt_BR.lang");
        Map<String, String> gearEn = loadLang("/assets/scc_unofficial/gear_lang/en_US.lang");
        Map<String, String> gearPt = loadLang("/assets/scc_unofficial/gear_lang/pt_BR.lang");
        assertEquals("Star Forge", en.get("scc.jei.star_forging"));
        assertEquals("Forja Estelar", pt.get("scc.jei.star_forging"));
        assertEquals("Star Anvil", en.get("scc.jei.star_anvil"));
        assertEquals("Bigorna Estelar", pt.get("scc.jei.star_anvil"));
        assertEquals(
            "The pylons charge the forge with this much power per item, then the workpiece rises one tier. "
                + "Up to 64 go through in one reaction.",
            en.get("scc.jei.star_forging.tip"));
        assertEquals(
            "Os pilares carregam a forja com esta quantidade de energia por item, e então a peça sobe um nível. "
                + "Até 64 passam numa única reação.",
            pt.get("scc.jei.star_forging.tip"));
        assertEquals(
            "Sky Harvester: the harvester at the bottom, two Harvester Masts on top, then insert a lens. "
                + "It needs open sky and no rain. The lens decides how many sky objects it reaches; the matter "
                + "goes into the network storage.",
            en.get("scc.jei.harvester_build"));
        assertEquals(
            "Colheitadeira Celeste: a colheitadeira embaixo, dois Mastros da Colheitadeira em cima, depois insira "
                + "uma lente. Ela precisa de céu aberto e sem chuva. A lente decide quantos objetos celestes ela "
                + "alcança; a matéria vai para o armazenamento da rede.",
            pt.get("scc.jei.harvester_build"));
        assertNotNull(en.get("scc.jei.matter"));
        assertNotNull(pt.get("scc.jei.matter"));
        assertEquals("Star Wings", gearEn.get("scc.gear.wings.name"));
        assertEquals("Asas Estelares", gearPt.get("scc.gear.wings.name"));
        assertEquals("Omni Mining", gearEn.get("scc.gear.omni.name"));
        assertEquals("Mineração Total", gearPt.get("scc.gear.omni.name"));
        for (String key : Arrays.asList("scc.nei.harvester", "scc.nei.harvester.rate", "scc.nei.open_all")) {
            assertNotNull(en.get(key), key);
            assertNotNull(pt.get(key), key);
            assertFalse(
                en.get(key)
                    .isEmpty(),
                key);
            assertFalse(
                pt.get(key)
                    .isEmpty(),
                key);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void assertSlotVariants(NeiRecipePages index, NeiPage page, NeiPage.Slot slot, String what) {
        List<ItemStack> stacks = slot.stacks();
        assertFalse(stacks.isEmpty(), page.id() + " " + what);
        int expectedCount = slot.count();
        for (int i = 0; i < stacks.size(); i++) {
            ItemStack stack = stacks.get(i);
            assertEquals(expectedCount, stack.stackSize, page.id() + " " + what);
            ItemStack variant = withVariant(stack, 1 + (i % 6), 11 + i);
            assertTrue(slot.matches(variant), page.id() + " " + what + " " + stack.getItem());
            assertLookupContains(index.forUsage(NeiPage.Kind.STAR_FORGING, variant), page, what + " " + page.id());
            assertLookupContains(index.forUsage(variant), page, what + " all " + page.id());
        }
    }

    private static ItemStack withVariant(ItemStack stack, int damage, int tagValue) {
        ItemStack copy = new ItemStack(stack.getItem(), 1, damage);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("nei_test", tagValue);
        copy.setTagCompound(tag);
        return copy;
    }

    private static void assertLookupContains(List<NeiPage> pages, NeiPage page, String message) {
        assertTrue(pages.contains(page), message + " not found in " + pages);
    }

    private static void assertEmpty(List<NeiPage> pages) {
        assertTrue(pages.isEmpty(), String.valueOf(pages));
    }

    private static NeiPage findPage(NeiRecipePages index, String id) {
        for (NeiPage page : index.all()) {
            if (id.equals(page.id())) {
                return page;
            }
        }
        return null;
    }

    private static int countKind(List<NeiPage> pages, NeiPage.Kind kind) {
        int count = 0;
        for (NeiPage page : pages) {
            if (page.kind() == kind) {
                count++;
            }
        }
        return count;
    }

    private static String digest(NeiRecipePages index, List<ItemStack> targets) {
        StringBuilder builder = new StringBuilder();
        for (ItemStack target : targets) {
            List<NeiPage> results = index.forResult(target);
            List<NeiPage> usages = index.forUsage(target);
            builder.append(results.size())
                .append(':');
            for (NeiPage page : results) {
                builder.append(page.id())
                    .append(',');
            }
            builder.append('|')
                .append(usages.size())
                .append(':');
            for (NeiPage page : usages) {
                builder.append(page.id())
                    .append(',');
            }
            builder.append(';');
        }
        for (NeiPage.Kind kind : NeiPage.Kind.values()) {
            builder.append(
                index.pages(kind)
                    .size())
                .append('/');
        }
        return builder.toString();
    }

    private static String[] tabOrder() throws Exception {
        Class<?> tab = Class.forName("io.github.miguelsilvaporto.sccport.SccTab");
        Field order = tab.getDeclaredField("ORDER");
        order.setAccessible(true);
        return ((String[]) order.get(null)).clone();
    }

    private static byte[] readClass(String resource) throws IOException {
        InputStream in = NeiRecipePagesTest.class.getClassLoader()
            .getResourceAsStream(resource);
        assertNotNull(in, resource);
        try (InputStream stream = in) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = stream.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static Set<String> referencedOwners(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        Set<String> owners = new HashSet<String>();
        for (Object each : node.methods) {
            MethodNode method = (MethodNode) each;
            for (AbstractInsnNode step = method.instructions.getFirst(); step != null; step = step.getNext()) {
                if (step instanceof MethodInsnNode) {
                    owners.add(((MethodInsnNode) step).owner);
                } else if (step instanceof FieldInsnNode) {
                    owners.add(((FieldInsnNode) step).owner);
                } else if (step instanceof TypeInsnNode) {
                    String desc = ((TypeInsnNode) step).desc;
                    if (desc != null && desc.contains("/")) {
                        owners.add(desc);
                    }
                }
            }
        }
        return owners;
    }

    private static Map<String, String> loadLang(String resource) throws IOException {
        InputStream stream = NeiRecipePagesTest.class.getResourceAsStream(resource);
        assertNotNull(stream, resource);
        Map<String, String> values = new HashMap<String, String>();
        try (java.io.BufferedReader reader = new java.io.BufferedReader(
            new java.io.InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int split = line.indexOf('=');
                if (split > 0 && !line.startsWith("#")) {
                    values.put(line.substring(0, split), line.substring(split + 1));
                }
            }
        }
        return values;
    }
}
