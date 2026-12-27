package io.github.miguelsilvaporto.sccport.iface;

import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.counts;
import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.interfaces;
import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.stackable;
import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.totalItems;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

/**
 * Fluid templates are filter-only entries in the pure engine: they keep no item buffer, survive
 * NBT and never count as item templates, while an item buffer is given back when the template
 * becomes a fluid one.
 */
class InterfaceFluidTemplateTest {

    @Test
    void fluidTemplateRoundTripsAndDoesNotBufferItems() {
        Item item = stackable();
        InterfaceEngine engine = new InterfaceEngine();
        assertTrue(engine.setTemplateItem(0, stack(item, 1)));
        engine.setAmount(0, 5);
        IfaceTestInventory net = new IfaceTestInventory(2);
        net.put(0, stack(item, 10));
        InterfaceStepResult filled = engine.step(interfaces(net));
        assertEquals(5, filled.getRefilled());
        assertEquals(5, engine.held(0));

        assertTrue(engine.setTemplateFluid(0, "water"));
        assertEquals(TemplateKind.FLUID, engine.templateKind(0));
        assertEquals("water", engine.templateFluidName(0));
        assertNull(engine.templateIcon(0));
        assertEquals("f:water", engine.filterEntry(0));
        InterfaceStepResult swapped = engine.step(interfaces(net));
        assertEquals(5, swapped.getReturned());
        assertEquals(0, engine.held(0));
        assertEquals(10L, totalItems(counts(net)));
        assertFalse(engine.templateMatches(0, stack(item, 1)));

        NBTTagCompound saved = engine.writeToNBT();
        InterfaceEngine loaded = new InterfaceEngine();
        loaded.readFromNBT(saved);
        assertEquals(TemplateKind.FLUID, loaded.templateKind(0));
        assertEquals("water", loaded.templateFluidName(0));
        assertEquals("f:water", loaded.filterEntry(0));
        assertNull(loaded.templateIcon(0));
        assertTrue(loaded.setFilterEntry(1, "f:lava"));
        assertEquals("lava", loaded.templateFluidName(1));

        // A fluid template does not make the engine pull an arbitrary item.
        InterfaceStepResult again = loaded.step(interfaces(net));
        assertEquals(0, again.getRefilled());
        assertEquals(0, loaded.held(0));
        assertEquals(10L, totalItems(counts(net)));
    }

    @Test
    void filterEntryHelpersPreserveItemExactOreAndDenyForms() {
        InterfaceEngine engine = new InterfaceEngine();
        Item item = stackable();
        String entry = "i:" + Item.itemRegistry.getNameForObject(item);
        assertNotNull(entry);
        assertTrue(engine.setFilterEntry(0, entry));
        assertEquals(TemplateKind.ITEM, engine.templateKind(0));
        assertTrue(engine.templateMatches(0, stack(item, 1, 99)));

        assertTrue(engine.setFilterEntry(1, "x:" + entry.substring(2) + "|3"));
        assertEquals(TemplateKind.EXACT, engine.templateKind(1));
        assertTrue(engine.templateMatches(1, stack(item, 1, 3)));
        assertFalse(engine.templateMatches(1, stack(item, 1, 4)));

        assertTrue(engine.setFilterEntry(2, "t:ingot*@" + entry.substring(2)));
        assertEquals(TemplateKind.ORE_DICT, engine.templateKind(2));
        assertEquals("ingot*", engine.templateOrePattern(2));
        assertEquals(item, engine.templateIcon(2)
            .getItem());

        // The window never creates deny entries; a deny string is read as its positive rule.
        assertTrue(engine.setFilterEntry(3, "!" + entry));
        assertEquals(TemplateKind.ITEM, engine.templateKind(3));

        assertTrue(engine.setFilterEntry(4, "f:water"));
        assertTrue(engine.setFilterEntry(5, ""));
        assertEquals(TemplateKind.EMPTY, engine.templateKind(5));
    }
}
