package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;

import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluids;

class NetworkFluidStoreTest {

    @Test
    void planningSeesACopyAndCraftingMovesTheRealFluid() {
        Fluid oil = new Fluid("test_order_oil");
        final Map<TerminalFluidKey, Long> tank = new HashMap<TerminalFluidKey, Long>();
        tank.put(TerminalFluidKey.of(oil), Long.valueOf(3000L));
        TerminalFluids tanks = new TerminalFluids() {

            @Override
            public Map<TerminalFluidKey, Long> list() {
                return tank;
            }

            @Override
            public long drain(TerminalFluidKey fluid, long amount, boolean simulate) {
                long have = tank.containsKey(fluid) ? tank.get(fluid) : 0L;
                long moved = Math.min(have, amount);
                if (!simulate) {
                    tank.put(fluid, have - moved);
                }
                return moved;
            }

            @Override
            public long fill(TerminalFluidKey fluid, long amount, boolean simulate) {
                return 0L;
            }
        };
        FluidKey key = FluidKey.of(oil, null);
        FluidStore copy = NetworkFluidStore.snapshot(tanks);
        assertEquals(3000L, copy.getAmount(key));
        assertEquals(0L, copy.drain(key, 1000L, false));
        FluidStore live = new NetworkFluidStore(tanks);
        assertEquals(1000L, live.drain(key, 1000L, false));
        assertEquals(2000L, live.getAmount(key));
        assertEquals(3000L, copy.getAmount(key));
    }
}
