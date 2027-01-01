package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeFlow;
import io.github.miguelsilvaporto.sccport.craft.RecipeIdentity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Flow options model, draft templates, identity and NBT round-trips. */
class FlowCoreTest {

    private static RecipeFlow flow(List<RecipeFlow.Route> routes, List<Integer> fluidTargets, int waveDelay,
        boolean waitEmpty, int maxWait, int resultFrom, int rsOut, int rsIn, int energy, int batch, int priority,
        int cycle, String name, ItemKey icon) {
        return new RecipeFlow(
            routes,
            fluidTargets,
            waveDelay,
            waitEmpty,
            maxWait,
            resultFrom,
            rsOut,
            rsIn,
            energy,
            batch,
            priority,
            cycle,
            name,
            icon);
    }

    @Test
    void clampsEveryFieldAndRoundTripsEncodeDecodeAndNbt() {
        Item iconItem = item("flow_icon");
        ItemKey icon = key(iconItem);
        List<RecipeFlow.Route> routes = new ArrayList<RecipeFlow.Route>();
        for (int i = 0; i < 25; i++) {
            routes.add(new RecipeFlow.Route(99, 999, 9));
        }
        routes.set(0, new RecipeFlow.Route(-50, -40, -3));
        routes.set(1, new RecipeFlow.Route(-1, 256, 3));
        RecipeFlow flow = flow(
            routes,
            Arrays.asList(Integer.valueOf(99), Integer.valueOf(-5), Integer.valueOf(1)),
            99999,
            true,
            99999,
            99,
            9,
            -5,
            2_000_000_000,
            99,
            99,
            99999,
            "  a\tb\ncdefghijklmnopqrstuvwxyz0123456789  ",
            icon);
        assertEquals(
            RecipeFlow.MAX_INPUTS,
            flow.routes()
                .size());
        assertEquals(
            1,
            flow.fluidTargets()
                .size(),
            "the second target clamps to zero and is trimmed, and there are only two fluids");
        assertEquals(16, flow.fluidTarget(0));
        assertEquals(0, flow.fluidTarget(2));
        assertEquals(
            0,
            flow.route(0)
                .target());
        assertEquals(
            -1,
            flow.route(0)
                .slot());
        assertEquals(
            0,
            flow.route(0)
                .wave());
        assertEquals(
            RecipeFlow.TARGET_SPREAD,
            flow.route(1)
                .target());
        assertEquals(
            255,
            flow.route(1)
                .slot());
        assertEquals(
            3,
            flow.route(1)
                .wave());
        assertEquals(16, flow.fluidTarget(0));
        assertEquals(0, flow.fluidTarget(1));
        assertEquals(0, flow.fluidTarget(5));
        assertEquals(RecipeFlow.MAX_DELAY, flow.waveDelay());
        assertTrue(flow.waitEmpty());
        assertEquals(RecipeFlow.MAX_MAX_WAIT, flow.maxWait());
        assertEquals(RecipeFlow.MAX_PORTS, flow.resultFrom());
        assertEquals(RecipeFlow.RS_OUT_HOLD, flow.redstoneOut());
        assertEquals(RecipeFlow.RS_IN_IGNORE, flow.redstoneIn());
        assertEquals(RecipeFlow.MAX_ENERGY, flow.energy());
        assertEquals(RecipeFlow.MAX_BATCH, flow.batch());
        assertEquals(RecipeFlow.MAX_PRIORITY, flow.priority());
        assertEquals(RecipeFlow.MAX_DELAY, flow.cycle());
        assertEquals(
            RecipeFlow.MAX_NAME,
            flow.name()
                .length());
        assertFalse(
            flow.name()
                .contains("\t"));
        assertFalse(
            flow.name()
                .contains("\n"));
        assertEquals(icon, flow.icon());
        assertTrue(flow.waves());
        assertTrue(flow.locks());
        assertEquals(64, flow.batchCap());

        String encoded = flow.encode();
        assertFalse(encoded.isEmpty());
        RecipeFlow decoded = RecipeFlow.decode(encoded);
        assertEquals(flow.routed(), decoded.routed());
        assertEquals(flow.waveDelay(), decoded.waveDelay());
        assertEquals(flow.waitEmpty(), decoded.waitEmpty());
        assertEquals(flow.maxWait(), decoded.maxWait());
        assertEquals(flow.resultFrom(), decoded.resultFrom());
        assertEquals(flow.redstoneOut(), decoded.redstoneOut());
        assertEquals(flow.redstoneIn(), decoded.redstoneIn());
        assertEquals(flow.energy(), decoded.energy());
        assertEquals(flow.batch(), decoded.batch());
        assertEquals(flow.priority(), decoded.priority());
        assertEquals(flow.cycle(), decoded.cycle());
        assertEquals(flow.name(), decoded.name());
        assertEquals(flow.icon(), decoded.icon());
        assertEquals(flow.routes(), decoded.routes());
        assertEquals(flow.fluidTargets(), decoded.fluidTargets());

        NBTTagCompound tag = flow.writeToNBT();
        RecipeFlow fromNbt = RecipeFlow.readFromNBT(tag);
        assertEquals(flow.routes(), fromNbt.routes());
        assertEquals(flow.fluidTargets(), fromNbt.fluidTargets());
        assertEquals(flow.waveDelay(), fromNbt.waveDelay());
        assertEquals(flow.waitEmpty(), fromNbt.waitEmpty());
        assertEquals(flow.maxWait(), fromNbt.maxWait());
        assertEquals(flow.resultFrom(), fromNbt.resultFrom());
        assertEquals(flow.redstoneOut(), fromNbt.redstoneOut());
        assertEquals(flow.redstoneIn(), fromNbt.redstoneIn());
        assertEquals(flow.energy(), fromNbt.energy());
        assertEquals(flow.batch(), fromNbt.batch());
        assertEquals(flow.priority(), fromNbt.priority());
        assertEquals(flow.cycle(), fromNbt.cycle());
        assertEquals(flow.name(), fromNbt.name());
        assertEquals(flow.icon(), fromNbt.icon());
        assertEquals(flow, fromNbt);
        assertEquals(flow.hashCode(), fromNbt.hashCode());

        RecipeFlow garbage = RecipeFlow
            .decode("t=5::99;f=99;d=-5;e=1;m=-1;o=-2;ro=99;ri=-9;en=-1;b=999;p=-99;c=-1;n=bad%ZZ;i=not-base64");
        assertTrue(garbage.waveDelay() >= 0);
        assertTrue(garbage.redstoneOut() <= RecipeFlow.RS_OUT_HOLD);
        assertTrue(garbage.priority() >= -RecipeFlow.MAX_PRIORITY);
        assertNull(garbage.icon());
        assertEquals(RecipeFlow.NONE, RecipeFlow.decode(null));
        assertEquals(RecipeFlow.NONE, RecipeFlow.decode(""));
        assertTrue(RecipeFlow.NONE.isDefault());
        assertFalse(RecipeFlow.NONE.routed());
        assertFalse(RecipeFlow.NONE.locks());
    }

    @Test
    void routesAndFluidsClampIndividuallyAndRemapSurvivingSlots() {
        RecipeFlow.Route route = new RecipeFlow.Route(99, 999, 9);
        assertEquals(16, route.target());
        assertEquals(255, route.slot());
        assertEquals(3, route.wave());
        assertFalse(route.isDefault());
        RecipeFlow.Route decoded = RecipeFlow.Route.decode(route.encode());
        assertEquals(route, decoded);
        RecipeFlow.Route negative = RecipeFlow.Route.decode("s:-5:-1");
        assertEquals(RecipeFlow.TARGET_SPREAD, negative.target());
        assertEquals(-1, negative.slot());
        assertEquals(0, negative.wave());

        List<RecipeFlow.Route> routes = Arrays
            .asList(new RecipeFlow.Route(1, 2, 0), new RecipeFlow.Route(0, -1, 0), new RecipeFlow.Route(3, 4, 1));
        RecipeFlow original = flow(
            routes,
            Arrays.asList(Integer.valueOf(2), Integer.valueOf(5)),
            100,
            true,
            50,
            4,
            RecipeFlow.RS_OUT_PULSE,
            RecipeFlow.RS_IN_HIGH,
            1000,
            3,
            2,
            40,
            "remap",
            key(item("remap_icon")));
        RecipeFlow remapped = original
            .remap(Arrays.asList(Integer.valueOf(0), Integer.valueOf(2)), Arrays.asList(Integer.valueOf(1)));
        assertEquals(
            2,
            remapped.routes()
                .size());
        assertEquals(new RecipeFlow.Route(1, 2, 0), remapped.route(0));
        assertEquals(new RecipeFlow.Route(3, 4, 1), remapped.route(1));
        assertEquals(
            1,
            remapped.fluidTargets()
                .size());
        assertEquals(5, remapped.fluidTarget(0));
        assertEquals(0, remapped.fluidTarget(1));
        assertEquals(original.waveDelay(), remapped.waveDelay());
        assertEquals(original.batch(), remapped.batch());
        assertEquals(original.priority(), remapped.priority());
        assertEquals(original.name(), remapped.name());
        assertEquals(original.icon(), remapped.icon());
    }

    @Test
    void draftTemplatesOnlyTouchUsedInputsAndResetKeepsNameAndIcon() {
        Item icon = item("draft_icon");
        boolean[] used = { true, false, true, true, false };
        CustomFlowDraft draft = new CustomFlowDraft();
        assertFalse(draft.anySet(used));
        draft.name = "keep me";
        draft.icon = key(icon);
        draft.priority = 4;
        draft.apply("fusion", used);
        assertEquals(RecipeFlow.TARGET_SPREAD, draft.target[2]);
        assertEquals(RecipeFlow.TARGET_SPREAD, draft.target[3]);
        assertEquals(RecipeFlow.TARGET_MACHINE, draft.target[0]);
        assertEquals(RecipeFlow.TARGET_MACHINE, draft.target[1]);
        assertEquals(RecipeFlow.RS_OUT_PULSE, draft.redstoneOut);
        assertEquals(1, draft.batch);
        assertEquals("keep me", draft.name);
        assertEquals(key(icon), draft.icon);
        assertTrue(draft.anySet(used));

        draft.apply("center_last", used);
        assertEquals(1, draft.wave[0]);
        assertEquals(0, draft.wave[1]);
        assertEquals(10, draft.waveDelay);
        assertEquals(RecipeFlow.RS_OUT_PULSE, draft.redstoneOut, "templates only reset routes, not other options");

        draft.apply("two_waves", used);
        assertEquals(1, draft.wave[3]);
        assertEquals(0, draft.wave[2]);
        assertEquals(20, draft.waveDelay);

        draft.apply("redstone", used);
        assertEquals(RecipeFlow.RS_OUT_HOLD, draft.redstoneOut);
        assertEquals(1, draft.batch);

        draft.apply("reset", used);
        assertEquals(0, draft.waveDelay);
        assertEquals(0, draft.wave[0]);
        assertEquals(0, draft.target[2]);
        assertEquals("keep me", draft.name);
        assertEquals(key(icon), draft.icon);

        draft.cycle = 20;
        draft.apply("pedestals", used);
        assertEquals(20, draft.cycle, "templates only reset routes, not other options");
        assertEquals(RecipeFlow.TARGET_SPREAD, draft.target[2]);
        assertEquals(0, draft.redstoneOut);
        assertEquals("keep me", draft.name);
        assertEquals(key(icon), draft.icon);

        draft.load(
            flow(
                Arrays.asList(new RecipeFlow.Route(1, 2, 1)),
                Arrays.asList(Integer.valueOf(3)),
                10,
                true,
                20,
                2,
                RecipeFlow.RS_OUT_PULSE,
                RecipeFlow.RS_IN_LOW,
                500,
                4,
                -3,
                30,
                "loaded",
                key(icon)));
        assertEquals("loaded", draft.name);
        assertEquals(-3, draft.priority);
        draft.clearInput(0);
        assertEquals(RecipeFlow.Route.DEFAULT, draft.route(0));
        RecipeFlow built = draft.build(Arrays.asList(Integer.valueOf(0)), Arrays.asList(Integer.valueOf(0)));
        assertEquals(new RecipeFlow.Route(0, -1, 0), built.route(0));
        assertEquals(3, built.fluidTarget(0));
        assertEquals(-3, built.priority());
        assertEquals("loaded", built.name());
        assertEquals(key(icon), built.icon());

        CustomFlowDraft copy = draft.copy();
        assertEquals(draft.priority, copy.priority);
        copy.resetRoutes();
        assertEquals(0, copy.target[0]);
        assertEquals(0, copy.fluidTarget[0]);
        assertEquals(20, copy.maxWait);
        assertTrue(copy.waitEmpty);
        assertEquals("loaded", copy.name);
    }

    @Test
    void recipeIdentityAndRecipeNbtKeepTheFlow() {
        Item a = item("flow_a");
        Item out = item("flow_out");
        Item icon = item("flow_nbt_icon");
        RecipeFlow custom = flow(
            Collections.singletonList(new RecipeFlow.Route(1, 2, 1)),
            Collections.<Integer>emptyList(),
            20,
            true,
            40,
            3,
            RecipeFlow.RS_OUT_HOLD,
            RecipeFlow.RS_IN_LOW,
            5000,
            4,
            5,
            60,
            "custom name",
            key(icon));
        CraftRecipe plain = CraftRecipe.of(
            new net.minecraft.item.ItemStack(out, 1, 0),
            Collections.singletonList(Ingredient.of(new net.minecraft.item.ItemStack(a, 1, 0))));
        CraftRecipe withFlow = plain.withFlow(custom);
        assertEquals(custom, withFlow.getFlow());
        assertEquals(RecipeFlow.NONE, plain.getFlow());
        assertNotEquals(RecipeIdentity.contentId(plain), RecipeIdentity.contentId(withFlow));
        CraftRecipe sameFlow = plain.withFlow(RecipeFlow.readFromNBT(custom.writeToNBT()));
        assertEquals(RecipeIdentity.contentId(withFlow), RecipeIdentity.contentId(sameFlow));

        TaughtRecipe taught = new TaughtRecipe(
            "custom:0",
            "test:machine",
            key(out),
            1,
            Collections.singletonList(new RecipeIngredient(key(a), 1, false))).withFlow(custom);
        assertEquals(custom, taught.flow());
        NBTTagCompound tag = RecipeNbt.writeRecipe(taught);
        assertTrue(tag.hasKey("flow", 10));
        TaughtRecipe loaded = RecipeNbt.readRecipe(tag);
        assertNotNull(loaded);
        assertEquals(custom, loaded.flow());
        assertEquals(key(out), loaded.output());
        assertEquals(
            1,
            loaded.ingredients()
                .size());
        assertEquals(
            key(a),
            loaded.ingredients()
                .get(0)
                .item());
        assertTrue(
            loaded.flow()
                .locks());
        assertEquals(
            1,
            loaded.flow()
                .lastWave());
    }

    @Test
    void validatorRemapsFlowToTheSurvivingIngredientsAndFluids() {
        Item a = item("val_a");
        Item b = item("val_b");
        Item out = item("val_out");
        net.minecraftforge.fluids.Fluid fluid = new net.minecraftforge.fluids.Fluid("scc_flow_val_fluid");
        FluidNames.nameOf(fluid);
        CustomRecipeDraft draft = new CustomRecipeDraft();
        draft.putIngredient(0, key(a), 1, false);
        draft.putIngredient(2, key(b), 1, false);
        draft.setMain(key(out), 1);
        draft.putFluid(1, fluid.getName(), 100);
        RecipeFlow flow = flow(
            Arrays.asList(
                new RecipeFlow.Route(1, 2, 1),
                new RecipeFlow.Route(0, -1, 0),
                new RecipeFlow.Route(RecipeFlow.TARGET_SPREAD, 4, 0)),
            Arrays.asList(Integer.valueOf(0), Integer.valueOf(2)),
            0,
            false,
            0,
            0,
            0,
            0,
            0,
            0,
            0,
            0,
            "",
            null);
        draft.setFlow(flow);
        NBTTagCompound tag = draft.toTag("custom:0", "test:machine");
        // Drop the first input tag and the first fluid tag, keeping their original slot indices.
        net.minecraft.nbt.NBTTagList inputs = tag.getTagList("inputs", 10);
        net.minecraft.nbt.NBTTagCompound keptInput = null;
        for (int i = 0; i < inputs.tagCount(); i++) {
            if (inputs.getCompoundTagAt(i)
                .getInteger("slot") == 2) {
                keptInput = inputs.getCompoundTagAt(i);
            }
        }
        assertNotNull(keptInput);
        net.minecraft.nbt.NBTTagList newInputs = new net.minecraft.nbt.NBTTagList();
        newInputs.appendTag(keptInput);
        tag.setTag("inputs", newInputs);
        net.minecraft.nbt.NBTTagList fluids = tag.getTagList("fluids", 10);
        net.minecraft.nbt.NBTTagCompound keptFluid = null;
        for (int i = 0; i < fluids.tagCount(); i++) {
            if (fluids.getCompoundTagAt(i)
                .getInteger("slot") == 1) {
                keptFluid = fluids.getCompoundTagAt(i);
            }
        }
        assertNotNull(keptFluid);
        net.minecraft.nbt.NBTTagList newFluids = new net.minecraft.nbt.NBTTagList();
        newFluids.appendTag(keptFluid);
        tag.setTag("fluids", newFluids);

        TaughtRecipe recipe = CustomRecipeValidator
            .sanitize(tag, io.github.miguelsilvaporto.sccport.tier.SccTier.BASIC, 0, "test:machine");
        assertNotNull(recipe);
        assertEquals(
            1,
            recipe.ingredients()
                .size());
        assertEquals(
            key(b),
            recipe.ingredients()
                .get(0)
                .item());
        assertEquals(
            1,
            recipe.fluidIngredients()
                .size());
        RecipeFlow remapped = recipe.flow();
        assertEquals(new RecipeFlow.Route(RecipeFlow.TARGET_SPREAD, 4, 0), remapped.route(0));
        assertEquals(2, remapped.fluidTarget(0));
        assertEquals(RecipeFlow.Route.DEFAULT, remapped.route(1));
    }
}
