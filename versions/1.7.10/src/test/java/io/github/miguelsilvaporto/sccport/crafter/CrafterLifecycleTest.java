package io.github.miguelsilvaporto.sccport.crafter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Random crafter jobs paused, resumed, reloaded and cancelled in every state. */
class CrafterLifecycleTest {

    @Test
    void pauseResumeRestartAndCancelInEveryStateConserveItemsAndFluid() {
        Random random = new Random(0x0C0FFEE135L);
        for (int seed = 0; seed < 60; seed++) {
            Item input = CrafterTestSupport.registeredItem();
            Item output = CrafterTestSupport.registeredItem();
            FluidKey fluid = FluidKey.of(new Fluid("crafter_life_fluid_" + seed), null);
            Map<ItemKey, Long> taken = new LinkedHashMap<ItemKey, Long>();
            taken.put(CrafterTestSupport.key(input), Long.valueOf(4L));
            Map<ItemKey, Long> left = new LinkedHashMap<ItemKey, Long>();
            left.put(CrafterTestSupport.key(output), Long.valueOf(4L));
            CraftPlan plan = CraftPlan.deltas(
                CrafterTestSupport.key(output),
                4L,
                taken,
                left,
                Collections.singletonMap(fluid, Long.valueOf(250L)));
            CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(input, 4);
            CrafterTestSupport.FluidTank tank = new CrafterTestSupport.FluidTank().put(fluid, 250L);
            TileEntityCalculationCrafter tile = new TileEntityCalculationCrafter(
                SccTier.values()[random.nextInt(SccTier.values().length)]);
            assertTrue(tile.startPlanJob(plan, "player" + seed));

            int cancelTick = 1 + random.nextInt(50);
            int pauseAt = random.nextInt(30);
            int resumeAt = pauseAt + 1 + random.nextInt(20);
            boolean reloaded = false;
            for (int tick = 0; tick < 120 && tile.isBusy(); tick++) {
                if (tick == pauseAt) {
                    tile.pauseJob(
                        tile.rawJobs()
                            .get(0)
                            .owner(),
                        true);
                }
                if (tick == resumeAt) {
                    tile.pauseJob(
                        tile.rawJobs()
                            .get(0)
                            .owner(),
                        false);
                }
                if (tick == 5 && random.nextBoolean()) {
                    store.refused = random.nextBoolean() ? CrafterTestSupport.key(output) : null;
                } else if (tick == 15) {
                    store.refused = null;
                }
                if (tick == 12 && !reloaded) {
                    reloaded = true;
                    NBTTagCompound tag = new NBTTagCompound();
                    tile.writeToNBT(tag);
                    TileEntityCalculationCrafter loaded = new TileEntityCalculationCrafter();
                    loaded.readFromNBT(tag);
                    tile = loaded;
                }
                if (tick == cancelTick) {
                    long owner = tile.rawJobs()
                        .get(0)
                        .owner();
                    assertTrue(tile.cancelJob(owner));
                    assertFalse(tile.isBusy(), "cancelled job leaves the crafter");
                    assertEquals(4L, store.count(input), "cancelled job returns every input");
                    assertEquals(0L, store.count(output));
                    assertEquals(250L, tank.amount(fluid), "cancelled job returns every fluid");
                    break;
                }
                tile.tickJobs(store, tank, true);
                long items = store.count(input) + store.count(output);
                assertEquals(4L, items, "items conserved in seed " + seed + " tick " + tick);
                long fluidAmount = tank.amount(fluid);
                assertTrue(fluidAmount == 250L || fluidAmount == 0L, "fluid conserved or consumed once");
            }
            assertTrue(!tile.isBusy() || cancelTick >= 120, "job ended normally or was cancelled before the limit");
            if (!tile.isBusy()) {
                long totalItems = store.count(input) + store.count(output);
                assertEquals(4L, totalItems, "items conserved after finish");
                assertTrue(tank.amount(fluid) == 0L || tank.amount(fluid) == 250L);
            } else {
                tile.cancelJob(
                    tile.rawJobs()
                        .get(0)
                        .owner());
                assertEquals(4L, store.count(input));
                assertEquals(250L, tank.amount(fluid));
            }
        }
    }
}
