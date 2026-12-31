package io.github.miguelsilvaporto.sccport.forge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.processing.TaughtRecipe;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** The forge takes orders of the network: its recipes are known and its slots get the right things. */
class StarForgeTargetTest {

    private static TaughtRecipe recipe(String id) {
        for (TaughtRecipe each : StarForgeTarget.recipes()) {
            if (each.id()
                .equals(id)) {
                return each;
            }
        }
        return null;
    }

    @Test
    void everyReactionWithRealItemsIsOffered() {
        Set<String> ids = new HashSet<String>();
        for (TaughtRecipe each : StarForgeTarget.recipes()) {
            assertEquals(StarForgeTarget.TYPE, each.machineType());
            assertEquals(
                2,
                each.ingredients()
                    .size());
            assertTrue(ids.add(each.id()), each.id());
            ForgeRecipe own = ForgeRecipes.byId(each.id());
            assertEquals(
                own.inputCount(),
                each.ingredients()
                    .get(0)
                    .count());
            assertEquals(
                own.matterCount(),
                each.ingredients()
                    .get(1)
                    .count());
        }
        assertFalse(ids.isEmpty());
    }

    @Test
    void workAndMatterGoIntoTheirSlotsAndComeBackOut() {
        TileEntityStarForge forge = new TileEntityStarForge();
        forge.setStructureState(true, 15, true);
        StarForgeTarget target = new StarForgeTarget(forge, "forge");
        TaughtRecipe chosen = null;
        for (TaughtRecipe each : StarForgeTarget.recipes()) {
            if (!each.ingredients()
                .get(0)
                .item()
                .equals(
                    each.ingredients()
                        .get(1)
                        .item())) {
                chosen = each;
                ItemKey work = each.ingredients()
                    .get(0)
                    .item();
                ItemKey matter = each.ingredients()
                    .get(1)
                    .item();
                int works = each.ingredients()
                    .get(0)
                    .count();
                int matters = each.ingredients()
                    .get(1)
                    .count();
                assertEquals(works, target.insertIngredient(work, works), each.id());
                assertEquals(matters, target.insertIngredient(matter, matters), each.id());
                assertNotNull(
                    ForgeRecipes.find(
                        forge.getStackInSlot(StarForgeRules.SLOT_WORK),
                        forge.getStackInSlot(StarForgeRules.SLOT_MATTER)),
                    each.id());
                assertEquals(works, target.takeIngredient(work, works), each.id());
                assertEquals(matters, target.takeIngredient(matter, matters), each.id());
                assertNull(forge.getStackInSlot(StarForgeRules.SLOT_WORK));
                assertNull(forge.getStackInSlot(StarForgeRules.SLOT_MATTER));
            }
        }
        assertNotNull(chosen);
    }

    @Test
    void itSaysWhyItCannotWork() {
        TileEntityStarForge forge = new TileEntityStarForge();
        StarForgeTarget target = new StarForgeTarget(forge, "forge");
        assertEquals("scc.gui.forge.state.incomplete", target.refusal(null));
        forge.setStructureState(true, 0, true);
        assertEquals("scc.gui.forge.state.nopylon", target.refusal(null));
        forge.setStructureState(true, 1, true);
        assertNull(target.refusal(null));
        assertNull(target.stallReason(null));
    }

    @Test
    void withoutPowerACancelledOrderNeedNotWait() {
        TileEntityStarForge forge = new TileEntityStarForge();
        forge.setStructureState(true, 1, true);
        StarForgeTarget target = new StarForgeTarget(forge, "forge");
        ForgeRecipe recipe = ForgeRecipes.forging()
            .get(0);
        forge.begin(recipe, 1, 0L);
        assertTrue(target.running());
        assertEquals(StarForgeTarget.TYPE, target.machineType());
    }
}
