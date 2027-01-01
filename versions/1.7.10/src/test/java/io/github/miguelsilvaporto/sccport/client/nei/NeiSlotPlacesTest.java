package io.github.miguelsilvaporto.sccport.client.nei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.nei.NeiPage;
import io.github.miguelsilvaporto.sccport.nei.NeiRecipePages;

/** Every item of a recipe page has a place of its own and none lies on the result. */
class NeiSlotPlacesTest {

    @Test
    void noItemOfAnyPageLiesOnAnotherOne() {
        NeiRecipePages pages = new NeiRecipePages();
        int seen = 0;
        for (NeiPage.Kind kind : NeiPage.Kind.values()) {
            for (NeiPage page : pages.pages(kind)) {
                List<Rectangle> places = new ArrayList<Rectangle>();
                places.add(new Rectangle(NeiRecipeAdapter.resultX(kind), NeiRecipeAdapter.resultY(kind, page), 16, 16));
                for (int slot = 0; slot < page.slots()
                    .size(); slot++) {
                    Rectangle place = new Rectangle(
                        NeiRecipeAdapter.slotX(kind, page, slot),
                        NeiRecipeAdapter.slotY(kind, page, slot),
                        16,
                        16);
                    for (Rectangle other : places) {
                        assertTrue(!place.intersects(other), kind + " " + page.id() + " slot " + slot);
                    }
                    places.add(place);
                }
                seen++;
            }
        }
        assertTrue(seen > 100, "pages: " + seen);
    }

    @Test
    void theStarForgePutsTheItemAboveTheMatterAsTheOriginalDoes() {
        NeiPage.Kind forge = NeiPage.Kind.STAR_FORGING;
        assertEquals(5, NeiRecipeAdapter.slotX(forge, null, 0));
        assertEquals(4, NeiRecipeAdapter.slotY(forge, null, 0));
        assertEquals(5, NeiRecipeAdapter.slotX(forge, null, 1));
        assertEquals(24, NeiRecipeAdapter.slotY(forge, null, 1));
        assertEquals(70, NeiRecipeAdapter.resultX(forge));
    }
}
