package io.github.miguelsilvaporto.sccport.vault;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.fluid.FluidStackFactory;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;

/**
 * "Empty out" action of a storage block's window: moves contents into the rest of the network
 * (never back into the block being emptied), keeping what finds no room. Adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), {@code SccStorageBlockEntity.drainIntoNetwork()}.
 */
public final class VaultDrain {

    private VaultDrain() {}

    private static boolean ready(NetworkView view, Object owner) {
        if (view == null) {
            return false;
        }
        view.keepFresh(owner);
        return !view.isDiscovering() || view.readMissing();
    }

    public static long drain(EntityPlayer player, ConnectorRef ref) {
        if (player == null || ref == null || !ref.alive() || !ref.targetsSelf()) {
            return 0L;
        }
        World world = player.worldObj;
        if (world == null || world.isRemote) {
            return 0L;
        }
        TileEntity tile = world.getTileEntity(ref.x(), ref.y(), ref.z());
        if (!(tile instanceof TileEntityVaultStorage)) {
            return 0L;
        }
        if (!SccSecurity.check(player, world, ref.x(), ref.y(), ref.z(), SccSecurity.Right.BUILD)) {
            return 0L;
        }
        TileEntityVaultStorage vault = (TileEntityVaultStorage) tile;
        NetworkView view = NetworkCache.view(world, ref.x(), ref.y(), ref.z());
        if (view == null) {
            tell(player, "scc.msg.storage.drained.none");
            return 0L;
        }
        if (!ready(view, player == null ? vault : player)) {
            tell(player, "scc.craft.msg.network_reading");
            return 0L;
        }
        long moved;
        switch (vault.kind()) {
            case ITEM:
                moved = drainItems(player, (TileEntityItemVault) vault, view, ref);
                break;
            case FLUID:
                moved = drainFluids((TileEntityFluidVault) vault, view, ref);
                break;
            default:
                moved = drainEnergy(vault, view, ref);
                break;
        }
        vault.markChanged();
        if (moved > 0L) {
            if (vault.kind() == VaultKind.ITEM) {
                tell(player, "scc.msg.storage.drained", Long.valueOf(moved));
            } else if (vault.kind() == VaultKind.FLUID) {
                tell(player, "scc.msg.storage.drained.fluid", Long.valueOf(moved));
            } else {
                tell(player, "scc.msg.storage.drained.energy", Long.valueOf(moved));
            }
        } else {
            tell(player, "scc.msg.storage.drained.none");
        }
        return moved;
    }

    static long drainItems(EntityPlayer player, TileEntityItemVault vault, NetworkView view, ConnectorRef ref) {
        if (!ready(view, vault != null ? vault : view)) {
            return 0L;
        }
        VaultItemStore store = vault.itemStore();
        if (store.stored() <= 0L) {
            return 0L;
        }
        ConnectorState state = ref.state();
        ConnectorState.Flow previous = state.flow();
        state.setFlow(ConnectorState.Flow.IMPORT);
        Map<ConnectorState, ConnectorState.Flow> silenced = silenceSharedTargets(view, vault);
        long moved = 0L;
        try {
            List<VaultItemStore.Entry> snapshot = store.entries();
            for (VaultItemStore.Entry entry : snapshot) {
                ItemKey key = entry.key();
                ItemStack prototype = key.toStack(1);
                int maxStack = prototype.getMaxStackSize();
                if (maxStack <= 0) {
                    maxStack = 64;
                }
                long remaining = entry.count();
                while (remaining > 0L) {
                    int chunk = (int) Math.min(remaining, maxStack);
                    long taken = store.extractKey(key, chunk, false);
                    if (taken <= 0L) {
                        break;
                    }
                    ItemStack outgoing = key.toStack((int) taken);
                    ItemStack left = view.insert(outgoing, false);
                    int leftCount = left == null ? 0 : left.stackSize;
                    if (leftCount > 0) {
                        store.insertKey(key, leftCount, false);
                    }
                    moved += taken - leftCount;
                    remaining -= taken;
                    if (leftCount > 0 || taken < chunk) {
                        remaining = 0L;
                    }
                }
            }
        } finally {
            restoreSilenced(silenced);
            state.setFlow(previous);
        }
        return moved;
    }

    static long drainFluids(TileEntityFluidVault vault, NetworkView view, ConnectorRef ref) {
        return drainFluids(vault, view, ref, FluidStackFactory.FORGE);
    }

    static long drainFluids(TileEntityFluidVault vault, NetworkView view, ConnectorRef ref, FluidStackFactory stacks) {
        if (!ready(view, vault != null ? vault : view)) {
            return 0L;
        }
        VaultFluidStore store = vault.fluidStore();
        if (store.totalAmount() <= 0L) {
            return 0L;
        }
        ConnectorState state = ref.state();
        ConnectorState.Flow previous = state.flow();
        state.setFlow(ConnectorState.Flow.IMPORT);
        Map<ConnectorState, ConnectorState.Flow> silenced = silenceSharedTargets(view, vault);
        long moved = 0L;
        try {
            // Build after the temporary flow change so this block is not a target of its own drain.
            NetworkFluids fluids = new NetworkFluids(view, stacks);
            List<VaultFluidStore.Entry> snapshot = store.entries();
            for (VaultFluidStore.Entry entry : snapshot) {
                TerminalFluidKey key = TerminalFluidKey.of(
                    entry.key()
                        .getFluid(),
                    entry.key()
                        .getTag());
                if (key == null || entry.amount() <= 0) {
                    continue;
                }
                long remaining = entry.amount();
                // FluidNode fills at most one reported tank per call; repeat until the rest of
                // the network refuses or the whole entry moved.
                for (int call = 0; call < 64 && remaining > 0L; call++) {
                    long accepted = fluids.fill(key, remaining, false);
                    if (accepted <= 0L) {
                        break;
                    }
                    long removed = store.drainKey(entry.key(), accepted, false);
                    if (removed <= 0L) {
                        break;
                    }
                    moved += removed;
                    remaining -= removed;
                }
            }
        } finally {
            restoreSilenced(silenced);
            state.setFlow(previous);
        }
        return moved;
    }

    static long drainEnergy(TileEntityVaultStorage vault, NetworkView view, ConnectorRef ref) {
        if (!ready(view, vault != null ? vault : view)) {
            return 0L;
        }
        TileEntityEnergyVault source = (TileEntityEnergyVault) vault;
        if (source.storedExact() <= 0L) {
            return 0L;
        }
        ConnectorState state = ref.state();
        ConnectorState.Flow previous = state.flow();
        state.setFlow(ConnectorState.Flow.IMPORT);
        long moved = 0L;
        try {
            long remaining = source.storedExact();
            for (ConnectorRef other : view.storages()) {
                if (remaining <= 0L) {
                    break;
                }
                if (!other.alive() || other.x() == ref.x() && other.y() == ref.y() && other.z() == ref.z()
                    || !other.writes()) {
                    continue;
                }
                TileEntity tile;
                try {
                    tile = other.world()
                        .getTileEntity(other.targetX(), other.targetY(), other.targetZ());
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.VAULT,
                        "Vault drain operation failed",
                        ignored);
                    tile = null;
                }
                if (!(tile instanceof TileEntityEnergyVault) || tile == source) {
                    continue;
                }
                TileEntityEnergyVault target = (TileEntityEnergyVault) tile;
                long simulated = target.energyStore()
                    .give(remaining, true);
                if (simulated <= 0L) {
                    continue;
                }
                long taken = source.takeEnergy(simulated, false);
                if (taken <= 0L) {
                    continue;
                }
                long given = target.energyStore()
                    .give(taken, false);
                if (given < taken) {
                    source.giveEnergy(taken - given, false);
                }
                moved += given;
                remaining -= given;
                if (given <= 0L) {
                    break;
                }
            }
        } finally {
            state.setFlow(previous);
        }
        return moved;
    }

    /**
     * Other connectors (for example a panel on a nearby cable) may point at the same vault block
     * being emptied. Their writes must be paused too, otherwise item/fluid insertion could put
     * what was just taken straight back into the source.
     */
    private static Map<ConnectorState, ConnectorState.Flow> silenceSharedTargets(NetworkView view,
        TileEntityVaultStorage vault) {
        Map<ConnectorState, ConnectorState.Flow> previous = new IdentityHashMap<ConnectorState, ConnectorState.Flow>();
        for (ConnectorRef connector : view.storages()) {
            if (connector.targetsSelf() || connector.targetX() != vault.xCoord
                || connector.targetY() != vault.yCoord
                || connector.targetZ() != vault.zCoord) {
                continue;
            }
            ConnectorState state = connector.state();
            if (state != null && !previous.containsKey(state)) {
                previous.put(state, state.flow());
                state.setFlow(ConnectorState.Flow.IMPORT);
            }
        }
        return previous;
    }

    private static void restoreSilenced(Map<ConnectorState, ConnectorState.Flow> previous) {
        for (Map.Entry<ConnectorState, ConnectorState.Flow> entry : previous.entrySet()) {
            entry.getKey()
                .setFlow(entry.getValue());
        }
    }

    private static void tell(EntityPlayer player, String key, Object... args) {
        if (player != null) {
            player.addChatMessage(new ChatComponentTranslation(key, args));
        }
    }
}
