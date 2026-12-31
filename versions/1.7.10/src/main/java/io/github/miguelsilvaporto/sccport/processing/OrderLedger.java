/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Job-level ownership ledger: one shared place per order that remembers the retained tools
 * and special items a finished machine use left behind, so the next machine use adopts them
 * instead of treating them as foreign and cancel/failure returns them exactly once.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/** Tools and special items owned by an order and currently parked in machines. */
final class OrderLedger {

    static final class Parked {

        final Map<ItemKey, Long> tools = new LinkedHashMap<ItemKey, Long>();
        ItemKey special;
        /** Id and calculator from the time the machine was used, and where the machine stands. */
        String machineId = "";
        int calcX = Integer.MIN_VALUE;
        int calcY = Integer.MIN_VALUE;
        int calcZ = Integer.MIN_VALUE;
        int machineX = Integer.MIN_VALUE;
        int machineY = Integer.MIN_VALUE;
        int machineZ = Integer.MIN_VALUE;

        boolean holds(ItemKey key) {
            return key != null && (tools.containsKey(key) || key.equals(special));
        }

        boolean at(ProcessingOrderHost.MachineSlot slot) {
            return machineX != Integer.MIN_VALUE && machineX == slot.machineX
                && machineY == slot.machineY
                && machineZ == slot.machineZ;
        }

        String key() {
            return keyOf(machineId, machineX, machineY, machineZ);
        }

        boolean empty() {
            return tools.isEmpty() && special == null;
        }
    }

    private final Map<String, Parked> machines = new LinkedHashMap<String, Parked>();

    /** The place counts, not the id: the id names the calculator, and that may be turned or be one of two. */
    private static String keyOf(String id, int x, int y, int z) {
        return x == Integer.MIN_VALUE ? id : x + "," + y + "," + z;
    }

    /** What is parked in the machine of this slot, or null. */
    Parked find(ProcessingOrderHost.MachineSlot slot) {
        if (slot == null || slot.target == null || machines.isEmpty()) {
            return null;
        }
        String id = safeId(slot.target);
        Parked parked = machines.get(keyOf(id, slot.machineX, slot.machineY, slot.machineZ));
        if (parked == null && slot.machineX != Integer.MIN_VALUE) {
            parked = machines.get(id); // saved by a version that did not know the place
        }
        return parked;
    }

    List<Parked> parked() {
        return new ArrayList<Parked>(machines.values());
    }

    void forget(Parked parked) {
        machines.remove(parked.key());
    }

    boolean isEmpty() {
        return machines.isEmpty();
    }

    void clear() {
        machines.clear();
    }

    /** Takes over the lingering state a finished engine remembers for its machine. */
    void capture(ProcessingEngine engine, int calcX, int calcY, int calcZ, int machineX, int machineY, int machineZ) {
        if (engine == null) {
            return;
        }
        String id = engine.lingeringMachineId();
        Map<ItemKey, Long> tools = engine.lingeringTools();
        ItemKey special = engine.lingeringSpecial();
        if (id != null && !id.isEmpty() && (!tools.isEmpty() || special != null)) {
            String key = keyOf(id, machineX, machineY, machineZ);
            Parked parked = machines.get(key);
            if (parked == null) {
                parked = new Parked();
                machines.put(key, parked);
            }
            parked.machineId = id;
            parked.calcX = calcX;
            parked.calcY = calcY;
            parked.calcZ = calcZ;
            parked.machineX = machineX;
            parked.machineY = machineY;
            parked.machineZ = machineZ;
            for (Map.Entry<ItemKey, Long> entry : tools.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    Long current = parked.tools.get(entry.getKey());
                    parked.tools.put(
                        entry.getKey(),
                        Long.valueOf(
                            (current == null ? 0L : current.longValue()) + entry.getValue()
                                .longValue()));
                }
            }
            if (parked.special == null && special != null) {
                parked.special = special;
            }
        }
        engine.clearLingering();
    }

    /**
     * Hands the parked tools of this machine to a freshly started engine so it owns them.
     * Tools no longer present are dropped from the ledger instead of claimed twice.
     */
    void adopt(ProcessingOrderHost.MachineSlot slot, ProcessingEngine engine) {
        Parked parked = find(slot);
        if (parked == null || engine == null) {
            return;
        }
        MachineTarget target = slot.target;
        for (Map.Entry<ItemKey, Long> entry : new ArrayList<Map.Entry<ItemKey, Long>>(parked.tools.entrySet())) {
            ItemKey key = entry.getKey();
            long wanted = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (key == null || wanted <= 0L) {
                parked.tools.remove(key);
                continue;
            }
            int have = safeCountTool(target, key);
            if (have > 0) {
                long adopted = Math.min(wanted, (long) have);
                engine.adoptOwnedTool(key, adopted);
                if (adopted >= wanted) {
                    parked.tools.remove(key);
                } else {
                    parked.tools.put(key, Long.valueOf(wanted - adopted));
                }
            } else {
                parked.tools.remove(key);
            }
        }
        if (parked.special != null) {
            ItemKey current = safeSpecialSlotItem(target);
            if (parked.special.equals(current)) {
                engine.adoptOwnedSpecial(parked.special);
            }
            parked.special = null;
        }
        if (parked.empty()) {
            forget(parked);
        }
    }

    /**
     * Tries to take the parked tools of this machine back into {@code stock}. Returns true
     * when nothing is parked for this machine any more.
     */
    boolean recover(Parked parked, MachineTarget target, ItemStore stock) {
        if (target == null || stock == null) {
            return false;
        }
        // A multiblock that is not formed shows no buses, so an empty answer means nothing then.
        boolean present = safeAvailable(target);
        for (ItemKey key : new ArrayList<ItemKey>(parked.tools.keySet())) {
            long want = parked.tools.get(key) == null ? 0L
                : parked.tools.get(key)
                    .longValue();
            if (want <= 0L) {
                parked.tools.remove(key);
                continue;
            }
            int requested = (int) Math.min(Integer.MAX_VALUE, want);
            int taken = safeTakeTool(target, key, requested);
            if (taken < requested) {
                taken += safeTakeIngredient(target, key, requested - taken);
            }
            if (taken > 0) {
                addToStock(stock, key, taken);
                long left = want - taken;
                if (left > 0L) {
                    parked.tools.put(key, Long.valueOf(left));
                } else {
                    parked.tools.remove(key);
                }
            }
            if (parked.tools.containsKey(key) && present
                && safeCountTool(target, key) <= 0
                && safeCountIngredient(target, key) <= 0) {
                // the player took it out by hand; it is his now
                parked.tools.remove(key);
            }
        }
        if (parked.special != null) {
            ItemKey current = safeSpecialSlotItem(target);
            if (parked.special.equals(current)) {
                int taken = safeTakeSpecial(target, parked.special, Integer.MAX_VALUE);
                if (taken > 0) {
                    addToStock(stock, parked.special, taken);
                    if (parked.special.equals(safeSpecialSlotItem(target))) {
                        // Not fully removed; keep ownership for the next attempt.
                    } else {
                        parked.special = null;
                    }
                }
            } else if (present) {
                parked.special = null;
            }
        }
        if (parked.empty()) {
            forget(parked);
            return true;
        }
        return false;
    }

    /** Same as {@link #recover} after the machine itself is gone: forget what cannot exist. */
    void forgetMissing(Parked parked, MachineTarget target) {
        if (target == null) {
            return;
        }
        for (ItemKey key : new ArrayList<ItemKey>(parked.tools.keySet())) {
            if (safeCountTool(target, key) <= 0) {
                parked.tools.remove(key);
            }
        }
        if (parked.special != null && !parked.special.equals(safeSpecialSlotItem(target))) {
            parked.special = null;
        }
        if (parked.empty()) {
            forget(parked);
        }
    }

    NBTTagCompound writeToNBT() {
        NBTTagCompound root = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        for (Parked parked : machines.values()) {
            if (parked.empty()) {
                continue;
            }
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("machine", parked.machineId);
            if (parked.machineX != Integer.MIN_VALUE) {
                tag.setIntArray(
                    "place",
                    new int[] { parked.calcX, parked.calcY, parked.calcZ, parked.machineX, parked.machineY,
                        parked.machineZ });
            }
            tag.setTag("tools", RecipeNbt.writeMap(parked.tools));
            if (parked.special != null) {
                tag.setTag("special", RecipeNbt.writeKey(parked.special));
            }
            list.appendTag(tag);
        }
        root.setTag("machines", list);
        return root;
    }

    void readFromNBT(NBTTagCompound root) {
        machines.clear();
        if (root == null) {
            return;
        }
        NBTTagList list = root.getTagList("machines", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            String id = tag.getString("machine");
            if (id == null || id.isEmpty()) {
                continue;
            }
            Parked parked = new Parked();
            parked.machineId = id;
            int[] place = tag.getIntArray("place");
            if (place.length == 6) {
                parked.calcX = place[0];
                parked.calcY = place[1];
                parked.calcZ = place[2];
                parked.machineX = place[3];
                parked.machineY = place[4];
                parked.machineZ = place[5];
            }
            Map<ItemKey, Long> tools = RecipeNbt.readMap(tag.getCompoundTag("tools"));
            for (Map.Entry<ItemKey, Long> entry : tools.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    parked.tools.put(entry.getKey(), entry.getValue());
                }
            }
            if (tag.hasKey("special", 10)) {
                parked.special = RecipeNbt.readKey(tag.getCompoundTag("special"));
            }
            if (!parked.empty()) {
                machines.put(parked.key(), parked);
            }
        }
    }

    private static void addToStock(ItemStore stock, ItemKey key, int amount) {
        if (stock == null || key == null || amount <= 0) {
            return;
        }
        long remaining = amount;
        while (remaining > 0L) {
            int chunk = (int) Math.min(Integer.MAX_VALUE, remaining);
            ItemStack stack = key.toStack(chunk);
            ItemStack left;
            try {
                left = stock.insert(stack, false);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                    "Order ledger machine operation failed",
                    ignored);
                left = stack;
            }
            int moved = chunk - (left == null ? 0 : Math.max(0, left.stackSize));
            if (moved <= 0) {
                break;
            }
            remaining -= moved;
        }
    }

    private static String safeId(MachineTarget target) {
        try {
            String id = target.id();
            return id == null ? "" : id;
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Order ledger machine operation failed",
                ignored);
            return "";
        }
    }

    private static boolean safeAvailable(MachineTarget target) {
        try {
            return target.available();
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Order ledger machine operation failed",
                ignored);
            return false;
        }
    }

    private static int safeCountIngredient(MachineTarget target, ItemKey key) {
        try {
            return Math.max(0, target.countIngredient(key));
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Order ledger machine operation failed",
                ignored);
            return 0;
        }
    }

    private static int safeCountTool(MachineTarget target, ItemKey key) {
        try {
            return Math.max(0, target.countTool(key));
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Order ledger machine operation failed",
                ignored);
            return 0;
        }
    }

    private static int safeTakeTool(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.takeTool(key, count)));
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Order ledger machine operation failed",
                ignored);
            return 0;
        }
    }

    private static int safeTakeIngredient(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.takeIngredient(key, count)));
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Order ledger machine operation failed",
                ignored);
            return 0;
        }
    }

    private static ItemKey safeSpecialSlotItem(MachineTarget target) {
        try {
            return target.hasSpecialSlot() ? target.specialSlotItem() : null;
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Order ledger machine operation failed",
                ignored);
            return null;
        }
    }

    private static int safeTakeSpecial(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.takeSpecialItem(key, count)));
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Order ledger machine operation failed",
                ignored);
            return 0;
        }
    }
}
