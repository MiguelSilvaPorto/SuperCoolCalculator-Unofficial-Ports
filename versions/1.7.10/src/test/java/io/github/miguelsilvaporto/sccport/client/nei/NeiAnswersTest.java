package io.github.miguelsilvaporto.sccport.client.nei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collection;
import java.util.List;

import org.junit.jupiter.api.Test;

/** NEI of GTNH 2.9.3 stopped the game when the question for the ingredients at hand got nothing as answer. */
class NeiAnswersTest {

    interface Questions {

        List<String> presenceOverlay();

        Iterable<Integer> getItemSpawnSlots();

        boolean canCraft();

        int transferRecipe();

        void overlayRecipe();

        String name();
    }

    private static Object answer(String question) throws Exception {
        return NeiAnswers.unknown(Questions.class.getDeclaredMethod(question));
    }

    @Test
    void everyListIsEmptyAndNeverMissing() throws Exception {
        assertTrue(((Collection<?>) answer("presenceOverlay")).isEmpty());
        assertTrue(((Collection<?>) answer("getItemSpawnSlots")).isEmpty());
        assertEquals(Boolean.FALSE, answer("canCraft"));
        assertEquals(Integer.valueOf(0), answer("transferRecipe"));
        assertNull(answer("overlayRecipe"));
        assertNull(answer("name"));
    }
}
