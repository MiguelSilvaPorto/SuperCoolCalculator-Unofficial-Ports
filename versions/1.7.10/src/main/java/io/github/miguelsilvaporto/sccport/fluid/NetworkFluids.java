package io.github.miguelsilvaporto.sccport.fluid;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.IFluidHandler;

import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageAccess;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluids;

/** All tanks that the connectors of a network touch. Made for one look or one click, never kept. */
public final class NetworkFluids implements TerminalFluids {

    private final FluidNetwork stored = new FluidNetwork();
    private final FluidNetwork open = new FluidNetwork();

    public NetworkFluids(NetworkView network) {
        this(network, FluidStackFactory.FORGE);
    }

    public NetworkFluids(NetworkView network, FluidStackFactory stacks) {
        for (ConnectorRef connector : network.storages()) {
            FluidSide tank = tankOf(connector, stacks);
            if (tank == null) {
                continue;
            }
            if (connector.reads()) {
                stored.add(
                    tank,
                    tank.identity(),
                    connector.state()
                        .extractPriority());
            }
            if (connector.writes()) {
                open.add(
                    tank,
                    tank.identity(),
                    connector.state()
                        .priority());
            }
        }
    }

    private static FluidSide tankOf(ConnectorRef connector, FluidStackFactory stacks) {
        StorageWorld world = connector.world();
        int x = connector.targetX();
        int y = connector.targetY();
        int z = connector.targetZ();
        try {
            if (!connector.alive() || !world.isLoaded(x, y, z)) {
                return null;
            }
            TileEntity tile = world.getTileEntity(x, y, z);
            FluidSide me = StorageAccess.meFluids(tile, connector.targetSide());
            if (me != null) {
                return me;
            }
            return tile instanceof IFluidHandler
                ? new ForgeFluidSide(
                    (IFluidHandler) tile,
                    ForgeDirection.getOrientation(connector.targetSide()),
                    stacks)
                : null;
        } catch (RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return null;
        }
    }

    /** Readable side of the network, used by the wireless restock fluid refill. */
    public FluidNetwork storedNetwork() {
        return stored;
    }

    /** Writable side of the network. */
    public FluidNetwork openNetwork() {
        return open;
    }

    @Override
    public Map<TerminalFluidKey, Long> list() {
        if (stored.size() == 0) {
            return Collections.emptyMap();
        }
        Map<TerminalFluidKey, Long> result = new LinkedHashMap<TerminalFluidKey, Long>();
        for (Map.Entry<FluidKey, Long> entry : stored.list()
            .entrySet()) {
            FluidKey key = entry.getKey();
            result.put(TerminalFluidKey.of(key.getFluid(), key.getTag()), entry.getValue());
        }
        return result;
    }

    @Override
    public long drain(TerminalFluidKey fluid, long amount, boolean simulate) {
        return stored.drain(FluidKey.of(fluid.getFluid(), fluid.getTag()), amount, simulate);
    }

    @Override
    public long fill(TerminalFluidKey fluid, long amount, boolean simulate) {
        return open.fill(FluidKey.of(fluid.getFluid(), fluid.getTag()), amount, simulate);
    }
}
