package io.github.miguelsilvaporto.sccport.load;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cpw.mods.fml.relauncher.FMLInjectionData;

/** Budgets, and networks that are slowed down instead of the server. */
class WorkLoadTest {

    private static final long MILLI = 1_000_000L;

    @BeforeEach
    @AfterEach
    void clear() {
        WorkLoad.clear();
        WorkLoad.load(null);
    }

    private static void second(Object network, long millisPerTick) {
        for (int i = 0; i < WorkLoad.WINDOW_TICKS; i++) {
            WorkLoad.spent(WorkLoad.Kind.TERMINALS, network, 7, 1, 2, 3, millisPerTick * MILLI);
            WorkLoad.spent(WorkLoad.Kind.ORDERS, network, 7, 1, 2, 3, MILLI / 10);
            WorkLoad.tick();
        }
    }

    @Test
    void manyWorkersShareTheTimeOfOneTick() {
        assertEquals(2L * MILLI, WorkLoad.slice(WorkLoad.Kind.CRAFTING));
        WorkLoad.tick();
        for (int tick = 0; tick < 3; tick++) {
            long sum = 0L;
            for (int player = 0; player < 30; player++) {
                sum += WorkLoad.slice(WorkLoad.Kind.CRAFTING);
            }
            WorkLoad.tick();
            if (tick > 0) {
                assertTrue(sum <= 6L * MILLI, "together " + sum);
            }
        }
        WorkLoad.tick();
        assertEquals(2L * MILLI, WorkLoad.slice(WorkLoad.Kind.CRAFTING), "alone again");
    }

    @Test
    void anExpensiveNetworkIsCheckedLessOftenAndNamedUntilItFitsAgain() {
        Object expensive = new Object();
        Object cheap = new Object();
        assertEquals(10L, WorkLoad.pause(expensive, 10L));
        WorkLoad.spent(WorkLoad.Kind.TERMINALS, cheap, 0, 0, 0, 0, 1L);
        second(expensive, 8L);
        assertTrue(WorkLoad.pause(expensive, 10L) >= 40L, "pause " + WorkLoad.pause(expensive, 10L));
        assertEquals(10L, WorkLoad.pause(cheap, 10L), "other networks are not touched");
        List<WorkLoad.Slowed> slowed = WorkLoad.slowed();
        assertEquals(1, slowed.size());
        assertEquals(
            WorkLoad.Kind.TERMINALS,
            slowed.get(0)
                .cause());
        assertEquals(
            7,
            slowed.get(0)
                .dimension());
        assertEquals(
            2,
            slowed.get(0)
                .y());
        assertEquals(
            8.1D,
            slowed.get(0)
                .millisPerTick(),
            0.05D);
        for (int i = 0; i < 50; i++) {
            second(expensive, 100L);
        }
        assertEquals(10L * WorkLoad.MAX_FACTOR, WorkLoad.pause(expensive, 10L), "never stopped completely");
        for (int i = 0; i < 6; i++) {
            second(expensive, 0L);
        }
        assertEquals(10L, WorkLoad.pause(expensive, 10L));
        assertTrue(
            WorkLoad.slowed()
                .isEmpty());
    }

    @Test
    void settingsAreReadWithinSafeLimits(@TempDir Path folder) throws Exception {
        // Configuration works out its name relative to the game folder, which a test does not have.
        Field home = FMLInjectionData.class.getDeclaredField("minecraftHome");
        home.setAccessible(true);
        Object before = home.get(null);
        home.set(null, folder.toFile());
        try {
            readSettings(folder);
        } finally {
            home.set(null, before);
        }
    }

    private static void readSettings(Path folder) throws Exception {
        File file = folder.resolve("limits.cfg")
            .toFile();
        WorkLoad.load(file);
        String written = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        assertTrue(written.contains("craftingMsEach"), written);
        Files.write(
            file.toPath(),
            "load {\n    D:craftingMsEach=0.5\n    D:craftingMsTotal=5000.0\n    D:networkMsPerTick=-3\n}\n"
                .getBytes(StandardCharsets.UTF_8));
        WorkLoad.load(file);
        assertEquals(MILLI / 2, WorkLoad.slice(WorkLoad.Kind.CRAFTING));
        long all = 0L;
        for (int i = 0; i < 200; i++) {
            all = WorkLoad.slice(WorkLoad.Kind.CRAFTING);
        }
        assertEquals(25L * MILLI / 201L, all, "25 ms for all is the most");
        Object network = new Object();
        second(network, 1L);
        assertTrue(WorkLoad.pause(network, 1L) > 1L, "the smallest share is half a millisecond");
    }
}
