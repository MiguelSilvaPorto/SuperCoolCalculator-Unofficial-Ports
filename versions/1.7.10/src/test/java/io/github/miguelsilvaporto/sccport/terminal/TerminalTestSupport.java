package io.github.miguelsilvaporto.sccport.terminal;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import cpw.mods.fml.common.registry.RegistryDelegate;

/** Unit-test helpers: synthetic registered items and tile entity mappings without Forge startup. */
public final class TerminalTestSupport {

    private static final AtomicInteger NEXT_ITEM_ID = new AtomicInteger(30000);
    private static boolean tilesMapped;

    private TerminalTestSupport() {}

    public static synchronized void ensureTileMappings() {
        if (tilesMapped) {
            return;
        }
        tilesMapped = true;
        map(TileEntityCraftingTerminal.class, "scc_test_crafting_terminal");
        map(TileEntityTerminalPanel.class, "scc_test_terminal_panel");
        map(TileEntityNetworkAntenna.class, "scc_test_network_antenna");
        map(TileEntityWirelessTransmitter.class, "scc_test_wireless_transmitter");
        map(TileEntityWirelessReceiver.class, "scc_test_wireless_receiver");
        map(TileEntityMonitor.class, "scc_test_monitor");
    }

    private static void map(Class<? extends TileEntity> type, String id) {
        try {
            TileEntity.addMapping(type, id);
        } catch (IllegalArgumentException alreadyMapped) {
            // Another test class registered the same class first.
        }
    }

    public static Item registeredItem(int maxStackSize) {
        return registeredItem(new Item().setMaxStackSize(maxStackSize));
    }

    public static Item registeredItem(Item item) {
        int id = NEXT_ITEM_ID.getAndIncrement();
        String name = "scc_terminal_test:" + id;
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
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register test item", e);
        }
        return item;
    }
}
