package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class GearLinkTest {

    @BeforeAll
    static void lang() {
        GearLang.register();
    }

    private static ItemStack drill() {
        ItemStack stack = new ItemStack(new StellarDrillItem(), 1, 5);
        StellarGear.setTier(stack, 5);
        StellarGear.setEnergy(stack, StellarGear.CAPACITY[5]);
        return stack;
    }

    @Test
    void linkStoresDimensionAndCoordinatesAndUnlinks() {
        ItemStack stack = drill();
        assertNull(GearLink.link(stack));
        assertFalse(GearLink.linked(stack));
        assertFalse(GearLink.unlink(stack));
        GearLink.setLink(stack, -1, 12, 64, -30);
        assertEquals(new GearLink.Link(-1, 12, 64, -30), GearLink.link(stack));
        assertTrue(GearLink.linked(stack));
        assertTrue(GearLink.unlink(stack));
        assertNull(GearLink.link(stack));
        assertFalse(GearLink.unlink(stack));
        assertNull(GearLink.link(null));
        assertFalse(GearLink.unlink(null));
    }

    @Test
    void linkRangeIsThirtyTwoBlocksAroundTheBlockCentre() {
        assertTrue(GearLink.inRange(0.0D, 0.0D, 0.0D, 31, 0, 0));
        assertFalse(GearLink.inRange(0.0D, 0.0D, 0.0D, 32, 0, 0));
        assertTrue(GearLink.inRange(32.49D, 0.5D, 0.5D, 0, 0, 0));
        assertFalse(GearLink.inRange(32.51D, 0.5D, 0.5D, 0, 0, 0));
    }

    @Test
    void tooltipShowsBoundCoordinatesAndActionUnlinks() {
        ItemStack stack = drill();
        GearLink.setLink(stack, 0, 4, 5, 6);
        List<String> lines = new ArrayList<String>();
        StellarGear.tooltip(stack, GearEffect.Kind.DRILL, lines);
        boolean found = false;
        for (String line : lines) {
            if (line.contains("4, 5, 6") || line.contains("scc.gear.tip.linked")) {
                found = true;
            }
        }
        assertTrue(found, "linked tooltip line: " + lines);
        assertTrue(StellarGear.apply(stack, StellarGear.ACT_UNLINK));
        assertFalse(GearLink.linked(stack));
        lines.clear();
        StellarGear.tooltip(stack, GearEffect.Kind.DRILL, lines);
        for (String line : lines) {
            assertFalse(line.contains("Bound to the network"));
            assertFalse(line.contains("scc.gear.tip.linked"));
        }
    }

    @Test
    void viewIsNullWithoutPlayerOrLink() {
        assertNull(GearLink.view(null, drill()));
        assertNull(GearLink.view(null, null));
    }
}
