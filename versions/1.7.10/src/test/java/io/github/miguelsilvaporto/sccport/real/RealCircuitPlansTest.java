package io.github.miguelsilvaporto.sccport.real;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.craft.ToolDetail;
import io.github.miguelsilvaporto.sccport.processing.RecipeFluid;
import io.github.miguelsilvaporto.sccport.processing.RecipeIngredient;
import io.github.miguelsilvaporto.sccport.processing.TaughtRecipe;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Circuit plans from raw stock with the pack's recorded recipes plus the real CoreMod/GT
 * circuit-assembler, cutter, laser-engraver, chemical-reactor and blast-furnace recipes that
 * the recording could not carry (the old dump refused cleanroom/special recipes and unread maps).
 *
 * <p>
 * The fixture is deliberately small and explicit: one machine of each type at the voltage
 * needed by these recipes; raw stock is G4's raw stock plus the ingots/dusts/polymer and silicon
 * feedstocks consumed by the recorded component chains; water is the only fluid initially in
 * the tank. Synthetic item keys stand in for registry items absent from {@code itens.tsv}
 * (NAND Chip Array, CPU/Nano CPU wafers, the four laser lenses and the gallium-arsenide
 * crystal small part). Cleanroom requirements are not modelled by the calculator; the cleanroom
 * recipes are run on the same single-block machine tier.
 * </p>
 */
class RealCircuitPlansTest {

    private static final int[] G4_TOOL_ITEM_NUMBERS = new int[] { 93976, 93977, 15867, 93978, 15868, 93979, 15870,
        93980, 36245, 93981 };

    private static final List<String> MACHINES = Arrays.asList(
        "gregtech:gt.recipe.assembler",
        "gregtech:gt.recipe.circuitassembler",
        "gregtech:gt.recipe.cuttingsaw",
        "gregtech:gt.recipe.cutter",
        "gregtech:gt.recipe.laserengraver",
        "gregtech:gt.recipe.metalbender",
        "gregtech:gt.recipe.wiremill",
        "gregtech:gt.recipe.lathe",
        "gregtech:gt.recipe.extruder",
        "gregtech:gt.recipe.compressor",
        "gregtech:gt.recipe.macerator",
        "gregtech:gt.recipe.chemicalreactor",
        "gregtech:gt.recipe.fluidsolidifier",
        "gregtech:gt.recipe.alloysmelter",
        "gregtech:gt.recipe.extractor",
        "gregtech:gt.recipe.blastfurnace",
        "gregtech:gt.recipe.furnace",
        "gregtech:gt.recipe.hammer");

    private static RealRecipes real;
    private static Map<ItemKey, Long> stock;
    private static RecipeSource source;
    private static PlanEnvironment environment;
    private static FluidKey water;
    private static FluidKey soldering;
    private static FluidKey plastic;
    private static FluidKey epoxid;
    private static FluidKey sulfuric;
    private static FluidKey glue;
    private static FluidKey glowstone;
    private static ItemKey nandChipArray;
    private static ItemKey cpuWafer;
    private static ItemKey nanoCpuWafer;
    private static ItemKey galliumArsenideSmallPart;
    private static ItemKey lensRed;
    private static ItemKey lensOrange;
    private static ItemKey lensCyan;
    private static ItemKey lensWhite;
    private static List<TaughtRecipe> extraRecipes;

    @BeforeAll
    static void setUp() {
        assumeTrue(RealRecipes.configuredFolder() != null, "scc.real.recipes not set");
        assumeTrue(
            !RealRecipes.configuredCompleteFolder(),
            "legacy network tests require an old receitas-reais folder; scc-gravacao is covered by RealRobotRecordingTest");
        real = RealRecipes.loadConfigured();
        water = real.fluidKey("water");
        soldering = real.fluidKey("molten.solderingalloy");
        plastic = real.fluidKey("molten.plastic");
        epoxid = real.fluidKey("molten.epoxid");
        sulfuric = real.fluidKey("sulfuricacid");
        glue = real.fluidKey("glue");
        glowstone = real.fluidKey("molten.glowstone");
        nandChipArray = synthetic("fixture.nandChipArray");
        cpuWafer = synthetic("fixture.cpuWafer");
        nanoCpuWafer = synthetic("fixture.nanoCpuWafer");
        galliumArsenideSmallPart = synthetic("fixture.galliumArsenideSmallPart");
        lensRed = synthetic("fixture.lensRed");
        lensOrange = synthetic("fixture.lensOrange");
        lensCyan = synthetic("fixture.lensCyan");
        lensWhite = synthetic("fixture.lensWhite");

        extraRecipes = new ArrayList<TaughtRecipe>();
        addFluidFixtures();
        addWaferRecipes();
        addCircuitAssemblerRecipes();

        RealRecipes.Network g4 = real.network("G4");
        source = real.sourceWith(g4, extraRecipes);
        stock = new LinkedHashMap<ItemKey, Long>(g4.stock());
        // Plan from raw materials only: remove the pre-made workshop tools carried by G4.
        for (int number : G4_TOOL_ITEM_NUMBERS) {
            stock.remove(real.key(number));
        }
        put(13805, 2048); // Silicon Solar Grade (Poly SI) Dust
        put(36854, 2048); // Silicon Solar Grade (Poly SI) Ingot
        put(36856, 2048); // Gallium Arsenide Ingot
        put(36812, 2048); // Gallium Ingot
        put(4950, 2048); // Sticky Resin
        put(13817, 2048); // Soldering Alloy Ingot
        put(4899, 2048); // Polyethylene Bar
        put(18361, 2048); // Epoxid Bar
        put(18391, 2048); // Silicone Rubber Bar
        put(92013, 2048); // Raw Carbon Fibre
        put(galliumArsenideSmallPart, 2048);
        put(lensRed, 1L);
        put(lensOrange, 1L);
        put(lensCyan, 1L);
        put(lensWhite, 1L);

        PlanEnvironment.Builder builder = PlanEnvironment.builder();
        for (String machine : MACHINES) {
            long voltage = 512L;
            if ("gregtech:gt.recipe.circuitassembler".equals(machine)
                || "gregtech:gt.recipe.chemicalreactor".equals(machine)) {
                voltage = 2048L;
            } else if ("gregtech:gt.recipe.laserengraver".equals(machine)
                || "gregtech:gt.recipe.blastfurnace".equals(machine)) {
                    voltage = 128L;
                }
            builder.machine(machine, 1, voltage, true);
        }
        environment = builder.build();
        // Warm the shared recipe graph and caches before the reported measurements.
        plan(real.key(4479));
    }

    @Test
    void plansEveryCraftableCircuitFromRawMaterialsAndPassesPlanChecker() {
        int[] circuits = new int[] { 4479, 4480, 4466, 4469, 4326, 4328, 4327, 4838, 4841 };
        String[] names = new String[] { "Vacuum Tube (ULV)", "NAND Chip (ULV)", "Electronic Circuit (LV)",
            "Microprocessor (LV)", "Good Electronic Circuit (MV)", "Good Integrated Circuit (MV)",
            "Integrated Processor (MV)", "Advanced Circuit (HV)", "Nano Processor (HV)" };
        for (int i = 0; i < circuits.length; i++) {
            long start = System.nanoTime();
            CraftPlan plan = plan(real.key(circuits[i]));
            double milliseconds = (System.nanoTime() - start) / 1_000_000.0D;
            String label = names[i];
            assertTrue(
                plan.isPossible(),
                label + " missing=" + plan.getMissingItems() + " fluids=" + plan.getMissingFluids());
            assertFalse(plan.isLimitReached(), label);
            assertTrue(
                plan.getMissingItems()
                    .isEmpty(),
                label);
            assertTrue(
                plan.getMissingFluids()
                    .isEmpty(),
                label);
            String checker = PlanChecker
                .check(plan, 1L, new LinkedHashMap<ItemKey, Long>(stock), new WaterStore(), environment);
            assertNull(checker, label + ": " + checker);
            System.out.println(tableRow(label, plan, milliseconds));
        }
    }

    @Test
    void registryOnlyCircuitItemsHaveNoRecipeInThePackData() {
        // These registered circuit items exist in the item table but no recorded recipe and no
        // CoreMod/GT recipe produces them: they cannot be planned from raw materials.
        int[] orphanCircuits = new int[] { 4470, 4842, 4468, 4840 };
        String[] names = new String[] { "Basic Electronic Circuit (LV tooltip)",
            "Advanced Integrated Circuit (HV tooltip)", "Integrated Logic Circuit (legacy)",
            "Processor Assembly (legacy)" };
        for (int i = 0; i < orphanCircuits.length; i++) {
            ItemKey key = real.key(orphanCircuits[i]);
            assertTrue(
                source.recipesFor(key)
                    .isEmpty(),
                names[i] + " unexpectedly gained a recipe");
            CraftPlan plan = plan(key);
            assertFalse(plan.isPossible(), names[i]);
            assertTrue(
                plan.getMissingItems()
                    .containsKey(key),
                names[i] + " should report itself missing: " + plan.getMissingItems());
        }
    }

    @Test
    void comparesChosenToolMaterialWithAlternativesOnVacuumTube() {
        CraftPlan baseline = plan(real.key(4479));
        Map<String, String> chosen = handToolMaterials(baseline);
        assertEquals("TinAlloy", chosen.get("Hammer"), String.valueOf(chosen));
        assertEquals("TinAlloy", chosen.get("File"), String.valueOf(chosen));
        assertEquals("Gold", chosen.get("Screwdriver"), String.valueOf(chosen));
        assertEquals("Steel", chosen.get("Wire Cutter"), String.valueOf(chosen));
        assertEquals("Steel", chosen.get("Saw"), String.valueOf(chosen));

        Map<ItemKey, Long> ampleSteel = new LinkedHashMap<ItemKey, Long>(stock);
        ampleSteel.put(real.key(1575), Long.valueOf(100_000L * 100L));
        CraftPlan steelPlan = plan(real.key(4479), ampleSteel);
        assertTrue(steelPlan.isPossible());
        Map<String, String> steelTools = handToolMaterials(steelPlan);
        assertEquals("Steel", steelTools.get("File"), "an abundant steel stock lets the File use steel");
        assertEquals("TinAlloy", steelTools.get("Hammer"));

        Map<ItemKey, Long> ampleAluminium = new LinkedHashMap<ItemKey, Long>(stock);
        ampleAluminium.put(real.key(4902), Long.valueOf(100_000L * 100L));
        CraftPlan aluminiumPlan = plan(real.key(4479), ampleAluminium);
        assertTrue(aluminiumPlan.isPossible());
        Map<String, String> aluminiumTools = handToolMaterials(aluminiumPlan);
        assertEquals("Aluminium", aluminiumTools.get("Screwdriver"), "aluminium becomes the cheaper screwdriver");
        assertEquals("Aluminium", aluminiumTools.get("Wire Cutter"));
        assertEquals("Aluminium", aluminiumTools.get("Saw"));
        assertEquals("TinAlloy", aluminiumTools.get("Hammer"), "the hammer still prefers tin alloy");
    }

    private static String tableRow(String label, CraftPlan plan, double milliseconds) {
        Set<String> machines = new TreeSet<String>();
        boolean table = false;
        long ticks = 0L;
        for (CraftStep step : plan.getSteps()) {
            CraftRecipe recipe = step.getRecipe();
            if (recipe.isMachineRecipe()) {
                machines.add(recipe.getMachineType());
                int duration = recipe.getDurationTicks() > 0 ? recipe.getDurationTicks()
                    : PlanEnvironment.DEFAULT_MACHINE_TICKS;
                ticks += (long) duration * step.getTimes();
            } else {
                table = true;
                ticks += (long) PlanEnvironment.DEFAULT_TABLE_TICKS * step.getTimes();
            }
        }
        StringBuilder tools = new StringBuilder();
        int kept = 0;
        for (ToolDetail detail : plan.getToolDetails()) {
            if (detail.getToolsCrafted() + detail.getToolsTaken() <= 0L) {
                continue;
            }
            String display = displayName(detail.getTool());
            if (detail.getMaterial() == null) {
                kept++;
                continue;
            }
            if (tools.length() > 0) {
                tools.append(", ");
            }
            tools.append(display)
                .append('(')
                .append(detail.getMaterial())
                .append(detail.getToolsCrafted() > 0L ? ", made" : ", stock")
                .append(')');
        }
        if (kept > 0) {
            if (tools.length() > 0) {
                tools.append(", ");
            }
            tools.append(kept)
                .append(" kept moulds/shapes");
        }
        StringBuilder machineText = new StringBuilder();
        for (String machine : machines) {
            if (machineText.length() > 0) {
                machineText.append(", ");
            }
            machineText.append(machine.replace("gregtech:gt.recipe.", ""));
        }
        if (table) {
            if (machineText.length() > 0) {
                machineText.append(", ");
            }
            machineText.append("table");
        }
        return String.format(
            java.util.Locale.ROOT,
            "CIRCUIT %s | steps=%d | tools=[%s] | machines=[%s] | material=%.6f | ticks=%d | ms=%.2f",
            label,
            plan.getSteps()
                .size(),
            tools,
            machineText,
            plan.getMaterialCost(),
            ticks,
            milliseconds);
    }

    private static Map<String, String> handToolMaterials(CraftPlan plan) {
        Map<String, String> materials = new LinkedHashMap<String, String>();
        for (ToolDetail detail : plan.getToolDetails()) {
            if (detail.getMaterial() != null && detail.getToolsCrafted() + detail.getToolsTaken() > 0L) {
                materials.put(displayName(detail.getTool()), detail.getMaterial());
            }
        }
        return materials;
    }

    private static String displayName(ItemKey key) {
        return key == null ? "?"
            : key.toStack(1)
                .getDisplayName();
    }

    private static CraftPlan plan(ItemKey target) {
        return plan(target, stock);
    }

    private static CraftPlan plan(ItemKey target, Map<ItemKey, Long> givenStock) {
        return CraftPlanner.plan(
            target.toStack(1),
            1L,
            givenStock,
            source,
            new WaterStore(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            new LinkedHashMap<ItemKey, Long>(givenStock),
            Collections.<ItemKey>emptySet(),
            new LinkedHashSet<String>(MACHINES),
            RecipeChoices.NONE,
            environment,
            null);
    }

    private static void put(int number, long amount) {
        stock.put(real.key(number), Long.valueOf(amount));
    }

    private static void put(ItemKey key, long amount) {
        stock.put(key, Long.valueOf(amount));
    }

    private static ItemKey synthetic(String name) {
        Item item = new Item();
        item.setUnlocalizedName(name);
        return ItemKey.of(new ItemStack(item, 1, 0));
    }

    private static void addFluidFixtures() {
        // Fluid-only melting/chemical fixtures: the recording has no fluid-only output column.
        extra(
            "fx:melt:solder",
            "gregtech:gt.recipe.extractor",
            null,
            0,
            items(ing(13817, 1)),
            null,
            fluids(rf(soldering, 144)),
            32,
            100);
        extra(
            "fx:melt:plastic",
            "gregtech:gt.recipe.extractor",
            null,
            0,
            items(ing(4899, 1)),
            null,
            fluids(rf(plastic, 144)),
            32,
            100);
        extra(
            "fx:melt:epoxid",
            "gregtech:gt.recipe.extractor",
            null,
            0,
            items(ing(18361, 1)),
            null,
            fluids(rf(epoxid, 144)),
            32,
            100);
        extra(
            "fx:melt:steel",
            "gregtech:gt.recipe.extractor",
            null,
            0,
            items(ing(1575, 1)),
            null,
            fluids(rf(real.fluidKey("molten.steel"), 144)),
            32,
            100);
        extra(
            "fx:melt:brass",
            "gregtech:gt.recipe.extractor",
            null,
            0,
            items(ing(13451, 1)),
            null,
            fluids(rf(real.fluidKey("molten.brass"), 144)),
            32,
            100);
        extra(
            "fx:melt:redstone",
            "gregtech:gt.recipe.extractor",
            null,
            0,
            items(ing(34, 1)),
            null,
            fluids(rf(real.fluidKey("molten.redstone"), 144)),
            32,
            100);
        extra(
            "fx:melt:redalloy",
            "gregtech:gt.recipe.extractor",
            null,
            0,
            items(ing(36838, 1)),
            null,
            fluids(rf(real.fluidKey("molten.redalloy"), 144)),
            32,
            100);
        extra(
            "fx:sulfuric",
            "gregtech:gt.recipe.chemicalreactor",
            null,
            0,
            items(ing(11892, 1)),
            fluids(rf(water, 1000)),
            fluids(rf(sulfuric, 1000)),
            32,
            200);
        extra(
            "fx:glue",
            "gregtech:gt.recipe.chemicalreactor",
            null,
            0,
            items(ing(4950, 1)),
            null,
            fluids(rf(glue, 144)),
            32,
            100);
        extra(
            "fx:melt:glowstone",
            "gregtech:gt.recipe.extractor",
            null,
            0,
            items(ing(401, 1)),
            null,
            fluids(rf(glowstone, 576)),
            32,
            100);
    }

    private static void addWaferRecipes() {
        // GT BlastFurnaceRecipes: 32 SiliconSG dust + gallium arsenide part + circuit 2 -> boule.
        extra(
            "fx:boule",
            "gregtech:gt.recipe.blastfurnace",
            real.key(93496),
            1,
            items(ing(13805, 32), ing(galliumArsenideSmallPart, 1)),
            null,
            null,
            real.key(5248),
            128,
            9000);
        // GT CuttingRecipes: boule -> 16 wafers (water variant).
        extra(
            "fx:wafer",
            "gregtech:gt.recipe.cutter",
            real.key(4936),
            16,
            items(ing(93496, 1)),
            fluids(rf(water, 40)),
            null,
            32,
            800);
        // GT LaserEngraverRecipes: silicon wafer + coloured lens (kept tool) -> patterned wafer.
        extraTool(
            "fx:wafer:simple_soc",
            "gregtech:gt.recipe.laserengraver",
            real.key(93470),
            1,
            items(ing(4936, 1)),
            tool(lensOrange),
            null,
            300,
            64);
        extraTool(
            "fx:wafer:ilc",
            "gregtech:gt.recipe.laserengraver",
            real.key(93468),
            1,
            items(ing(4936, 1)),
            tool(lensRed),
            null,
            1200,
            128);
        extraTool(
            "fx:wafer:ram",
            "gregtech:gt.recipe.laserengraver",
            real.key(93469),
            1,
            items(ing(4936, 1)),
            tool(lensCyan),
            null,
            1200,
            128);
        extraTool(
            "fx:wafer:cpu",
            "gregtech:gt.recipe.laserengraver",
            cpuWafer,
            1,
            items(ing(4936, 1)),
            tool(lensWhite),
            null,
            1200,
            128);
        // CoreMod ChemicalReactorRecipes: CPU wafer + 16 carbon fibre + 576 molten glowstone.
        extra(
            "fx:wafer:nano",
            "gregtech:gt.recipe.chemicalreactor",
            nanoCpuWafer,
            1,
            items(ing(cpuWafer, 1), ing(92013, 16)),
            fluids(rf(glowstone, 576)),
            null,
            1920,
            1200);
        // CoreMod CuttingMachineRecipes: patterned wafer -> chips in the Cutting Machine.
        extra(
            "fx:chip:simple_soc",
            "gregtech:gt.recipe.cutter",
            real.key(92794),
            6,
            items(ing(93470, 1)),
            null,
            null,
            64,
            900);
        extra(
            "fx:chip:ilc",
            "gregtech:gt.recipe.cutter",
            real.key(92779),
            8,
            items(ing(93468, 1)),
            null,
            null,
            64,
            900);
        extra(
            "fx:chip:ram",
            "gregtech:gt.recipe.cutter",
            real.key(92781),
            32,
            items(ing(93469, 1)),
            null,
            null,
            96,
            900);
        extra(
            "fx:chip:cpu",
            "gregtech:gt.recipe.cutter",
            real.key(92787),
            8,
            items(ing(cpuWafer, 1)),
            null,
            null,
            128,
            900);
        extra(
            "fx:chip:nano",
            "gregtech:gt.recipe.cutter",
            real.key(92803),
            8,
            items(ing(nanoCpuWafer, 1)),
            null,
            null,
            512,
            900);
        // CoreMod CuttingMachineRecipes: NandChipArray -> 8 NAND Chips with circuit 1.
        extra(
            "fx:chip:nand",
            "gregtech:gt.recipe.cutter",
            real.key(4480),
            8,
            items(ing(nandChipArray, 1)),
            null,
            null,
            real.key(5246),
            512,
            100);
    }

    private static void addCircuitAssemblerRecipes() {
        // CoreMod CircuitAssemblerRecipes. Soldering fluid is the tin/lead/soldering substitute
        // used by the pack; durations and EU/t are the CoreMod values.
        extra(
            "fx:circuit:nand_array",
            "gregtech:gt.recipe.circuitassembler",
            nandChipArray,
            1,
            items(ing(4959, 1), ing(92794, 1), ing(4961, 1), ing(4463, 1)),
            fluids(rf(soldering, 18)),
            null,
            128,
            150);
        extra(
            "fx:circuit:ic2_vacuum",
            "gregtech:gt.recipe.circuitassembler",
            real.key(4466),
            1,
            items(ing(4949, 1), ing(4951, 2), ing(4939, 2), ing(4479, 2)),
            fluids(rf(soldering, 72)),
            null,
            16,
            200);
        extra(
            "fx:circuit:ic2_ilc",
            "gregtech:gt.recipe.circuitassembler",
            real.key(4466),
            1,
            items(ing(4949, 1), ing(92779, 1), ing(4951, 2), ing(4465, 2), ing(4462, 2), ing(37380, 2)),
            fluids(rf(soldering, 72)),
            null,
            16,
            200);
        extra(
            "fx:circuit:good_electronic",
            "gregtech:gt.recipe.circuitassembler",
            real.key(4326),
            1,
            items(ing(4959, 1), ing(4466, 2), ing(4465, 2), ing(4777, 2)),
            fluids(rf(soldering, 72)),
            null,
            32,
            300);
        extra(
            "fx:circuit:good_integrated",
            "gregtech:gt.recipe.circuitassembler",
            real.key(4328),
            1,
            items(ing(4959, 1), ing(4466, 2), ing(4951, 4), ing(4465, 4), ing(40247, 4), ing(14945, 4)),
            fluids(rf(soldering, 72)),
            null,
            24,
            400);
        extra(
            "fx:circuit:advanced_circuit",
            "gregtech:gt.recipe.circuitassembler",
            real.key(4838),
            1,
            items(ing(4328, 1), ing(92779, 2), ing(92781, 2), ing(47772, 4), ing(6317, 8), ing(37412, 8)),
            fluids(rf(soldering, 72)),
            null,
            32,
            800);
        extra(
            "fx:circuit:microprocessor",
            "gregtech:gt.recipe.circuitassembler",
            real.key(4469),
            2,
            items(ing(86454, 1), ing(92787, 1), ing(4951, 2), ing(90996, 2), ing(47772, 2), ing(4462, 2)),
            fluids(rf(soldering, 72)),
            null,
            64,
            200);
        extra(
            "fx:circuit:processor",
            "gregtech:gt.recipe.circuitassembler",
            real.key(4327),
            1,
            items(ing(86454, 1), ing(92787, 1), ing(4951, 4), ing(90996, 4), ing(47772, 4), ing(6313, 4)),
            fluids(rf(soldering, 72)),
            null,
            64,
            200);
        extra(
            "fx:circuit:nanoprocessor",
            "gregtech:gt.recipe.circuitassembler",
            real.key(4841),
            1,
            items(ing(86456, 1), ing(92803, 1), ing(90997, 8), ing(90999, 8), ing(90998, 8), ing(6317, 8)),
            fluids(rf(soldering, 72)),
            null,
            600,
            200);
    }

    private static void extra(String id, String machine, ItemKey output, int count, List<RecipeIngredient> ingredients,
        List<RecipeFluid> fluidIn, List<RecipeFluid> fluidOut, int eut, int duration) {
        extra(id, machine, output, count, ingredients, fluidIn, fluidOut, null, eut, duration);
    }

    private static void extra(String id, String machine, ItemKey output, int count, List<RecipeIngredient> ingredients,
        List<RecipeFluid> fluidIn, List<RecipeFluid> fluidOut, ItemKey circuit, int eut, int duration) {
        extraRecipes.add(
            new TaughtRecipe(
                id,
                machine,
                output,
                count,
                ingredients,
                fluidIn,
                null,
                fluidOut,
                false,
                circuit,
                null,
                eut,
                duration));
    }

    private static void extraTool(String id, String machine, ItemKey output, int count,
        List<RecipeIngredient> ingredients, RecipeIngredient lens, List<RecipeFluid> fluidOut, int duration, int eut) {
        List<RecipeIngredient> all = new ArrayList<RecipeIngredient>(ingredients);
        all.add(lens);
        extra(id, machine, output, count, all, null, fluidOut, null, eut, duration);
    }

    private static RecipeIngredient ing(int number, int count) {
        return new RecipeIngredient(real.key(number), count, false);
    }

    private static RecipeIngredient ing(ItemKey key, int count) {
        return new RecipeIngredient(key, count, false);
    }

    private static RecipeIngredient tool(ItemKey key) {
        return new RecipeIngredient(key, 1, true);
    }

    private static RecipeFluid rf(FluidKey fluid, int amount) {
        return new RecipeFluid(fluid, amount);
    }

    private static List<RecipeIngredient> items(RecipeIngredient... ingredients) {
        List<RecipeIngredient> list = new ArrayList<RecipeIngredient>();
        Collections.addAll(list, ingredients);
        return list;
    }

    private static List<RecipeFluid> fluids(RecipeFluid... fluids) {
        List<RecipeFluid> list = new ArrayList<RecipeFluid>();
        Collections.addAll(list, fluids);
        return list;
    }

    /** Raw stock starts with water; the melting fixtures produce every other fluid. */
    private static final class WaterStore implements FluidStore {

        private long stored = 1_000_000L;

        @Override
        public long getAmount(FluidKey fluid) {
            return fluid != null && fluid.equals(water) ? stored : 0L;
        }

        @Override
        public long drain(FluidKey fluid, long amount, boolean simulate) {
            if (fluid == null || !fluid.equals(water) || amount <= 0L) {
                return 0L;
            }
            long taken = Math.min(amount, stored);
            if (!simulate) {
                stored -= taken;
            }
            return taken;
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            return 0L;
        }
    }
}
