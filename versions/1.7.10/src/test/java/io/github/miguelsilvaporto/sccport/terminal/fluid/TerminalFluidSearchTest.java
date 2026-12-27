package io.github.miguelsilvaporto.sccport.terminal.fluid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.terminal.TerminalCategory;
import io.github.miguelsilvaporto.sccport.terminal.TerminalFilters;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSearch;

class TerminalFluidSearchTest {

    private static final Fluid WATER = new Fluid("water");
    private static final Fluid LAVA = new Fluid("lava");
    private static final Fluid PLASMA = new Fluid("plasma");

    private static final TerminalFluidKey WATER_KEY = TerminalFluidKey.of(WATER);
    private static final TerminalFluidKey LAVA_KEY = TerminalFluidKey.of(LAVA);
    private static final TerminalFluidKey PLASMA_KEY = TerminalFluidKey.of(PLASMA);

    private static final TerminalFluidSearch.NameSource NAMES = new TerminalFluidSearch.NameSource() {

        @Override
        public String nameOf(TerminalFluidKey key) {
            if (key.equals(WATER_KEY)) {
                return "Water";
            }
            if (key.equals(LAVA_KEY)) {
                return "Lava";
            }
            return "Plasma";
        }

        @Override
        public String modIdOf(TerminalFluidKey key) {
            if (key.equals(PLASMA_KEY)) {
                return "gregtech";
            }
            return "minecraft";
        }
    };

    @Test
    void entriesConvertOnlyPositiveAmountsAndKeepInjectedNames() {
        Map<TerminalFluidKey, Long> totals = new LinkedHashMap<TerminalFluidKey, Long>();
        totals.put(WATER_KEY, Long.valueOf(1000L));
        totals.put(LAVA_KEY, Long.valueOf(0L));
        totals.put(PLASMA_KEY, Long.valueOf(-5L));
        List<TerminalFluidEntry> entries = TerminalFluidSearch.entries(totals, NAMES);
        assertEquals(1, entries.size());
        assertEquals(
            WATER_KEY,
            entries.get(0)
                .getKey());
        assertEquals(
            "Water",
            entries.get(0)
                .getName());
        assertEquals(
            "minecraft",
            entries.get(0)
                .getModId());
        assertTrue(
            TerminalFluidSearch.entries(null, NAMES)
                .isEmpty());
    }

    @Test
    void queryFindsNamesInAnyWordOrderAndModNamespace() {
        List<TerminalFluidEntry> entries = Arrays.asList(
            TerminalFluidSearch.entryOf(WATER_KEY, 1000L, NAMES),
            TerminalFluidSearch.entryOf(LAVA_KEY, 500L, NAMES),
            TerminalFluidSearch.entryOf(PLASMA_KEY, 700L, NAMES));

        List<TerminalFluidEntry> plasma = TerminalFluidSearch.filter(entries, "PLASMA");
        assertEquals(1, plasma.size());
        assertEquals(
            PLASMA_KEY,
            plasma.get(0)
                .getKey());
        assertEquals(
            1,
            TerminalFluidSearch.filter(entries, "plasma @greg")
                .size());
        assertEquals(
            0,
            TerminalFluidSearch.filter(entries, "plasma @minecraft")
                .size());
        assertEquals(
            2,
            TerminalFluidSearch.filter(entries, "@minecraft")
                .size());
        assertEquals(
            3,
            TerminalFluidSearch.filter(entries, "  ")
                .size());
        assertEquals(
            0,
            TerminalFluidSearch.filter(entries, "water lava")
                .size());
        assertEquals(
            0,
            TerminalFluidSearch.filter(entries, "water plasma")
                .size());
    }

    @Test
    void categoryFindsFluidsUnderAllAndFluidsOnly() {
        assertTrue(TerminalFluidSearch.matchesCategory(TerminalCategory.ALL, WATER_KEY));
        assertTrue(TerminalFluidSearch.matchesCategory(TerminalCategory.FLUIDS, PLASMA_KEY));
        assertTrue(TerminalFluidSearch.matchesCategory(null, WATER_KEY));
        assertFalse(TerminalFluidSearch.matchesCategory(TerminalCategory.ORES, WATER_KEY));
        assertFalse(TerminalFluidSearch.matchesCategory(TerminalCategory.MATERIALS, WATER_KEY));
        assertFalse(TerminalFluidSearch.matchesCategory(TerminalCategory.FOOD, WATER_KEY));
        assertFalse(TerminalFluidSearch.matchesCategory(TerminalCategory.FLUIDS, null));

        List<TerminalFluidEntry> entries = Arrays.asList(
            TerminalFluidSearch.entryOf(WATER_KEY, 1000L, NAMES),
            TerminalFluidSearch.entryOf(PLASMA_KEY, 700L, NAMES));
        assertEquals(
            2,
            TerminalFluidSearch.filter(entries, "", TerminalCategory.FLUIDS)
                .size());
        assertEquals(
            0,
            TerminalFluidSearch.filter(entries, "", TerminalCategory.ORES)
                .size());
        assertEquals(
            1,
            TerminalFluidSearch.filter(entries, "plasma", TerminalCategory.FLUIDS)
                .size());
    }

    @Test
    void sortModesMatchTheTerminalItemRules() {
        List<TerminalFluidEntry> entries = new ArrayList<TerminalFluidEntry>();
        entries.add(new TerminalFluidEntry(WATER_KEY, 1000L, "Water", "minecraft"));
        entries.add(new TerminalFluidEntry(LAVA_KEY, 3000L, "Lava", "minecraft"));
        entries.add(new TerminalFluidEntry(PLASMA_KEY, 1000L, "Plasma", "gregtech"));

        List<TerminalFluidEntry> count = TerminalFluidSearch.sort(entries, TerminalSearch.SortMode.COUNT);
        assertEquals(
            LAVA_KEY,
            count.get(0)
                .getKey());
        assertEquals(
            PLASMA_KEY,
            count.get(1)
                .getKey());
        assertEquals(
            WATER_KEY,
            count.get(2)
                .getKey());

        List<TerminalFluidEntry> name = TerminalFluidSearch.sort(entries, TerminalSearch.SortMode.NAME);
        assertEquals(
            LAVA_KEY,
            name.get(0)
                .getKey());
        assertEquals(
            PLASMA_KEY,
            name.get(1)
                .getKey());
        assertEquals(
            WATER_KEY,
            name.get(2)
                .getKey());

        List<TerminalFluidEntry> mod = TerminalFluidSearch.sort(entries, TerminalSearch.SortMode.MOD);
        assertEquals(
            PLASMA_KEY,
            mod.get(0)
                .getKey());
        assertEquals(
            LAVA_KEY,
            mod.get(1)
                .getKey());
        assertEquals(
            WATER_KEY,
            mod.get(2)
                .getKey());

        List<TerminalFluidEntry> id = TerminalFluidSearch.sort(entries, TerminalSearch.SortMode.ID);
        assertEquals(
            LAVA_KEY,
            id.get(0)
                .getKey());
        assertEquals(
            PLASMA_KEY,
            id.get(1)
                .getKey());
        assertEquals(
            WATER_KEY,
            id.get(2)
                .getKey());

        TerminalFluidRecency recency = new TerminalFluidRecency();
        recency.mark(WATER_KEY, 1L);
        recency.mark(PLASMA_KEY, 2L);
        List<TerminalFluidEntry> recent = TerminalFluidSearch.sort(entries, TerminalSearch.SortMode.RECENT, recency);
        assertEquals(
            PLASMA_KEY,
            recent.get(0)
                .getKey());
        assertEquals(
            WATER_KEY,
            recent.get(1)
                .getKey());
        assertEquals(
            LAVA_KEY,
            recent.get(2)
                .getKey());
        assertEquals(
            TerminalFluidKey.of(WATER)
                .getName(),
            TerminalFluidSearch.idOf(WATER_KEY));
    }

    @Test
    void viewAppliesQueryCategoryModAndSortTogether() {
        Map<TerminalFluidKey, Long> totals = new LinkedHashMap<TerminalFluidKey, Long>();
        totals.put(WATER_KEY, Long.valueOf(1000L));
        totals.put(LAVA_KEY, Long.valueOf(3000L));
        totals.put(PLASMA_KEY, Long.valueOf(700L));

        List<TerminalFluidEntry> all = TerminalFluidSearch
            .view(totals, "", TerminalSearch.SortMode.COUNT, TerminalCategory.ALL, "", null, NAMES);
        assertEquals(3, all.size());
        assertEquals(
            LAVA_KEY,
            all.get(0)
                .getKey());

        List<TerminalFluidEntry> mod = TerminalFluidSearch
            .view(totals, "plasma", TerminalSearch.SortMode.COUNT, TerminalCategory.FLUIDS, "gregtech", null, NAMES);
        assertEquals(1, mod.size());
        assertEquals(
            PLASMA_KEY,
            mod.get(0)
                .getKey());

        List<TerminalFluidEntry> wrongCategory = TerminalFluidSearch
            .view(totals, "", TerminalSearch.SortMode.COUNT, TerminalCategory.BLOCKS, "", null, NAMES);
        assertEquals(0, wrongCategory.size());
    }

    @Test
    void modCountsAndModFilterMatchTerminalFiltersBehaviour() {
        List<TerminalFluidEntry> entries = Arrays.asList(
            new TerminalFluidEntry(WATER_KEY, 1L, "Water", "minecraft"),
            new TerminalFluidEntry(LAVA_KEY, 2L, "Lava", "minecraft"),
            new TerminalFluidEntry(PLASMA_KEY, 3L, "Plasma", "gregtech"));

        List<TerminalFilters.ModCount> counts = TerminalFluidFilters.modCounts(entries, "absent");
        assertEquals(3, counts.size());
        assertEquals(
            "minecraft",
            counts.get(0)
                .getId());
        assertEquals(
            2,
            counts.get(0)
                .getRows());
        assertEquals(
            "gregtech",
            counts.get(1)
                .getId());
        assertEquals(
            1,
            counts.get(1)
                .getRows());
        assertEquals(
            "absent",
            counts.get(2)
                .getId());
        assertEquals(
            0,
            counts.get(2)
                .getRows());

        assertEquals(
            2,
            TerminalFluidFilters.applyMod(entries, "minecraft")
                .size());
        assertEquals(
            3,
            TerminalFluidFilters.applyMod(entries, "")
                .size());
        assertEquals(
            0,
            TerminalFluidFilters.applyMod(entries, "missing")
                .size());
        assertTrue(TerminalFluidFilters.any("gregtech"));
        assertFalse(TerminalFluidFilters.any(""));
    }

    @Test
    void fluidRecencyTracksChangedKeysLikeStockRecency() {
        TerminalFluidRecency recency = new TerminalFluidRecency();
        Map<TerminalFluidKey, Long> before = new LinkedHashMap<TerminalFluidKey, Long>();
        before.put(WATER_KEY, Long.valueOf(1000L));
        before.put(LAVA_KEY, Long.valueOf(500L));
        Map<TerminalFluidKey, Long> after = new LinkedHashMap<TerminalFluidKey, Long>();
        after.put(WATER_KEY, Long.valueOf(1200L));
        after.put(LAVA_KEY, Long.valueOf(500L));
        after.put(PLASMA_KEY, Long.valueOf(100L));
        recency.markDiff(before, after);
        assertTrue(recency.of(WATER_KEY) > 0L);
        assertEquals(0L, recency.of(LAVA_KEY));
        assertTrue(recency.of(PLASMA_KEY) > 0L);

        long round = recency.nextRound();
        recency.markChanges(java.util.Collections.singletonMap(PLASMA_KEY, Long.valueOf(200L)));
        assertTrue(recency.of(PLASMA_KEY) >= round);
        recency.clear();
        assertEquals(0L, recency.of(WATER_KEY));
        assertEquals(0L, recency.of(PLASMA_KEY));
    }

    @Test
    void namesUseTheRegisteredContainerThenTheFluidTranslationThenTheRegistryName() {
        Fluid water = new Fluid("water").setUnlocalizedName("water");
        TerminalFluidKey key = TerminalFluidKey.of(water);
        Item empty = new Item().setUnlocalizedName("empty");
        Item filled = new Item().setUnlocalizedName("filled");
        FakeFluidContainers containers = new FakeFluidContainers(Arrays.asList(key));
        containers.addFixed(key, 1000L, new ItemStack(filled, 1), new ItemStack(empty, 1));
        TerminalFluidNames.Localizer localizer = new TerminalFluidNames.Localizer() {

            @Override
            public String itemName(ItemStack stack) {
                return stack.getItem() == filled ? "Water Bucket" : null;
            }

            @Override
            public String translate(String translationKey) {
                if ("fluid.steam".equals(translationKey)) {
                    return "Steam";
                }
                return translationKey;
            }
        };
        assertEquals("Water Bucket", TerminalFluidNames.nameOf(key, containers, localizer));

        Fluid steam = new Fluid("steam").setUnlocalizedName("steam");
        TerminalFluidKey steamKey = TerminalFluidKey.of(steam);
        assertEquals("Steam", TerminalFluidNames.nameOf(steamKey, containers, localizer));

        Fluid raw = new Fluid("rawfluid").setUnlocalizedName("missing");
        assertEquals("rawfluid", TerminalFluidNames.nameOf(TerminalFluidKey.of(raw), containers, localizer));
        assertEquals("?", TerminalFluidNames.nameOf(null, containers, localizer));
        assertEquals("gregtech", TerminalFluidNames.namespaceOf("gregtech:fluid"));
        assertEquals("minecraft", TerminalFluidNames.namespaceOf("minecraft:water"));
        assertEquals("", TerminalFluidNames.namespaceOf(null));
    }

    @Test
    void modIdUsesTheInjectedSource() {
        TerminalFluidKey key = TerminalFluidKey.of(new Fluid("fluid"));
        String mod = TerminalFluidNames
            .modIdOf(key, ForgeFluidContainerAccess.INSTANCE, new TerminalFluidNames.ModSource() {

                @Override
                public String modIdOf(TerminalFluidKey fluid, FluidContainerAccess access) {
                    return "gregtech";
                }
            });
        assertEquals("gregtech", mod);
        assertEquals("", TerminalFluidNames.modIdOf(null));
    }
}
