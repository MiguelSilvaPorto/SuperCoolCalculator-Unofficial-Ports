/*
 * Order execution and notifications of the Transfer Calculator, adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), FuelOrders/ExportOrders/TerminalBlockEntity job notices;
 * see licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.block;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.controller.ControllerRules;
import io.github.miguelsilvaporto.sccport.craft.CraftExecutor;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.order.OrderKeys;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.transfer.TransferFluidStore;
import io.github.miguelsilvaporto.sccport.transfer.TransferOrders;

/**
 * World/network backend of the Transfer Calculator's craft-for-export orders. Planning uses the
 * immutable stock/fluid snapshots from here on the order worker thread; execution and notices
 * happen on the server thread when the tracker drains the finished plan.
 */
final class TransferCalculatorOrders implements TransferOrders.Backend {

    private static final Map<World, TransferOrders> PER_WORLD = new WeakHashMap<World, TransferOrders>();

    private final TileEntityTransferCalculator tile;

    TransferCalculatorOrders(TileEntityTransferCalculator tile) {
        this.tile = tile;
    }

    /** The shared order tracker of one server world. */
    static TransferOrders service(World world) {
        if (world == null) {
            return null;
        }
        synchronized (PER_WORLD) {
            TransferOrders orders = PER_WORLD.get(world);
            if (orders == null) {
                orders = TransferOrders.shared(world);
                if (orders != null) {
                    PER_WORLD.put(world, orders);
                }
            }
            return orders;
        }
    }

    static void forget(World world) {
        if (world == null) {
            return;
        }
        synchronized (PER_WORLD) {
            PER_WORLD.remove(world);
        }
    }

    @Override
    public World world() {
        return tile == null ? null : tile.getWorldObj();
    }

    @Override
    public int anchorX() {
        return tile == null ? 0 : tile.xCoord;
    }

    @Override
    public int anchorY() {
        return tile == null ? 0 : tile.yCoord;
    }

    @Override
    public int anchorZ() {
        return tile == null ? 0 : tile.zCoord;
    }

    @Override
    public String networkKey() {
        NetworkView current = view();
        if (current == null) {
            return "";
        }
        return io.github.miguelsilvaporto.sccport.processing.WorldOrderHost.networkKeyOf(current);
    }

    private NetworkView view() {
        World world = world();
        if (world == null || tile == null) {
            return null;
        }
        try {
            return NetworkCache.view(world, tile.xCoord, tile.yCoord, tile.zCoord);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                "Transfer Calculator order operation failed",
                ignored);
            return null;
        }
    }

    @Override
    public long now() {
        World world = world();
        return world == null ? 0L : world.getTotalWorldTime();
    }

    @Override
    public Map<ItemKey, Long> stockSnapshot() {
        NetworkView current = view();
        if (current == null) {
            return Collections.emptyMap();
        }
        try {
            return new LinkedHashMap<ItemKey, Long>(current.list());
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                "Transfer Calculator order operation failed",
                ignored);
            return Collections.emptyMap();
        }
    }

    @Override
    public FluidStore fluidSnapshot() {
        NetworkView current = view();
        if (current == null) {
            return FluidStore.empty();
        }
        return new TransferFluidStore(new NetworkFluids(current)).snapshot();
    }

    @Override
    public RecipeSource recipeSource() {
        NetworkView current = view();
        io.github.miguelsilvaporto.sccport.order.NetworkPlanner planner = io.github.miguelsilvaporto.sccport.order.NetworkPlanner
            .of(world(), current);
        return planner == null ? RecipePreparer.current() : planner.source();
    }

    @Override
    public RecipeRules recipeRules() {
        NetworkView current = view();
        if (current == null) {
            return RecipeRules.EMPTY;
        }
        return ControllerRules.recipeRules(world(), current);
    }

    @Override
    public io.github.miguelsilvaporto.sccport.tag.NetworkTags networkTags() {
        NetworkView current = view();
        if (current == null) {
            return null;
        }
        return ControllerRules.networkTags(world(), current);
    }

    @Override
    public boolean hasTerminal() {
        NetworkView current = view();
        World world = world();
        if (current == null || world == null) {
            return false;
        }
        for (NetworkView.Site site : current.sites()) {
            try {
                if (!current.world()
                    .isLoaded(site.x(), site.y(), site.z())) {
                    continue;
                }
                TileEntity entity = current.world()
                    .getTileEntity(site.x(), site.y(), site.z());
                if (entity instanceof TileEntityStorageTerminal) {
                    return true;
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                    "Transfer Calculator order operation failed",
                    ignored);
                // An unreadable site must not stop the other sites.
            }
        }
        return false;
    }

    @Override
    public java.util.function.BooleanSupplier queue(ItemKey key, int amount, boolean quiet, CraftPlan plan) {
        World world = world();
        NetworkView current = world == null || world.isRemote ? null : view();
        if (current == null
            || io.github.miguelsilvaporto.sccport.crafter.CrafterOrderRouting.lacksCrafter(world, current, plan)) {
            return null;
        }
        long id = io.github.miguelsilvaporto.sccport.crafter.CrafterOrderRouting
            .queue(world, current, tile.xCoord, tile.yCoord, tile.zCoord, key, amount, "transfer", quiet, plan);
        return id < 0L ? null : () -> {
            NetworkView live = view();
            return id > 0L && live != null
                && io.github.miguelsilvaporto.sccport.order.OrderQueue.alive(world, live, id);
        };
    }

    @Override
    public ExecutionResult execute(CraftPlan plan) {
        World world = world();
        if (world == null || world.isRemote || tile == null || plan == null) {
            return null;
        }
        try {
            NetworkView current = NetworkCache.view(world, tile.xCoord, tile.yCoord, tile.zCoord);
            if (current == null
                || io.github.miguelsilvaporto.sccport.crafter.CrafterOrderRouting.lacksCrafter(world, current, plan)) {
                return null;
            }
            return CraftExecutor.execute(plan, current, new TransferFluidStore(new NetworkFluids(current)));
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                "Transfer Calculator order operation failed",
                ignored);
            return null;
        }
    }

    @Override
    public void deliverHomeless(Map<ItemKey, Long> items) {
        World world = world();
        if (world == null || world.isRemote || tile == null || items == null || items.isEmpty()) {
            return;
        }
        for (Map.Entry<ItemKey, Long> entry : items.entrySet()) {
            ItemKey key = entry.getKey();
            Long amountValue = entry.getValue();
            if (key == null || amountValue == null || amountValue.longValue() <= 0L) {
                continue;
            }
            long remaining = amountValue.longValue();
            ItemStack prototype = key.toStack(1);
            int maxStack = prototype == null || prototype.getItem() == null ? 0 : prototype.getMaxStackSize();
            if (maxStack <= 0) {
                maxStack = 64;
            }
            while (remaining > 0L) {
                int count = (int) Math.min(maxStack, remaining);
                ItemStack stack = key.toStack(count);
                if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                    break;
                }
                EntityItem entity = new EntityItem(
                    world,
                    tile.xCoord + 0.5D,
                    tile.yCoord + 0.5D,
                    tile.zCoord + 0.5D,
                    stack);
                entity.delayBeforeCanPickup = 0;
                world.spawnEntityInWorld(entity);
                remaining -= stack.stackSize;
            }
        }
    }

    @Override
    public void ordered(ItemKey key, int amount) {
        if (key == null || amount <= 0) {
            return;
        }
        String name = displayName(key);
        notifyPlayers(
            new ChatComponentTranslation(
                OrderKeys.MSG_ORDERED,
                io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(amount),
                name),
            true);
    }

    @Override
    public void failed(ItemKey key, int amount, String reason) {
        if (key == null) {
            return;
        }
        IChatComponent reasonText = reason != null && reason.startsWith("scc_") ? new ChatComponentTranslation(reason)
            : new ChatComponentText(reason == null ? "?" : reason);
        notifyPlayers(new ChatComponentTranslation(OrderKeys.MSG_FAILED, reasonText), false);
    }

    private void notifyPlayers(IChatComponent message, boolean placedSound) {
        World world = world();
        if (world == null || world.isRemote || tile == null) {
            return;
        }
        try {
            if (world.playerEntities != null) {
                for (Object object : world.playerEntities) {
                    if (object instanceof EntityPlayer) {
                        ((EntityPlayer) object).addChatMessage(message);
                    }
                }
            }
            if (placedSound) {
                world.playSoundEffect(
                    tile.xCoord + 0.5D,
                    tile.yCoord + 0.5D,
                    tile.zCoord + 0.5D,
                    SccPort.MODID + ":order_placed",
                    0.6F,
                    1.0F);
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                "Transfer Calculator order operation failed",
                ignored);
            // A notice must never break the transfer tick.
        }
    }

    private static String displayName(ItemKey key) {
        try {
            ItemStack stack = key.toStack(1);
            if (stack != null && stack.getItem() != null) {
                return stack.getDisplayName();
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                "Transfer Calculator order operation failed",
                ignored);
            // Fall through to the raw item name.
        }
        return String.valueOf(key);
    }
}
