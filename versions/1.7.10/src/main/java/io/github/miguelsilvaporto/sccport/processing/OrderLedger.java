/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Job-level ownership ledger: one shared place per order that remembers the retained tools
 * and special items a finished machine use left behind, so the next machine use adopts them
 * instead of treating them as foreign and cancel/failure returns them exactly once.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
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

        boolean empty() {
            return tools.isEmpty() && special == null;
        }
    }

    private final Map<String, Parked> machines = new LinkedHashMap<String, Parked>();

    boolean isEmpty() {
        return machines.isEmpty();
    }

    void clear() {
        machines.clear();
    }

    /** Takes over the lingering state a finished engine remembers for its machine. */
    void capture(ProcessingEngine engine) {
        if (engine == null) {
            return;
        }
        String id = engine.lingeringMachineId();
        Map<ItemKey, Long> tools = engine.lingeringTools();
        ItemKey special = engine.lingeringSpecial();
        if (id != null && !id.isEmpty() && (!tools.isEmpty() || special != null)) {
            Parked parked = machines.get(id);
            if (parked == null) {
                parked = new Parked();
                machines.put(id, parked);
            }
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
    void adopt(MachineTarget target, ProcessingEngine engine) {
        if (target == null || engine == null) {
            return;
        }
        String id = safeId(target);
        Parked parked = machines.get(id);
        if (parked == null) {
            return;
        }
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
            machines.remove(id);
        }
    }

    /**
     * Tries to take the parked tools of this machine back into {@code stock}. Returns true
     * when nothing is parked for this machine any more.
     */
    boolean recover(MachineTarget target, ItemStore stock) {
        if (target == null || stock == null) {
            return false;
        }
        String id = safeId(target);
        Parked parked = machines.get(id);
        if (parked == null) {
            return true;
        }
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
            } else {
                parked.special = null;
            }
        }
        if (parked.empty()) {
            machines.remove(id);
            return true;
        }
        return false;
    }

    /** Same as {@link #recover} after the machine itself is gone: forget what cannot exist. */
    void forgetMissing(MachineTarget target) {
        if (target == null) {
            return;
        }
        Parked parked = machines.get(safeId(target));
        if (parked == null) {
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
            machines.remove(safeId(target));
        }
    }

    Iterable<String> machineIds() {
        return Collections.unmodifiableList(new ArrayList<String>(machines.keySet()));
    }

    NBTTagCompound writeToNBT() {
        NBTTagCompound root = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        for (Map.Entry<String, Parked> entry : machines.entrySet()) {
            Parked parked = entry.getValue();
            if (entry.getKey() == null || parked == null || parked.empty()) {
                continue;
            }
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("machine", entry.getKey());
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
                machines.put(id, parked);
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
            return "";
        }
    }

    private static int safeCountTool(MachineTarget target, ItemKey key) {
        try {
            return Math.max(0, target.countTool(key));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static int safeTakeTool(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.takeTool(key, count)));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static int safeTakeIngredient(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.takeIngredient(key, count)));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static ItemKey safeSpecialSlotItem(MachineTarget target) {
        try {
            return target.hasSpecialSlot() ? target.specialSlotItem() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int safeTakeSpecial(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.takeSpecialItem(key, count)));
        } catch (Throwable ignored) {
            return 0;
        }
    }
}
