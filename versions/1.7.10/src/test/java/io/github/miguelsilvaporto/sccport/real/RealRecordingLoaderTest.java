package io.github.miguelsilvaporto.sccport.real;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipe;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeIndex;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Checks the extended complete-recording format written by the server robot. */
class RealRecordingLoaderTest {

    private static final class WaterStore implements FluidStore {

        private final Map<FluidKey, Long> amounts = new LinkedHashMap<FluidKey, Long>();

        WaterStore(FluidKey water, long amount) {
            amounts.put(water, Long.valueOf(amount));
        }

        @Override
        public long getAmount(FluidKey fluid) {
            Long value = amounts.get(fluid);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public long drain(FluidKey fluid, long amount, boolean simulate) {
            Long value = amounts.get(fluid);
            if (value == null || amount <= 0L) {
                return 0L;
            }
            long taken = Math.min(amount, value.longValue());
            if (!simulate) {
                amounts.put(fluid, Long.valueOf(value.longValue() - taken));
            }
            return taken;
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            return 0L;
        }
    }

    @Test
    void loadsModelsEnvironmentStockAndPlanResults() throws IOException {
        Path folder = Files.createTempDirectory("scc-recording-test");
        String[] items = new String[] { "0\tfixture:raw\t0\tnull\tRaw Dust\t0/false/64\t\tjava.lang.Object\t0\t0\t-\t0",
            "1\tfixture:out\t0\tnull\tTable Out\t0/false/64\t\tjava.lang.Object\t0\t0\t-\t0",
            "2\tfixture:part\t0\tnull\tPart\t0/false/64\t\tjava.lang.Object\t0\t0\t-\t0",
            "3\tfixture:done\t0\tnull\tDone\t0/false/64\t\tjava.lang.Object\t0\t0\t-\t0",
            "4\tfixture:tank\t0\tnull\tTank\t0/false/1\t\tjava.lang.Object\t1\t1000\t-\t0" };
        writePlain(folder.resolve("itens.tsv"), String.join("\n", items) + "\n");
        writeGzip(folder.resolve("receitas.tsv.gz"), "mesa\t1*1\t2*1\t\t\t\tfixture:table-id\t\n");
        writeGzip(
            folder.resolve("modelos.tsv.gz"),
            "fixture:machine\tfixture.map\t7\t0\t100\t32\t5\t-\t3*1*10000\twater*1000*10000\tI:-1:2*1\t-1:water*1000\n");
        writePlain(folder.resolve("estoque.tsv"), "0\t100000\n2\t5\n");
        writePlain(folder.resolve("maquinas.tsv"), "HV\tfixture:machine\t32\t1\n");
        writePlain(folder.resolve("circuitos.tsv"), "circuito\tFixture (HV)\t1\t1\tHV\tHV\n");
        writePlain(
            folder.resolve("planos.tsv"),
            "resultado\tFixture (HV)\tpossivel\t1\tpassos\t1\n"
                + "passo\tFixture (HV)\t0\t1\t1\t1\tmesa\tfixture:table-id\n");
        writePlain(folder.resolve("oredict.tsv"), "dustFixture\t0*1\n");
        writePlain(folder.resolve("formato.tsv"), "versao\t2\n");

        RealRecipes real = RealRecipes.load(folder);
        assertTrue(real.completeRecording());
        assertEquals(1, real.recordedModelCount());
        assertEquals(Arrays.asList("HV"), real.recordedAges());
        assertEquals(Arrays.asList("fixture:machine"), real.machineTypesForAge("HV"));

        MachineRecipeIndex index = real.recordedModelsFor(Collections.singletonList("fixture:machine"));
        assertEquals(
            1,
            index.models()
                .size());
        MachineRecipe model = index.models()
            .get(0);
        assertEquals("fixture:machine", model.machineType());
        assertEquals("fixture.map", model.mapName());
        assertEquals(7, model.ordinal());
        assertFalse(model.hidden());
        assertEquals(100, model.duration());
        assertEquals(32, model.euT());
        assertEquals(5, model.specialValue());
        assertNull(model.specialItem());
        assertEquals(1, model.itemInputCount());
        assertEquals(
            real.key(2),
            model.itemInput(0)
                .item(0));
        assertEquals(
            1,
            model.itemInput(0)
                .count(0));
        assertFalse(
            model.itemInput(0)
                .tool());
        assertEquals(
            -1,
            model.itemInput(0)
                .slot());
        assertEquals(1, model.fluidInputCount());
        assertEquals(
            real.fluidKey("water"),
            model.fluidInput(0)
                .fluid(0));
        assertEquals(
            1000,
            model.fluidInput(0)
                .amount(0));
        assertEquals(1, model.itemOutputCount());
        assertEquals(
            real.key(3),
            model.itemOutput(0)
                .item());
        assertEquals(
            10000,
            model.itemOutput(0)
                .chance());
        assertEquals(1, model.fluidOutputCount());
        assertEquals(
            real.fluidKey("water"),
            model.fluidOutput(0)
                .fluid());
        assertEquals(
            1000,
            model.fluidOutput(0)
                .amount());
        assertEquals(
            10000,
            model.fluidOutput(0)
                .chance());

        PlanEnvironment environment = real.environmentForAge("HV");
        assertNotNull(environment.machineTiming("fixture:machine", 100, 32));
        assertNull(environment.machineTiming("fixture:machine", 100, 64));
        assertEquals(
            1000,
            ((net.minecraftforge.fluids.IFluidContainerItem) real.stack(4)
                .getItem()).getCapacity(real.stack(4)));

        Map<ItemKey, Long> stock = real.recordedStock();
        assertEquals(Long.valueOf(100000L), stock.get(real.key(0)));
        assertEquals(Long.valueOf(5L), stock.get(real.key(2)));
        assertEquals(
            Integer.valueOf(0),
            real.recordedStockNumbers()
                .get(real.key(0)));
        Map<String, List<net.minecraft.item.ItemStack>> ore = real.recordedOreDictionary();
        assertEquals(1, ore.size());
        assertEquals(
            real.key(0),
            ItemKey.of(
                ore.get("dustFixture")
                    .get(0)));
        assertEquals(
            1,
            ore.get("dustFixture")
                .get(0).stackSize);

        RecipeSource source = real.sourceForMachines(real.machineTypesForAge("HV"));
        CraftPlan tablePlan = CraftPlanner.plan(
            real.stack(1),
            1L,
            new LinkedHashMap<ItemKey, Long>(stock),
            source,
            new WaterStore(real.fluidKey("water"), 0L),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            new LinkedHashMap<ItemKey, Long>(stock),
            Collections.<ItemKey>emptySet(),
            new LinkedHashSet<String>(Collections.singletonList("fixture:machine")),
            RecipeChoices.NONE,
            environment,
            null);
        assertTrue(tablePlan.isPossible(), "missing=" + tablePlan.getMissingItems());
        assertEquals(
            1,
            tablePlan.getSteps()
                .size());
        assertEquals(
            "fixture:table-id",
            tablePlan.getSteps()
                .get(0)
                .getRecipe()
                .getId());

        CraftPlan machinePlan = CraftPlanner.plan(
            real.stack(3),
            1L,
            new LinkedHashMap<ItemKey, Long>(stock),
            source,
            new WaterStore(real.fluidKey("water"), 1000L),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            new LinkedHashMap<ItemKey, Long>(stock),
            Collections.<ItemKey>emptySet(),
            new LinkedHashSet<String>(Collections.singletonList("fixture:machine")),
            RecipeChoices.NONE,
            environment,
            null);
        assertTrue(machinePlan.isPossible(), "missing=" + machinePlan.getMissingItems());
        assertEquals(
            1,
            machinePlan.getSteps()
                .size());
        assertEquals(
            "fixture:machine",
            machinePlan.getSteps()
                .get(0)
                .getRecipe()
                .getMachineType());

        List<RealRecipes.RecordedPlan> plans = real.recordedPlans();
        assertEquals(1, plans.size());
        assertEquals("Fixture (HV)", plans.get(0).label);
        assertEquals(1, plans.get(0).targetNumber);
        assertEquals("HV", plans.get(0).environmentAge);
        List<RealRecipes.RecordedPlanResult> results = real.recordedPlanResults();
        assertEquals(1, results.size());
        assertTrue(results.get(0).possible);
        assertEquals(1, results.get(0).stepCount);
        assertEquals("fixture:table-id", results.get(0).steps.get(0).recipeId);
    }

    private static void writePlain(Path path, String text) throws IOException {
        BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8);
        try {
            writer.write(text);
        } finally {
            writer.close();
        }
    }

    private static void writeGzip(Path path, String text) throws IOException {
        BufferedWriter writer = new BufferedWriter(
            new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(path)), StandardCharsets.UTF_8));
        try {
            writer.write(text);
        } finally {
            writer.close();
        }
    }
}
