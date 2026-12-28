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
import io.github.miguelsilvaporto.sccport.fluid.TankState;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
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

    /**
     * @param part side of the connector part on a cable that was clicked, -1 for a whole block
     * @param face clicked face of the block, -1 when it does not matter
     */
    public static Result read(World world, int x, int y, int z, int part, int face) {
        Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        Map<TerminalFluidKey, Long> fluids = new LinkedHashMap<TerminalFluidKey, Long>();
        if (!world.blockExists(x, y, z)) {
            return new Result("?", items, fluids, false);
        }
        String title = StellarPocket.blockNameAt(world, x, y, z)
            .getUnformattedText();
        TileEntity tile = world.getTileEntity(x, y, z);
        boolean found;
        ConnectorRef connector = connectorAt(world, tile, x, y, z, part);
        if (connector != null) {
            // A connector shows what it reads: the block in front of it, not the network behind it.
            found = true;
            readConnector(connector, items, fluids);
        } else {
            found = readItems(world, tile, x, y, z, face, items);
            if (tile instanceof IFluidHandler) {
                found = true;
                readFluids((IFluidHandler) tile, face, fluids);
            }
        }
        return new Result(title, sortItems(items), sortFluids(fluids), found);
    }

    private static ConnectorRef connectorAt(World world, TileEntity tile, int x, int y, int z, int part) {
        if (tile instanceof TileEntityStorageConnector) {
            return ((TileEntityStorageConnector) tile).connectorRef(new WorldStorageWorld(world), x, y, z);
        }
        if (tile instanceof TileEntityCable && part >= 0
            && part < 6
            && ((TileEntityCable) tile).getPart(part) != null) {
            return ((TileEntityCable) tile).connectorRef(new WorldStorageWorld(world), x, y, z, part);
        }
        return null;
    }

    private static void readConnector(ConnectorRef connector, Map<ItemKey, Long> items,
        Map<TerminalFluidKey, Long> fluids) {
        StorageAccess.Storage storage = connector.reads() ? connector.storage() : null;
        if (storage != null) {
            for (Map.Entry<ItemKey, Long> entry : storage.list()
                .entrySet()) {
                if (!connector.hidden(entry.getKey())) {
                    items.put(entry.getKey(), entry.getValue());
                }
            }
        }
        if (connector.world()
            .isLoaded(connector.targetX(), connector.targetY(), connector.targetZ())) {
            TileEntity target = connector.world()
                .getTileEntity(connector.targetX(), connector.targetY(), connector.targetZ());
            if (target instanceof IFluidHandler) {
                readFluids((IFluidHandler) target, connector.targetSide(), fluids);
            }
        }
    }

    private static boolean readItems(World world, TileEntity tile, int x, int y, int z, int face,
        Map<ItemKey, Long> items) {
        StorageAccess.Storage storage = face >= 0 && face < 6
            ? StorageAccess.at(new WorldStorageWorld(world), x, y, z, face)
            : null;
        if (storage != null) {
            items.putAll(storage.list());
            return true;
        }
        if (tile instanceof IInventory) {
            items.putAll(StorageLogic.list(Collections.singletonList((IInventory) tile)));
            return true;
        }
        return false;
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

    static Map<ItemKey, Long> sortItems(Map<ItemKey, Long> items) {
        List<Map.Entry<ItemKey, Long>> entries = new ArrayList<Map.Entry<ItemKey, Long>>(items.entrySet());
        Collections.sort(entries, new Comparator<Map.Entry<ItemKey, Long>>() {

            @Override
            public int compare(Map.Entry<ItemKey, Long> first, Map.Entry<ItemKey, Long> second) {
                int byCount = Long.compare(
                    second.getValue()
                        .longValue(),
                    first.getValue()
                        .longValue());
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
            if (entry.getKey() == null || entry.getValue() == null
                || entry.getValue()
                    .longValue() <= 0L) {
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
                int byAmount = Long.compare(
                    second.getValue()
                        .longValue(),
                    first.getValue()
                        .longValue());
                if (byAmount != 0) {
                    return byAmount;
                }
                return String.valueOf(
                    first.getKey()
                        .sortKey())
                    .compareTo(
                        String.valueOf(
                            second.getKey()
                                .sortKey()));
            }
        });
        Map<TerminalFluidKey, Long> result = new LinkedHashMap<TerminalFluidKey, Long>();
        for (Map.Entry<TerminalFluidKey, Long> entry : entries) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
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
