package io.github.miguelsilvaporto.sccport.iface;

import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.counts;
import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.tagged;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Fixed-seed random walk: pipes put in and take out, templates change, NBT is reloaded. */
class InterfaceEngineRandomTest {

    @Test
    void fifteenHundredRandomStepsConserveEveryItem() {
        final Item base = IfaceTestSupport.stackable();
        final Item small = IfaceTestSupport.smallStackable();
        final Item single = IfaceTestSupport.single();
        final OreLookup lookup = new OreLookup() {

            @Override
            public List<String> namesOf(ItemStack stack) {
                if (stack.getItem() == base) {
                    return Arrays.asList("sccRandomOreA");
                }
                if (stack.getItem() == small) {
                    return Arrays.asList("sccRandomOreB");
                }
                if (stack.getItem() == single) {
                    return Arrays.asList("sccRandomOreC");
                }
                return Arrays.asList();
            }
        };
        List<ItemStack> prototypes = Arrays.asList(
            stack(base, 1),
            stack(base, 1, 2),
            tagged(stack(base, 1, 0), "kind", "one"),
            stack(small, 1),
            stack(single, 1));
        Random random = new Random(424242L);
        IfaceTestInventory net1 = new IfaceTestInventory(3, 64);
        IfaceTestInventory net2 = new IfaceTestInventory(3, 64);
        IfaceTestInventory net3 = new IfaceTestInventory(2, 16);
        IfaceTestInventory pipe = new IfaceTestInventory(4, 64);
        List<IfaceTestInventory> all = Arrays.asList(net1, net2, net3, pipe);
        for (int i = 0; i < 18; i++) {
            seedRandom(random, all, prototypes);
        }
        Object networkId = new Object();
        InterfaceEngine engine = new InterfaceEngine(networkId);
        engine.setOreLookup(lookup);
        List<IInventory> network = new ArrayList<IInventory>();
        network.add(net1);
        network.add(net2);
        network.add(net3);
        network.add(engine.itemView());
        engine.setNetwork(network);
        engine.setTemplateItem(0, stack(base, 1));
        engine.setAmount(0, 30);
        engine.setTemplateExact(1, tagged(stack(base, 1, 0), "kind", "one"));
        engine.setAmount(1, 15);
        engine.setTemplateOre(2, "sccRandomOre*", stack(base, 1));
        engine.setAmount(2, 20);
        engine.setTemplateItem(3, stack(small, 1));
        engine.setAmount(3, 40);

        long refilled = 0L;
        long returned = 0L;
        int reloads = 0;
        InterfaceItemView view = engine.itemView();
        for (int step = 0; step < 1500; step++) {
            Map<ItemKey, Long> before = counts(all, engine);
            int action = random.nextInt(100);
            if (action < 24) {
                // Pipe puts into the Interface: simulation changes nothing and matches the real step.
                int slot = random.nextInt(pipe.slots.length);
                ItemStack held = pipe.snapshot()[slot];
                if (held != null) {
                    ItemStack input = held.copy();
                    Map<ItemKey, Long> simBefore = counts(all, engine);
                    ItemStack simulated = engine.insertExternal(input.copy(), true);
                    assertEquals(simBefore, counts(all, engine), "simulated insert changed state at " + step);
                    ItemStack remainder = engine.insertExternal(input.copy(), false);
                    assertEquals(countOf(simulated), countOf(remainder), "simulation/real mismatch at " + step);
                    if (simulated != null && remainder != null) {
                        assertEquals(ItemKey.of(simulated), ItemKey.of(remainder));
                    }
                    pipe.put(slot, remainder);
                }
            } else if (action < 43) {
                // Pipe takes from the nine-slot view as long as a pipe slot is free.
                int free = -1;
                ItemStack[] pipeSlots = pipe.snapshot();
                for (int i = 0; i < pipeSlots.length; i++) {
                    if (pipeSlots[i] == null) {
                        free = i;
                        break;
                    }
                }
                if (free >= 0) {
                    int slot = random.nextInt(InterfaceEngine.SLOTS);
                    ItemStack taken = view.decrStackSize(slot, 1 + random.nextInt(70));
                    if (taken != null) {
                        pipe.put(free, taken);
                    }
                }
            } else if (action < 79) {
                InterfaceStepResult result = engine.step(network);
                assertFalse(result.hasError(), "step error at " + step);
                assertTrue(
                    result.getSlotReads() <= 2 * InterfaceEngine.SLOTS * InterfaceEngine.SLOT_WINDOW,
                    "reads out of bounds at " + step + ": " + result.getSlotReads());
                refilled += result.getRefilled();
                returned += result.getReturned();
            } else if (action < 91) {
                int slot = random.nextInt(InterfaceEngine.SLOTS);
                int kind = random.nextInt(5);
                ItemStack prototype = prototypes.get(random.nextInt(prototypes.size()));
                if (kind == 0) {
                    engine.clearTemplate(slot);
                } else if (kind == 1) {
                    engine.setTemplateItem(slot, prototype);
                } else if (kind == 2) {
                    engine.setTemplateExact(slot, prototype);
                } else if (kind == 3) {
                    String[] patterns = new String[] { "sccRandomOre*", "sccRandomOreA", "sccRandomOreB", "none*" };
                    engine.setTemplateOre(slot, patterns[random.nextInt(patterns.length)], prototype);
                } else {
                    engine.setAmount(slot, random.nextInt(240) - 20);
                }
            } else if (action < 96) {
                // A well-behaved pipe checks validity before setInventorySlotContents.
                int pipeSlot = random.nextInt(pipe.slots.length);
                ItemStack held = pipe.snapshot()[pipeSlot];
                if (held != null) {
                    int slot = random.nextInt(InterfaceEngine.SLOTS);
                    ItemStack input = held.copy();
                    if (view.isItemValidForSlot(slot, input)) {
                        assertTrue(view.canInsertItem(slot, input, 0));
                        view.setInventorySlotContents(slot, input);
                        pipe.put(pipeSlot, null);
                    } else {
                        assertFalse(view.canInsertItem(slot, input, 0));
                    }
                }
            } else {
                // Save and load in the middle of the run; items and buffers survive unchanged.
                NBTTagCompound saved = engine.writeToNBT();
                InterfaceEngine loaded = new InterfaceEngine(networkId);
                loaded.setOreLookup(lookup);
                loaded.readFromNBT(saved);
                loaded.setNetwork(network);
                engine = loaded;
                network.set(3, engine.itemView());
                view = engine.itemView();
                reloads++;
            }

            Map<ItemKey, Long> after = counts(all, engine);
            assertEquals(before, after, "items not conserved at step " + step + " action " + action);
            for (int slot = 0; slot < InterfaceEngine.SLOTS; slot++) {
                int held = engine.held(slot);
                if (held == 0) {
                    assertNull(engine.heldPrototype(slot), "empty buffer kept a prototype at " + step);
                } else {
                    assertTrue(held > 0 && held <= InterfaceEngine.MAX_AMOUNT);
                    assertNotNull(engine.heldPrototype(slot));
                }
            }
            for (IfaceTestInventory inventory : all) {
                for (ItemStack stack : inventory.snapshot()) {
                    if (stack != null) {
                        assertTrue(stack.stackSize > 0, "empty stack stored at step " + step);
                        assertNotNull(stack.getItem());
                    }
                }
            }
        }
        assertTrue(refilled > 0L, "random run never refilled a template");
        assertTrue(returned > 0L, "random run never gave anything back");
        assertTrue(reloads > 0, "random run never reloaded NBT");
        assertTrue(IfaceTestSupport.totalItems(counts(all, engine)) > 0L, "random run lost everything");
    }

    private static void seedRandom(Random random, List<IfaceTestInventory> inventories, List<ItemStack> prototypes) {
        IfaceTestInventory inventory = inventories.get(random.nextInt(inventories.size()));
        int slot = random.nextInt(inventory.slots.length);
        if (inventory.slots[slot] != null) {
            return;
        }
        ItemStack prototype = prototypes.get(random.nextInt(prototypes.size()));
        int max = Math.min(inventory.stackLimit, prototype.getMaxStackSize());
        if (max <= 0) {
            return;
        }
        ItemStack stack = prototype.copy();
        stack.stackSize = 1 + random.nextInt(Math.min(max, 24));
        inventory.put(slot, stack);
    }

    private static int countOf(ItemStack stack) {
        return stack == null ? 0 : stack.stackSize;
    }
}
