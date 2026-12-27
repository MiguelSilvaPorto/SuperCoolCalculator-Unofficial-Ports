/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Block contents scanner adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ScannerContents.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.IFluidHandler;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.fluid.FluidKey;
import io.github.miguelsilvaporto.sccport.fluid.ForgeFluidSide;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.fluid.TankState;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageAccess;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;
import io.github.miguelsilvaporto.sccport.storage.WorldStorageWorld;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;

/** Reads one block's inventory and tanks without loading chunks or changing anything. */
public final class ScannerContents {

    public static final int MAX_ENTRIES = 2000;

    public static final class Result {

        private final String title;
        private final Map<ItemKey, Long> items;
        private final Map<TerminalFluidKey, Long> fluids;
        private final boolean found;

        public Result(String title, Map<ItemKey, Long> items, Map<TerminalFluidKey, Long> fluids, boolean found) {
            this.title = title == null ? "?" : title;
            this.items = Collections.unmodifiableMap(
                new LinkedHashMap<ItemKey, Long>(items == null ? Collections.<ItemKey, Long>emptyMap() : items));
            this.fluids = Collections.unmodifiableMap(
                new LinkedHashMap<TerminalFluidKey, Long>(
                    fluids == null ? Collections.<TerminalFluidKey, Long>emptyMap() : fluids));
            this.found = found;
        }

        public String title() {
            return title;
        }

        public Map<ItemKey, Long> items() {
            return items;
        }

        public Map<TerminalFluidKey, Long> fluids() {
            return fluids;
        }

        public boolean found() {
            return found;
        }
    }

    private ScannerContents() {}

    public static Result read(World world, int x, int y, int z, int side) {
        if (world == null || !world.blockExists(x, y, z)) {
            return new Result("?", null, null, false);
        }
        net.minecraft.block.Block block;
        TileEntity tile;
        try {
            block = world.getBlock(x, y, z);
            tile = world.getTileEntity(x, y, z);
        } catch (RuntimeException e) {
            return new Result("?", null, null, false);
        } catch (LinkageError e) {
            return new Result("?", null, null, false);
        }
        String title = StellarPocket.blockName(block);
        Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        Map<TerminalFluidKey, Long> fluids = new LinkedHashMap<TerminalFluidKey, Long>();
        boolean found = false;

        boolean network = tile instanceof TileEntityStorageConnector;
        if (tile instanceof TileEntityCable && side >= 0 && side <= 5
            && ((TileEntityCable) tile).getPart(side) != null) {
            network = true;
        }
        if (network) {
            found = true;
            try {
                NetworkView view = NetworkCache.view(world, x, y, z);
                if (view != null) {
                    Map<ItemKey, Long> listed = view.list();
                    if (listed != null) {
                        items.putAll(listed);
                    }
                    Map<TerminalFluidKey, Long> fluidList = new NetworkFluids(view).list();
                    if (fluidList != null) {
                        fluids.putAll(fluidList);
                    }
                }
            } catch (RuntimeException ignored) {
                // A broken connector shows an empty scan, not a crash.
            } catch (LinkageError ignored) {
                // A missing optional mod adapter is treated as empty.
            }
        } else {
            StorageAccess.Storage storage = null;
            if (side >= 0 && side <= 5) {
                try {
                    storage = StorageAccess.at(new WorldStorageWorld(world), x, y, z, side);
                } catch (RuntimeException ignored) {
                    storage = null;
                } catch (LinkageError ignored) {
                    storage = null;
                }
            }
            if (storage != null) {
                found = true;
                Map<ItemKey, Long> listed = storage.list();
                if (listed != null) {
                    items.putAll(listed);
                }
            } else if (tile instanceof IInventory) {
                found = true;
                try {
                    items.putAll(StorageLogic.list(Collections.singletonList((IInventory) tile)));
                } catch (RuntimeException ignored) {
                    // Broken inventories scan as empty.
                } catch (LinkageError ignored) {
                    // Missing optional mod adapter.
                }
            }
        }

        if (tile instanceof IFluidHandler) {
            found = true;
            try {
                readFluids((IFluidHandler) tile, side, fluids);
            } catch (RuntimeException ignored) {
                // Broken fluid handlers scan as empty.
            } catch (LinkageError ignored) {
                // Missing optional mod adapter.
            }
        }

        Map<ItemKey, Long> sorted = sortItems(items);
        Map<TerminalFluidKey, Long> sortedFluids = sortFluids(fluids);
        return new Result(title, sorted, sortedFluids, found);
    }

    private static void readFluids(IFluidHandler handler, int side, Map<TerminalFluidKey, Long> fluids) {
        List<TankState> tanks = new ArrayList<TankState>();
        if (side >= 0 && side <= 5) {
            tanks.addAll(new ForgeFluidSide(handler, ForgeDirection.getOrientation(side)).tanks());
        }
        if (tanks.isEmpty() && side >= 0) {
            tanks.addAll(new ForgeFluidSide(handler, ForgeDirection.UNKNOWN).tanks());
        }
        for (TankState tank : tanks) {
            if (tank == null || tank.getAmount() <= 0L) {
                continue;
            }
            FluidKey key = tank.getFluid();
            if (key == null || key.getFluid() == null) {
                continue;
            }
            TerminalFluidKey fluidKey = TerminalFluidKey.of(key.getFluid(), key.getTag());
            if (fluidKey == null) {
                continue;
            }
            Long existing = fluids.get(fluidKey);
            long sum = saturatedAdd(existing == null ? 0L : existing.longValue(), tank.getAmount());
            fluids.put(fluidKey, Long.valueOf(sum));
        }
    }

    private static Map<ItemKey, Long> sortItems(Map<ItemKey, Long> items) {
        List<Map.Entry<ItemKey, Long>> entries = new ArrayList<Map.Entry<ItemKey, Long>>(items.entrySet());
        Collections.sort(entries, new Comparator<Map.Entry<ItemKey, Long>>() {

            @Override
            public int compare(Map.Entry<ItemKey, Long> first, Map.Entry<ItemKey, Long> second) {
                int byCount = Long.compare(second.getValue().longValue(), first.getValue().longValue());
                if (byCount != 0) {
                    return byCount;
                }
                return itemName(first.getKey()).compareTo(itemName(second.getKey()));
            }
        });
        Map<ItemKey, Long> result = new LinkedHashMap<ItemKey, Long>();
        for (Map.Entry<ItemKey, Long> entry : entries) {
            if (result.size() >= MAX_ENTRIES) {
                break;
            }
            if (entry.getKey() == null || entry.getValue() == null || entry.getValue().longValue() <= 0L) {
                continue;
            }
            result.put(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private static String itemName(ItemKey key) {
        Item item = key == null ? null : key.getItem();
        if (item == null) {
            return "";
        }
        String name = Item.itemRegistry.getNameForObject(item);
        return name == null ? String.valueOf(Item.getIdFromItem(item)) : name;
    }

    private static Map<TerminalFluidKey, Long> sortFluids(Map<TerminalFluidKey, Long> fluids) {
        List<Map.Entry<TerminalFluidKey, Long>> entries = new ArrayList<Map.Entry<TerminalFluidKey, Long>>(
            fluids.entrySet());
        Collections.sort(entries, new Comparator<Map.Entry<TerminalFluidKey, Long>>() {

            @Override
            public int compare(Map.Entry<TerminalFluidKey, Long> first, Map.Entry<TerminalFluidKey, Long> second) {
                int byAmount = Long.compare(second.getValue().longValue(), first.getValue().longValue());
                if (byAmount != 0) {
                    return byAmount;
                }
                return String.valueOf(first.getKey().sortKey())
                    .compareTo(String.valueOf(second.getKey().sortKey()));
            }
        });
        Map<TerminalFluidKey, Long> result = new LinkedHashMap<TerminalFluidKey, Long>();
        for (Map.Entry<TerminalFluidKey, Long> entry : entries) {
            if (entry.getKey() != null && entry.getValue() != null && entry.getValue().longValue() > 0L) {
                result.put(entry.getKey(), entry.getValue());
            }
        }
        return result;
    }

    private static long saturatedAdd(long first, long second) {
        if (second > 0L && first > Long.MAX_VALUE - second) {
            return Long.MAX_VALUE;
        }
        return first + second;
    }
}
