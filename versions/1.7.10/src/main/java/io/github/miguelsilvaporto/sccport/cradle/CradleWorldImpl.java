/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Live world adapter for {@link CradleCore}; block reads always check blockExists so no chunk
 * is ever loaded by the cradle.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.forge.ForgeSounds;
import io.github.miguelsilvaporto.sccport.sparks.StarBurstPayload;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.fluid.FluidContainerAccess;

/** The game implementation of {@link CradleWorld} for one server tile entity. */
public final class CradleWorldImpl implements CradleWorld {

    private final World world;
    private int x;
    private int y;
    private int z;
    private int size;
    private final CradleCore core;
    private List<NetworkView> tickViews;
    private Map<NetworkView, NetworkFluids> tickFluids;

    public CradleWorldImpl(World world, int x, int y, int z, int size, CradleCore core) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.size = CradleCore.normalizeSize(size);
        this.core = core;
    }

    public World world() {
        return world;
    }

    public void setPosition(int x, int y, int z, int size) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.size = CradleCore.normalizeSize(size);
    }

    /** Resets the per-tick view/fluid caches; called once before {@link CradleCore#tick}. */
    public void beginTick() {
        tickViews = null;
        tickFluids = null;
    }

    private List<NetworkView> views() {
        if (tickViews == null) {
            tickViews = CradleNetwork.collectViews(world, x, y, z, size);
        }
        return tickViews;
    }

    private NetworkFluids fluids(NetworkView view) {
        if (tickFluids == null) {
            tickFluids = new IdentityHashMap<NetworkView, NetworkFluids>();
        }
        NetworkFluids fluids = tickFluids.get(view);
        if (fluids == null) {
            fluids = new NetworkFluids(view);
            tickFluids.put(view, fluids);
        }
        return fluids;
    }

    @Override
    public boolean blockLoaded(int bx, int by, int bz) {
        return world != null && !world.isRemote && world.blockExists(bx, by, bz);
    }

    @Override
    public long gameTime() {
        return world == null ? 0L : world.getTotalWorldTime();
    }

    @Override
    public long dayTime() {
        return world == null ? 0L : world.getWorldTime();
    }

    @Override
    public int moonPhase() {
        return world == null ? 0 : world.getMoonPhase();
    }

    @Override
    public boolean powerEnabled() {
        return CradleConfig.power();
    }

    @Override
    public Formation survey() {
        return CradleMultiblock.survey(world, x, y, z, size);
    }

    @Override
    public void applyFormed(boolean formed) {
        CradleMultiblock.applyFormed(world, x, y, z, size, formed);
    }

    @Override
    public void invalidateNetwork() {
        NetworkCache.invalidate(world);
    }

    @Override
    public void sync() {
        if (world != null && !world.isRemote && world.blockExists(x, y, z)) {
            world.markBlockForUpdate(x, y, z);
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile != null) {
                tile.markDirty();
            }
        }
    }

    @Override
    public void updateRedstone(boolean dying) {
        if (world == null || world.isRemote || !world.blockExists(x, y, z)) {
            return;
        }
        Block block = world.getBlock(x, y, z);
        if (block != null) {
            world.notifyBlocksOfNeighborChange(x, y, z, block);
        }
    }

    @Override
    public void playSound(String key, double sx, double sy, double sz, float volume, float pitch) {
        if (world == null || world.isRemote || key == null) {
            return;
        }
        if (key.startsWith("forge_")) {
            ForgeSounds.play(world, sx, sy, sz, key, volume, pitch);
        } else if (key.startsWith("harvester_")) {
            world.playSoundEffect(sx, sy, sz, "scc_sky:" + key, volume, pitch);
        } else {
            world.playSoundEffect(sx, sy, sz, key, volume, pitch);
        }
    }

    @Override
    public void burstAt(double bx, double by, double bz, int kind) {
        if (world != null && !world.isRemote) {
            StarBurstPayload.send(world, bx, by, bz, kind);
        }
    }

    @Override
    public void dropItem(double dx, double dy, double dz, ItemStack stack) {
        if (world == null || world.isRemote || stack == null || stack.stackSize <= 0) {
            return;
        }
        EntityItem entity = new EntityItem(world, dx, dy, dz, stack.copy());
        entity.delayBeforeCanPickup = 10;
        world.spawnEntityInWorld(entity);
    }

    @Override
    public void destroyPart(int dx, int dy, int dz) {
        if (world == null || world.isRemote) {
            return;
        }
        int bx = x + dx;
        int by = y + dy;
        int bz = z + dz;
        if (!world.blockExists(bx, by, bz)) {
            return;
        }
        Block block = world.getBlock(bx, by, bz);
        if (block instanceof BlockConfinementCoil || block instanceof BlockCradleObelisk) {
            world.func_147480_a(bx, by, bz, true);
        }
    }

    @Override
    public void explode() {
        if (world != null && !world.isRemote) {
            world.createExplosion(null, x + 0.5D, y + 2.5D, z + 0.5D, 4.0F, true);
        }
    }

    @Override
    public void log(String area, String message) {
        SccPort.LOG.info("[{}] {}", area, message);
    }

    // ------------------------------------------------------------------ network

    @Override
    public boolean hasNetwork() {
        return !views().isEmpty();
    }

    @Override
    public boolean networkOnline() {
        return CradleNetwork.online(world, views());
    }

    @Override
    public boolean hasPowerSource() {
        return CradleNetwork.hasSource(world, views());
    }

    @Override
    public long drawPower(long wanted, boolean simulate) {
        return CradleNetwork.draw(world, views(), wanted, simulate);
    }

    @Override
    public long givePower(long amount) {
        return CradleNetwork.give(world, views(), amount);
    }

    @Override
    public long pushOut(long amount) {
        return CradleNetwork.pushOut(world, x, y, z, amount);
    }

    @Override
    public long powerStored() {
        return CradleNetwork.stored(world, views());
    }

    @Override
    public long networkKey() {
        return CradleNetwork.networkKey(world, views());
    }

    @Override
    public List<CradleCore> loadedCradles() {
        return CradleTracker.loaded(world);
    }

    @Override
    public boolean isFluidItem(Item item) {
        return CradleFluid.isFluidItem(item);
    }

    @Override
    public long drainFluid(Item containerItem, long amountMb, boolean simulate) {
        FluidContainerAccess.ItemFluid fluid = CradleFluid.fluidOf(containerItem);
        if (fluid == null || fluid.getKey() == null || amountMb <= 0L) {
            return 0L;
        }
        long remaining = amountMb;
        long drained = 0L;
        for (NetworkView view : views()) {
            if (remaining <= 0L) {
                break;
            }
            long got = fluids(view).drain(fluid.getKey(), remaining, simulate);
            if (got > 0L) {
                got = Math.min(got, remaining);
                drained += got;
                remaining -= got;
            }
        }
        return drained;
    }

    @Override
    public ItemStack extractNetwork(Item item, int max) {
        if (item == null || max <= 0) {
            return null;
        }
        for (NetworkView view : views()) {
            if (core != null) {
                view.keepFresh(core);
            }
            Map<ItemKey, Long> stock = view.list();
            if (stock == null || stock.isEmpty()) {
                continue;
            }
            for (ItemKey key : stock.keySet()) {
                if (key == null || key.getItem() != item) {
                    continue;
                }
                ItemStack got = view.extract(key, max, false);
                if (got != null && got.stackSize > 0) {
                    if (got.stackSize > max) {
                        ItemStack extra = got.splitStack(got.stackSize - max);
                        ItemStack remainder = insertNetwork(extra);
                        if (remainder != null && remainder.stackSize > 0) {
                            dropItem(x + 0.5D, y + 1.2D, z + 0.5D, remainder);
                        }
                    }
                    return got;
                }
            }
        }
        return null;
    }

    @Override
    public long countNetworkItem(Item item) {
        if (item == null) {
            return 0L;
        }
        long total = 0L;
        for (NetworkView view : views()) {
            Map<ItemKey, Long> stock = view.list();
            if (stock == null) {
                continue;
            }
            for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
                ItemKey key = entry.getKey();
                Long count = entry.getValue();
                if (key != null && key.getItem() == item && count != null && count.longValue() > 0L) {
                    total += count.longValue();
                }
            }
        }
        return total;
    }

    @Override
    public ItemStack insertNetwork(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return null;
        }
        List<NetworkView> views = views();
        if (views.isEmpty()) {
            return stack.copy();
        }
        ItemStack remaining = stack.copy();
        for (NetworkView view : views) {
            if (remaining == null || remaining.stackSize <= 0) {
                return null;
            }
            ItemStack result = view.insert(remaining, false);
            if (result == null || result.stackSize <= 0) {
                return null;
            }
            remaining = result;
        }
        return remaining;
    }

    @Override
    public boolean orderBusy(Item item) {
        return CradleNetwork.orderBusy(world, views(), item);
    }

    @Override
    public boolean orderItem(Item item, int amount) {
        return CradleNetwork.order(world, views(), item, amount);
    }
}
