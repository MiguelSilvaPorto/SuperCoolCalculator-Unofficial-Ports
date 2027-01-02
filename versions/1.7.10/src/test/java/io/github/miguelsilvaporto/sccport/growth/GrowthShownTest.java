package io.github.miguelsilvaporto.sccport.growth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

class GrowthShownTest {

    /** From play: the plant on a slow server ran ahead and was set back, again and again. */
    @Test
    void theBarNeverGoesBackUntilTheHarvest() {
        for (int whole : new int[] { 80, 160, 1200 }) {
            GrowthClock clock = new GrowthClock();
            clock.hear(0, whole);
            float before = 0.0F;
            // The server needs one and a half times as long as it should.
            for (int tick = 1; tick <= whole * 3 / 2; tick++) {
                clock.tick(whole);
                if (tick % 30 == 0) {
                    clock.hear(tick / 30 * 20, whole);
                }
                float now = clock.at(tick % 2 * 0.5F, whole);
                assertTrue(now >= before - 1.0F / whole, "back from " + before + " to " + now);
                before = now;
            }
            clock.harvest();
            assertEquals(0.0F, clock.at(0.0F, whole), 1.0E-4F);
        }
    }

    @Test
    void newsFromFurtherOnAreTakenAtOnce() {
        GrowthClock clock = new GrowthClock();
        clock.hear(400, 1200);
        clock.hear(900, 1200);
        assertEquals(900 / 1200.0F, clock.at(0.0F, 1200), 1.0E-4F);
        clock.hear(100, 1200);
        assertEquals(900 / 1200.0F, clock.at(0.0F, 1200), 1.0E-4F);
        clock.stop();
        clock.tick(1200);
        assertEquals(0.0F, clock.at(0.0F, 1200), 1.0E-4F);
    }

    /** From play: a crop shrank whenever its picture changed. */
    @Test
    void aSmallPlantNeverShrinks() {
        byte[] low = { 0, 0, 0, 0 };
        byte[] high = { 0, 0, 0, 0, 0, 1, 0, 0, 0, 2, 0, 0 };
        List<byte[]> plant = Arrays.asList(low, low, high, high);
        float before = 0.0F;
        for (int i = 0; i <= 100; i++) {
            float scale = PlantStage.of(plant, i / 100.0F)
                .scale();
            assertTrue(scale >= before, "shrank at " + i);
            before = scale;
        }
    }

    private static byte[] tree(int wide, int high) {
        byte[] cells = new byte[wide * high * 4];
        for (int i = 0; i < wide * high; i++) {
            cells[i * 4] = (byte) (i % wide - wide / 2);
            cells[i * 4 + 1] = (byte) (i / wide);
        }
        return cells;
    }

    /** Nothing leaves the top of the block, and a tree only ever becomes larger once it stands. */
    @Test
    void everyPlantFitsOnItsBlock() {
        byte[] sapling = { 0, 0, 0, 0 };
        byte[] ripe = { 0, 0, 0, 1 };
        List<List<byte[]>> plants = Arrays.asList(
            Arrays.asList(sapling, tree(5, 7)),
            Arrays.asList(sapling, tree(21, 40)),
            Arrays.asList(sapling, sapling, ripe),
            Collections.singletonList(ripe));
        for (List<byte[]> plant : plants) {
            int frame = 0;
            for (int i = 0; i <= 100; i++) {
                PlantStage stage = PlantStage.of(plant, i / 100.0F);
                assertTrue(stage.frame() >= frame, "never younger");
                frame = stage.frame();
                byte[] cells = plant.get(frame);
                for (int at = 0; at < cells.length; at += 4) {
                    float left = (cells[at] - stage.middleX()) * stage.scale();
                    assertTrue(left >= -0.5F && left + stage.scale() <= 0.5F);
                    assertTrue((cells[at + 1] + 1) * stage.scale() <= 1.5F);
                }
            }
            assertEquals(plant.size() - 1, frame, "it is grown up at the end");
        }
    }
}
