package io.github.miguelsilvaporto.sccport.itemmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

class ItemModelSelectionTest {

    private static final ModelLibrary LIBRARY = createLibrary();

    private static ModelLibrary createLibrary() {
        return new ModelLibrary(new ModelResolver() {

            @Override
            public JsonObject load(String path) throws IOException {
                return ItemModelResourcesTest.loadResource(path, ItemModelSelectionTest.class.getClassLoader());
            }
        });
    }

    private static ModelNode select(String rootPath, ModelPropertyValues values, int context) {
        ModelNode root = LIBRARY.root(rootPath);
        assertNotNull(root, rootPath);
        return LIBRARY.select(root, values, context);
    }

    private static ModelPropertyValues props() {
        return new ModelPropertyValues();
    }

    @Test
    void wirelessOpenFramesFollowTheOriginalThresholds() {
        String root = "item/wireless_terminal";
        ModelPropertyValues p = props();
        assertEquals("item/wireless_terminal", select(root, p, ModelNode.CONTEXT_GUI).path);
        p.open = 0.199F;
        assertEquals("item/wireless_terminal", select(root, p, ModelNode.CONTEXT_GUI).path);
        p.open = 0.2F;
        assertEquals("item/wireless_terminal_open1", select(root, p, ModelNode.CONTEXT_GUI).path);
        p.open = 0.45F;
        assertEquals("item/wireless_terminal_open2", select(root, p, ModelNode.CONTEXT_GUI).path);
        p.open = 0.7F;
        assertEquals("item/wireless_terminal_open3", select(root, p, ModelNode.CONTEXT_GUI).path);
        p.open = 0.95F;
        assertEquals("item/wireless_terminal_open4", select(root, p, ModelNode.CONTEXT_GUI).path);
        assertEquals("item/wireless_terminal_open4", select(root, p, ModelNode.CONTEXT_GROUND).path);

        ModelPropertyValues craft = props();
        craft.open = 0.5F;
        assertEquals(
            "item/wireless_crafting_terminal_open2",
            select("item/wireless_crafting_terminal", craft, ModelNode.CONTEXT_GUI).path);
    }

    @Test
    void wrenchSpinFramesFollowTheOriginalThresholds() {
        ModelPropertyValues p = props();
        assertEquals("item/wrench", select("item/wrench", p, ModelNode.CONTEXT_GUI).path);
        p.spin = 0.25F;
        assertEquals("item/wrench_spin1", select("item/wrench", p, ModelNode.CONTEXT_GUI).path);
        p.spin = 0.5F;
        assertEquals("item/wrench_spin2", select("item/wrench", p, ModelNode.CONTEXT_GUI).path);
        p.spin = 0.75F;
        assertEquals("item/wrench_spin3", select("item/wrench", p, ModelNode.CONTEXT_GUI).path);
    }

    @Test
    void drillPickTierDesignSpinAndHeatAsTheOriginal() {
        String root = "item/stellar_drill";
        ModelPropertyValues p = props();
        assertEquals("item/gear3d/drill_base", select(root, p, ModelNode.CONTEXT_GROUND).path);

        p.tier = 0.1F;
        p.designed = 1.0F;
        assertEquals("item/gear3d/drill_red_dwarf_design", select(root, p, ModelNode.CONTEXT_GROUND).path);

        p.tier = 0.2F;
        p.designed = 1.0F;
        p.spin = 0.24F; // frame 1 / 8, s1
        assertEquals("item/gear3d/drill_yellow_star_s1_design", select(root, p, ModelNode.CONTEXT_GROUND).path);

        ModelPropertyValues hot = props();
        hot.spin = 0.615F; // frame 5 / 8, h0
        assertEquals("item/gear3d/drill_base_h0", select(root, hot, ModelNode.CONTEXT_GROUND).path);
        hot.spin = 0.865F; // h2
        assertEquals("item/gear3d/drill_base_h2", select(root, hot, ModelNode.CONTEXT_GROUND).path);
        hot.spin = 0.99F; // h3
        assertEquals("item/gear3d/drill_base_h3", select(root, hot, ModelNode.CONTEXT_GROUND).path);

        p.tier = 0.5F; // singularity
        p.designed = 0.0F;
        p.spin = 0.115F; // s0
        assertEquals("item/gear3d/drill_singularity_s0", select(root, p, ModelNode.CONTEXT_GROUND).path);
    }

    @Test
    void bladePickTierDesignAndIgniteFramesAsTheOriginal() {
        String root = "item/stellar_blade";
        ModelPropertyValues p = props();
        assertEquals("item/gear3d/blade_base", select(root, p, ModelNode.CONTEXT_GROUND).path);

        p.tier = 0.4F; // neutron star (threshold 0.39)
        p.designed = 1.0F;
        p.ignite = 0.5F; // i2 (threshold 0.49)
        assertEquals("item/gear3d/blade_neutron_star_i2_design", select(root, p, ModelNode.CONTEXT_GROUND).path);
        p.ignite = 1.0F; // i1 (threshold 0.99)
        assertEquals("item/gear3d/blade_neutron_star_i1_design", select(root, p, ModelNode.CONTEXT_GROUND).path);
        p.ignite = 0.0F;
        assertEquals("item/gear3d/blade_neutron_star_design", select(root, p, ModelNode.CONTEXT_GROUND).path);
        p.designed = 0.0F;
        assertEquals("item/gear3d/blade_neutron_star", select(root, p, ModelNode.CONTEXT_GROUND).path);
    }

    @Test
    void bowPickTierDesignPullingAndPullFramesAsTheOriginal() {
        String root = "item/stellar_bow";
        ModelPropertyValues p = props();
        assertEquals("item/gear3d/bow_base", select(root, p, ModelNode.CONTEXT_GROUND).path);

        p.tier = 0.1F; // red dwarf threshold 0.09
        p.pulling = 1.0F;
        assertEquals("item/gear3d/bow_red_dwarf_p0", select(root, p, ModelNode.CONTEXT_GROUND).path);
        p.pull = 0.65F;
        assertEquals("item/gear3d/bow_red_dwarf_p1", select(root, p, ModelNode.CONTEXT_GROUND).path);
        p.pull = 0.9F;
        assertEquals("item/gear3d/bow_red_dwarf_p2", select(root, p, ModelNode.CONTEXT_GROUND).path);
        p.designed = 1.0F;
        assertEquals("item/gear3d/bow_red_dwarf_p2_design", select(root, p, ModelNode.CONTEXT_GROUND).path);
        p.pulling = 0.0F;
        p.pull = 0.0F;
        assertEquals("item/gear3d/bow_red_dwarf_design", select(root, p, ModelNode.CONTEXT_GROUND).path);
    }

    @Test
    void catalogKindsMatchTheModelRoots() {
        assertEquals("item/network_tool", ItemModelCatalog.NETWORK_TOOL.rootPath);
        assertEquals("item/settings_card", ItemModelCatalog.SETTINGS_CARD.rootPath);
        assertFalse(ItemModelCatalog.NETWORK_TOOL.flatGui);
        assertFalse(ItemModelCatalog.SETTINGS_CARD.flatGui);
        assertTrue(ItemModelCatalog.DRILL.flatGui);
        assertTrue(ItemModelCatalog.BLADE.flatGui);
        assertTrue(ItemModelCatalog.BOW.flatGui);
        assertTrue(ItemModelCatalog.byRootPath("item/stellar_bow") == ItemModelCatalog.BOW);
    }
}
