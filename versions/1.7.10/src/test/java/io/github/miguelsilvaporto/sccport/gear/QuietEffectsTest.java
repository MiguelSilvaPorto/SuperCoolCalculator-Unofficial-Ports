package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Set;

import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.potion.PotionHelper;

import org.junit.jupiter.api.Test;

/** Night vision of the helmet must not hang blue swirls before the eyes of its wearer. */
class QuietEffectsTest {

    private static final Set<Integer> NIGHT = Collections.singleton(Integer.valueOf(Potion.nightVision.id));

    /** The two values as vanilla leaves them: the colour of all effects together. */
    private static DataWatcher vanilla(Collection<PotionEffect> effects) {
        DataWatcher watcher = new DataWatcher(new EntityItem(null));
        watcher.addObject(7, Integer.valueOf(PotionHelper.calcPotionLiquidColor(effects)));
        watcher.addObject(8, Byte.valueOf((byte) (PotionHelper.func_82817_b(effects) ? 1 : 0)));
        return watcher;
    }

    @Test
    void nightVisionAloneShowsNoSwirls() {
        Collection<PotionEffect> effects = Collections
            .singletonList(new PotionEffect(Potion.nightVision.id, 400, 0, true));
        DataWatcher watcher = vanilla(effects);
        assertTrue(watcher.getWatchableObjectInt(7) > 0, "vanilla draws swirls while this is above 0");
        assertTrue(QuietEffects.hide(watcher, effects, NIGHT));
        assertEquals(0, watcher.getWatchableObjectInt(7));
        assertEquals(0, watcher.getWatchableObjectByte(8));
    }

    @Test
    void aPotionSomebodyDrankKeepsItsOwnColour() {
        PotionEffect speed = new PotionEffect(Potion.moveSpeed.id, 200, 0);
        Collection<PotionEffect> effects = Arrays.asList(new PotionEffect(Potion.nightVision.id, 400, 0, true), speed);
        DataWatcher watcher = vanilla(effects);
        assertTrue(QuietEffects.hide(watcher, effects, NIGHT));
        assertEquals(
            PotionHelper.calcPotionLiquidColor(Collections.singletonList(speed)),
            watcher.getWatchableObjectInt(7));
        assertEquals(0, watcher.getWatchableObjectByte(8));

        Collection<PotionEffect> drunk = Collections.singletonList(new PotionEffect(Potion.nightVision.id, 400, 0));
        watcher = vanilla(drunk);
        int colour = watcher.getWatchableObjectInt(7);
        assertFalse(QuietEffects.hide(watcher, drunk, NIGHT), "nothing quiet is left");
        assertEquals(colour, watcher.getWatchableObjectInt(7));
    }

    /** Every ambient effect of the original is invisible, so none may be given past QuietEffects. */
    @Test
    void ambientEffectsAreOnlyGivenQuietly() throws Exception {
        File[] files = new File("src/main/java/io/github/miguelsilvaporto/sccport/gear").listFiles();
        for (File file : files) {
            if (file.getName()
                .equals("QuietEffects.java") || !file.isFile()) {
                continue;
            }
            String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            assertFalse(
                text.replaceAll("\\s+", " ")
                    .matches(".*new PotionEffect\\([^;]*, true\\)\\).*"),
                file.getName());
        }
    }
}
