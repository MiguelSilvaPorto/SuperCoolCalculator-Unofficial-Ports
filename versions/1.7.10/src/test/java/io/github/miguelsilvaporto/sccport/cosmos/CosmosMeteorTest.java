package io.github.miguelsilvaporto.sccport.cosmos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Pure checks of the meteor, crater, loot, shower and sensor rules. */
class CosmosMeteorTest {

    @Test
    void craterDepthAndNaturalGroundRules() {
        assertEquals(3, Crater.depth(3, 0.0D));
        assertEquals(2, Crater.depth(3, 1.0D));
        assertEquals(2, Crater.depth(3, 1.5D));
        assertEquals(1, Crater.depth(2, 4.0D));
        assertFalse(Crater.replaceable(null, 0));
        assertFalse(Crater.chunkLoaded(null, 0, 0));
    }

    @Test
    void meteorLootWeightsCountsAndBonusAreDeterministic() {
        Map<String, Integer> seen = new HashMap<String, Integer>();
        Random random = new Random(1234567L);
        for (int i = 0; i < 400; i++) {
            List<ItemStack> rolled = MeteorLoot.roll(random, new MeteorLoot.Resolver() {

                @Override
                public ItemStack create(String key, int count) {
                    seen.put(
                        key,
                        Integer.valueOf(
                            seen.getOrDefault(key, Integer.valueOf(0))
                                .intValue() + 1));
                    ItemStack stack = new ItemStack(new Item(), 1);
                    stack.stackSize = count;
                    return stack;
                }
            });
            assertTrue(rolled.size() >= 2 && rolled.size() <= 3, "rolls must be 2 or 3 drops");
            for (ItemStack stack : rolled) {
                assertTrue(stack.stackSize >= 1);
            }
        }
        // Every original ore entry has a known weight; iron is the most common and emerald/diamond rare.
        assertTrue(seen.containsKey("iron") && seen.containsKey("copper") && seen.containsKey("diamond"));
        assertTrue(
            seen.get("iron")
                .intValue()
                > seen.get("diamond")
                    .intValue());
        List<ItemStack> candidates = new ArrayList<ItemStack>();
        ItemStack a = new ItemStack(new Item(), 1);
        ItemStack b = new ItemStack(new Item(), 1);
        candidates.add(a);
        candidates.add(b);
        boolean gotBonus = false;
        boolean noBonus = false;
        Random bonusRandom = new Random(123456789L);
        for (int roll = 0; roll < 1000; roll++) {
            List<ItemStack> bonus = MeteorLoot.bonus(bonusRandom, candidates);
            if (bonus.isEmpty()) {
                noBonus = true;
            } else {
                gotBonus = true;
                assertTrue(bonus.get(0).stackSize >= 1 && bonus.get(0).stackSize <= 2);
            }
        }
        assertTrue(gotBonus && noBonus, "bonus chance must both hit and miss over 1000 draws");
        assertEquals(SkySensorMode.HARVEST, SkySensorMode.byId(-1));
        assertEquals(SkySensorMode.CONJUNCTION, SkySensorMode.byId(SkySensorMode.values().length));
        assertEquals(0, SkySensorRules.clamp(-5));
        assertEquals(15, SkySensorRules.clamp(99));
    }

    @Test
    void meteorShowerDayMathFollowsNewMoonEveryN() {
        ControllerConfig config = ControllerConfig.get();
        boolean oldMeteors = config.meteors();
        boolean oldShowers = config.meteorShowers();
        int oldEvery = config.meteorShowerEvery();
        try {
            config.setMeteors(true);
            config.setMeteorShowers(true);
            config.setMeteorShowerEvery(1);
            assertTrue(MeteorShowers.showerDay(4L));
            assertFalse(MeteorShowers.showerDay(5L));
            assertTrue(MeteorShowers.active(4L * 24000L + 14000L));
            assertFalse(MeteorShowers.active(4L * 24000L + 12000L));
            assertTrue(MeteorShowers.tonight(4L * 24000L + 12500L));
            assertFalse(MeteorShowers.tonight(5L * 24000L + 12500L));
            assertEquals(4L, MeteorShowers.nextShowerDay(0L));
            config.setMeteorShowerEvery(2);
            assertTrue(MeteorShowers.showerDay(4L));
            assertFalse(MeteorShowers.showerDay(12L));
            assertTrue(MeteorShowers.showerDay(20L));
            assertEquals(20L, MeteorShowers.nextShowerDay(12L * 24000L));
            config.setMeteors(false);
            assertFalse(MeteorShowers.showerDay(4L));
            assertFalse(MeteorShowers.active(4L * 24000L + 14000L));
            assertEquals(-1L, MeteorShowers.nextShowerDay(0L));
        } finally {
            config.setMeteors(oldMeteors);
            config.setMeteorShowers(oldShowers);
            config.setMeteorShowerEvery(oldEvery);
        }
    }

    @Test
    void catchRangeFollowsTierOrdinal() {
        assertEquals(64, Meteors.catchRange(SccTier.BASIC));
        assertEquals(76, Meteors.catchRange(SccTier.RED_DWARF));
        assertEquals(89, Meteors.catchRange(SccTier.YELLOW_STAR));
        assertEquals(102, Meteors.catchRange(SccTier.BLUE_GIANT));
        assertEquals(115, Meteors.catchRange(SccTier.NEUTRON_STAR));
        assertEquals(128, Meteors.catchRange(SccTier.SINGULARITY));
        assertEquals(64, Meteors.catchRange(null));
        assertEquals("n", Meteors.compass(0.0D, -1.0D));
        assertEquals("s", Meteors.compass(0.0D, 1.0D));
        assertEquals("e", Meteors.compass(1.0D, 0.0D));
        assertEquals("w", Meteors.compass(-1.0D, 0.0D));
    }

    @Test
    void skySensorRulesCoverEveryModeAndInversion() {
        SkyObject star = SkyObject.YELLOW_STAR;
        long dayTime = 4L * 24000L + 14000L;
        float turn = (float) SkyObject.turn(dayTime, 0.0F);
        double altitude = star.altitude(turn);
        int[] above = SkySensorRules.evaluate(SkySensorMode.STAR_ABOVE, star, 10, false, dayTime, altitude, 0, true);
        assertTrue(above[0] == 15 || above[0] == 0);
        int[] aboveInverted = SkySensorRules
            .evaluate(SkySensorMode.STAR_ABOVE, star, 10, true, dayTime, altitude, 0, true);
        assertEquals(above[0] == 15 ? 0 : 15, aboveInverted[0]);
        int[] night = SkySensorRules.evaluate(SkySensorMode.NIGHT, star, 45, false, dayTime, 0.0D, 0, true);
        assertEquals(15, night[0]);
        int[] day = SkySensorRules.evaluate(SkySensorMode.DAY, star, 45, false, dayTime, 0.0D, 0, true);
        assertEquals(0, day[0]);
        int[] meteor = SkySensorRules.evaluate(SkySensorMode.METEOR, star, 45, false, dayTime, 0.0D, 3, true);
        assertEquals(15, meteor[0]);
        assertEquals(15, meteor[1]);
        int[] noSky = SkySensorRules.evaluate(SkySensorMode.NIGHT, star, 45, false, dayTime, 0.0D, 0, false);
        assertEquals(0, noSky[0]);
        assertEquals(0, SkySensorRules.meteorAnalog(0));
        assertEquals(10, SkySensorRules.meteorAnalog(2));
        assertEquals(15, SkySensorRules.meteorAnalog(9));
        assertEquals(0, SkySensorRules.starAnalog(0.0D));
        assertEquals(15, SkySensorRules.starAnalog(90.0D));
        assertEquals(15, SkySensorRules.starAnalog(120.0D));
        assertEquals(5, SkySensorRules.harvestSignal(1.0D));
        assertEquals(15, SkySensorRules.harvestSignal(3.0D));
        assertEquals(15, SkySensorRules.harvestSignal(100.0D));
        assertTrue(SkySensorRules.starAtPeak(45.0D + star.polarDistance, star));
        assertFalse(SkySensorRules.starAtPeak(45.0D + star.polarDistance - 4.0D, star));
        int[] conjunction = SkySensorRules.evaluate(SkySensorMode.CONJUNCTION, star, 45, false, dayTime, 0.0D, 0, true);
        assertEquals(conjunction[1] > 0 ? 15 : 0, conjunction[0]);
        int[] newMoon = SkySensorRules.evaluate(SkySensorMode.NEW_MOON, star, 45, false, dayTime, 0.0D, 0, true);
        assertEquals(SkyObject.moonPhase(dayTime) == 4 ? 15 : 0, newMoon[0]);
        int[] shower = SkySensorRules.evaluate(SkySensorMode.SHOWER, star, 45, false, dayTime, 0.0D, 0, true);
        assertEquals(shower[1] > 0, shower[0] > 0);
        int[] harvest = SkySensorRules.evaluate(SkySensorMode.HARVEST, star, 45, true, dayTime, 0.0D, 0, true);
        assertEquals(harvest[0], harvest[1]);
        assertTrue(harvest[0] >= 0 && harvest[0] <= 15);
        assertNotNull(SkySensorMode.values());
        assertEquals(9, SkySensorMode.values().length);
    }
}
