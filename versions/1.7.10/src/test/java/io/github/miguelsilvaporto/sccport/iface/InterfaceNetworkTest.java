package io.github.miguelsilvaporto.sccport.iface;

import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.countOf;
import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.counts;
import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.totalItems;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

class InterfaceNetworkTest {

    @Test
    void selfInterfaceViewAndOwnSubnetDoNotDoubleOrLoop() {
        Item a = IfaceTestSupport.stackable();
        IfaceTestInventory chest = new IfaceTestInventory(2);
        chest.put(0, stack(a, 5));
        List<IInventory> list = new ArrayList<IInventory>();
        InterfaceEngine engine = new InterfaceEngine(new Object());
        list.add(chest);
        list.add(engine.itemView());
        list.add(new SubnetInventory(list, engine.getNetworkId()));

        List<IInventory> resolved = InterfaceEngine.resolveNetwork(list, engine.getNetworkId());
        assertEquals(1, resolved.size());
        assertTrue(containsIdentity(resolved, chest));
        assertEquals(5L, totalItems(StorageLogic.list(resolved)));

        engine.setNetwork(list);
        assertTrue(engine.setTemplateItem(0, stack(a, 1)));
        engine.setAmount(0, 10);
        InterfaceStepResult first = engine.step(list);
        assertEquals(5, first.getRefilled());
        assertEquals(5, engine.held(0));
        assertEquals(0L, countOf(counts(chest), stack(a, 1)));

        // Its own buffer is not network storage: the next step cannot pull the same items again.
        InterfaceStepResult second = engine.step(list);
        assertEquals(0, second.getRefilled());
        assertEquals(5, engine.held(0));
        assertEquals(5L, totalItems(counts(Arrays.asList(chest), engine)));
    }

    @Test
    void twoNetworksThroughInterfacesDoNotLoopOrDoubleCount() {
        Item a = IfaceTestSupport.stackable();
        IfaceTestInventory chestA = new IfaceTestInventory(2);
        chestA.put(0, stack(a, 10));
        IfaceTestInventory chestB = new IfaceTestInventory(2);
        chestB.put(0, stack(a, 7));
        Object idA = new Object();
        Object idB = new Object();
        List<IInventory> listA = new ArrayList<IInventory>();
        List<IInventory> listB = new ArrayList<IInventory>();
        SubnetInventory toB = new SubnetInventory(listB, idB);
        SubnetInventory toA = new SubnetInventory(listA, idA);
        listA.add(chestA);
        listA.add(toB);
        listB.add(chestB);
        listB.add(toA);

        List<IInventory> resolvedA = InterfaceEngine.resolveNetwork(listA, idA);
        List<IInventory> resolvedB = InterfaceEngine.resolveNetwork(listB, idB);
        assertEquals(2, resolvedA.size());
        assertEquals(2, resolvedB.size());
        assertTrue(containsIdentity(resolvedA, chestA));
        assertTrue(containsIdentity(resolvedA, chestB));
        assertTrue(containsIdentity(resolvedB, chestA));
        assertTrue(containsIdentity(resolvedB, chestB));
        assertEquals(17L, totalItems(StorageLogic.list(resolvedA)));
        assertEquals(17L, totalItems(StorageLogic.list(resolvedB)));

        InterfaceEngine engineA = new InterfaceEngine(idA);
        InterfaceEngine engineB = new InterfaceEngine(idB);
        engineA.setTemplateItem(0, stack(a, 1));
        engineA.setAmount(0, 10);
        engineB.setTemplateItem(0, stack(a, 1));
        engineB.setAmount(0, 20);
        Map<ItemKey, Long> before = counts(Arrays.asList(chestA, chestB), engineA, engineB);

        InterfaceStepResult stepA = engineA.step(listA);
        assertEquals(10, stepA.getRefilled());
        assertEquals(10, engineA.held(0));
        assertEquals(7L, totalItems(StorageLogic.list(resolvedA)));
        assertEquals(before, counts(Arrays.asList(chestA, chestB), engineA, engineB));

        InterfaceStepResult stepB = engineB.step(listB);
        assertEquals(7, stepB.getRefilled());
        assertEquals(7, engineB.held(0));
        assertEquals(0L, totalItems(StorageLogic.list(resolvedA)));
        assertEquals(0L, totalItems(StorageLogic.list(resolvedB)));
        assertEquals(before, counts(Arrays.asList(chestA, chestB), engineA, engineB));
        assertEquals(17L, engineA.held(0) + engineB.held(0));

        // Circle with empty storages: views offer nothing, extraction cannot create items.
        Item b = IfaceTestSupport.stackable();
        IfaceTestInventory emptyA = new IfaceTestInventory(1);
        IfaceTestInventory emptyB = new IfaceTestInventory(1);
        Object idC = new Object();
        Object idD = new Object();
        List<IInventory> emptyListA = new ArrayList<IInventory>();
        List<IInventory> emptyListB = new ArrayList<IInventory>();
        emptyListA.add(emptyA);
        emptyListA.add(new SubnetInventory(emptyListB, idD));
        emptyListB.add(emptyB);
        emptyListB.add(new SubnetInventory(emptyListA, idC));
        InterfaceEngine emptyEngine = new InterfaceEngine(idC);
        emptyEngine.setTemplateItem(0, stack(b, 1));
        assertTrue(emptyEngine.setTemplateItem(1, stack(a, 1)));
        emptyEngine.step(emptyListA);
        assertEquals(0, emptyEngine.held(0));
        assertEquals(0, emptyEngine.held(1));
        assertEquals(0L, totalItems(StorageLogic.list(InterfaceEngine.resolveNetwork(emptyListA, idC))));
        SubnetInventory emptyView = new SubnetInventory(emptyListB, idD);
        // An empty chest is still a storage, so the view keeps its one insert-only slot.
        assertEquals(1, emptyView.getSizeInventory());
        assertNull(emptyView.getStackInSlot(0));
        assertNull(emptyView.decrStackSize(0, 1));
    }

    @Test
    void subnetViewOffersRealRemoteStockAndRoutesInsertExtract() {
        Item a = IfaceTestSupport.stackable();
        Item b = IfaceTestSupport.stackable();
        IfaceTestInventory remote = new IfaceTestInventory(2, 64);
        remote.put(0, stack(a, 12));
        List<IInventory> remoteList = new ArrayList<IInventory>();
        remoteList.add(remote);
        SubnetInventory view = new SubnetInventory(remoteList, new Object());

        assertEquals(2, view.getSizeInventory());
        ItemStack offered = view.getStackInSlot(0);
        assertNotNull(offered);
        assertEquals(12, offered.stackSize);
        assertEquals(ItemKey.of(stack(a, 1)), ItemKey.of(offered));
        assertNull(view.getStackInSlot(1));

        ItemStack taken = view.decrStackSize(0, 5);
        assertNotNull(taken);
        assertEquals(5, taken.stackSize);
        assertEquals(Long.valueOf(7L), counts(remote).get(ItemKey.of(stack(a, 1))));
        assertEquals(7, view.getStackInSlot(0).stackSize);

        ItemStack rest = view.decrStackSize(0, 100);
        assertNotNull(rest);
        assertEquals(7, rest.stackSize);
        assertEquals(0L, countOf(counts(remote), stack(a, 1)));
        assertNull(view.getStackInSlot(0));
        assertNull(view.decrStackSize(0, 1));

        assertTrue(view.isItemValidForSlot(0, stack(b, 3)));
        view.setInventorySlotContents(0, stack(b, 3));
        assertEquals(Long.valueOf(3L), counts(remote).get(ItemKey.of(stack(b, 1))));
        assertTrue(view.canExtractItem(0, stack(b, 1), 0));

        remote.put(1, stack(a, 64));
        assertFalse(view.isItemValidForSlot(0, stack(a, 1)));
        assertFalse(view.canInsertItem(1, stack(a, 1), 0));
        Map<ItemKey, Long> full = counts(remote);
        view.setInventorySlotContents(1, stack(a, 1));
        assertEquals(full, counts(remote));

        SubnetInventory empty = new SubnetInventory(Collections.<IInventory>emptyList(), new Object());
        assertEquals(0, empty.getSizeInventory());
        assertNull(empty.getStackInSlot(0));
        assertNull(empty.decrStackSize(0, 1));
    }

    @Test
    void subnetViewInCircleSeesStockOnce() {
        Item a = IfaceTestSupport.stackable();
        IfaceTestInventory chestA = new IfaceTestInventory(1);
        chestA.put(0, stack(a, 5));
        IfaceTestInventory chestB = new IfaceTestInventory(1);
        chestB.put(0, stack(a, 5));
        Object idA = new Object();
        Object idB = new Object();
        List<IInventory> listA = new ArrayList<IInventory>();
        List<IInventory> listB = new ArrayList<IInventory>();
        listA.add(chestA);
        listA.add(new SubnetInventory(listB, idB));
        listB.add(chestB);
        listB.add(new SubnetInventory(listA, idA));

        SubnetInventory view = new SubnetInventory(listB, idB);
        assertEquals(2, view.getSizeInventory());
        ItemStack offered = view.getStackInSlot(0);
        assertNotNull(offered);
        assertEquals(10, offered.stackSize);
        ItemStack taken = view.decrStackSize(0, 64);
        assertNotNull(taken);
        assertEquals(10, taken.stackSize);
        assertEquals(0L, totalItems(counts(chestA, chestB)));
        assertNull(view.getStackInSlot(0));
        assertNull(view.decrStackSize(0, 64));
    }

    @Test
    void duplicateInventoryReferencesAreNotCountedTwice() {
        Item a = IfaceTestSupport.stackable();
        IfaceTestInventory chest = new IfaceTestInventory(1);
        chest.put(0, stack(a, 5));
        List<IInventory> list = new ArrayList<IInventory>();
        list.add(chest);
        list.add(chest);
        list.add(chest);
        Object id = new Object();
        List<IInventory> resolved = InterfaceEngine.resolveNetwork(list, id);
        assertEquals(1, resolved.size());
        assertEquals(5L, totalItems(StorageLogic.list(resolved)));

        InterfaceEngine engine = new InterfaceEngine(id);
        engine.setTemplateItem(0, stack(a, 1));
        engine.setAmount(0, 10);
        engine.step(list);
        assertEquals(5, engine.held(0));
        assertEquals(0L, countOf(counts(chest), stack(a, 1)));
        engine.step(list);
        assertEquals(5, engine.held(0));
        assertEquals(5L, totalItems(counts(Arrays.asList(chest), engine)));
    }

    private static boolean containsIdentity(List<IInventory> list, IInventory target) {
        for (IInventory inventory : list) {
            if (inventory == target) {
                return true;
            }
        }
        return false;
    }
}
