package io.github.miguelsilvaporto.sccport.controller.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.controller.ControllerSyncData;
import io.github.miguelsilvaporto.sccport.controller.StandingOrders;

class ControllerRulesPanelTest {

    private static final AtomicInteger NEXT = new AtomicInteger(41000);

    private static Item registeredItem() {
        Item item = new Item().setMaxStackSize(64);
        int id = NEXT.getAndIncrement();
        String name = "scc_rules_panel_test:item" + id;
        try {
            RegistryNamespaced registry = Item.itemRegistry;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, Item> objects = (Map<String, Item>) objectsField.get(registry);
            objects.put(name, item);
            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
            idMap.func_148746_a(item, id);
            Field delegateField = Item.class.getField("delegate");
            @SuppressWarnings("unchecked")
            RegistryDelegate.Delegate<Item> delegate = (RegistryDelegate.Delegate<Item>) delegateField.get(item);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
            return item;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register rules panel test item", e);
        }
    }

    private static ControllerSyncData data(String orders) {
        return new ControllerSyncData(
            "",
            orders,
            0,
            0,
            Collections.<String>emptyList(),
            Collections.<ControllerSyncData.MapSite>emptyList(),
            0,
            false);
    }

    @Test
    void editorAcceptsTypedInputAndPickedOutputThenSendsRuleOp() {
        Item input = registeredItem();
        Item output = registeredItem();
        String inputEntry = "i:" + Item.itemRegistry.getNameForObject(input);
        String outputEntry = "i:" + Item.itemRegistry.getNameForObject(output);
        final List<String> actions = new ArrayList<String>();
        final ControllerRulesPanel.ItemPick[] pendingPick = new ControllerRulesPanel.ItemPick[1];
        ControllerRulesPanel panel = new ControllerRulesPanel();
        panel.setSink(new ControllerRulesPanel.Sink() {

            @Override
            public void sendAction(String action) {
                actions.add(action);
            }

            @Override
            public void openItemPicker(ControllerRulesPanel.ItemPick callback) {
                pendingPick[0] = callback;
            }
        });

        panel.startNew();
        assertTrue(panel.isEditing());
        // New rules focus the input field; typing feeds the item id.
        panel.keyTyped('i', 0);
        panel.keyTyped(':', 0);
        for (char c : inputEntry.substring(2).toCharArray()) {
            panel.keyTyped(c, 0);
        }
        // Output slot (inflow layout) opens the item picker; save is at the bottom.
        panel.mouseClicked(45, 72, 0, 0, 0, 300, 200, data(""));
        assertNotNull(pendingPick[0]);
        pendingPick[0].picked(new ItemStack(output));
        panel.mouseClicked(10, 185, 0, 0, 0, 300, 200, data(""));
        assertFalse(panel.isEditing());
        assertEquals(1, actions.size());
        assertEquals(
            "rule:+" + inputEntry + "\t" + outputEntry + "\t0\t1000\t2",
            actions.get(0));
    }

    @Test
    void missingOutputAndInvalidInputStayInEditorWithoutSending() {
        final List<String> actions = new ArrayList<String>();
        final ControllerRulesPanel.ItemPick[] pendingPick = new ControllerRulesPanel.ItemPick[1];
        ControllerRulesPanel panel = new ControllerRulesPanel();
        panel.setSink(new ControllerRulesPanel.Sink() {

            @Override
            public void sendAction(String action) {
                actions.add(action);
            }

            @Override
            public void openItemPicker(ControllerRulesPanel.ItemPick callback) {
                pendingPick[0] = callback;
            }
        });
        panel.startNew();
        // Empty input and output: save refuses and stays open.
        panel.mouseClicked(10, 185, 0, 0, 0, 300, 200, data(""));
        assertTrue(panel.isEditing());
        assertTrue(actions.isEmpty());

        // A valid input without an output still refuses.
        Item input = registeredItem();
        String inputEntry = "i:" + Item.itemRegistry.getNameForObject(input);
        for (char c : inputEntry.toCharArray()) {
            panel.keyTyped(c, 0);
        }
        panel.mouseClicked(10, 185, 0, 0, 0, 300, 200, data(""));
        assertTrue(panel.isEditing());
        assertTrue(actions.isEmpty());
        assertEquals(null, pendingPick[0]);
    }

    @Test
    void listToggleAndDeleteButtonsSendTheirRuleOps() {
        Item input = registeredItem();
        Item output = registeredItem();
        String inputEntry = "i:" + Item.itemRegistry.getNameForObject(input);
        String outputEntry = "i:" + Item.itemRegistry.getNameForObject(output);
        StandingOrders orders = new StandingOrders();
        assertEquals(
            null,
            orders.apply("+" + inputEntry + "\t" + outputEntry + "\t0\t1000\t2"));
        String encoded = orders.encode();
        String id = StandingOrders.decode(encoded)
            .get(0)
            .id();

        final List<String> actions = new ArrayList<String>();
        ControllerRulesPanel panel = new ControllerRulesPanel();
        panel.setSink(new ControllerRulesPanel.Sink() {

            @Override
            public void sendAction(String action) {
                actions.add(action);
            }

            @Override
            public void openItemPicker(ControllerRulesPanel.ItemPick callback) {}
        });
        ControllerSyncData data = data(encoded);
        int x = 0;
        int y = 0;
        int w = 300;
        int h = 100;
        int listW = w - 7;
        // The row's toggle button is at listW-34..listW-20; the delete button at listW-18..listW-4.
        assertTrue(panel.mouseClicked(x + listW - 30, y + 10, 0, x, y, w, h, data));
        assertTrue(panel.mouseClicked(x + listW - 10, y + 10, 0, x, y, w, h, data));
        assertEquals(2, actions.size());
        assertEquals("rule:!" + id, actions.get(0));
        assertEquals("rule:-" + id, actions.get(1));
        assertFalse(panel.isEditing());
    }
}
