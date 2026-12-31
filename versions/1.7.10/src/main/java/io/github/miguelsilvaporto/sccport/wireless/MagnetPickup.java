/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Magnet pickup of the wireless terminal adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/MagnetPickup.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wireless;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import io.github.miguelsilvaporto.sccport.NetworkEvents;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityNetworkAntenna;

/**
 * Items a player picks up go straight into the network while the linked terminal has the magnet
 * on. The state is cached for ten ticks per player, as in the original.
 *
 * <p>
 * 1.7.10's EntityItemPickupEvent is {@code @Cancelable}: taking everything empties the entity
 * stack, marks it dead and cancels the event so vanilla does not pick it up a second time. A
 * partial take leaves the remainder in the entity and does not cancel, so the normal pickup
 * adds that remainder to the player inventory right after the event. Nothing is lost or
 * duplicated.
 */
public final class MagnetPickup {

    private static final int CACHE_TICKS = 10;
    private static final Map<UUID, State> STATE = new HashMap<UUID, State>();

    private static final class State {

        final long tick;
        final TileEntityNetworkAntenna antenna;
        final ItemFilter filter;

        State(long tick, TileEntityNetworkAntenna antenna, ItemFilter filter) {
            this.tick = tick;
            this.antenna = antenna;
            this.filter = filter;
        }
    }

    public MagnetPickup() {}

    @SubscribeEvent
    public void onPickup(EntityItemPickupEvent event) {
        if (event == null || !(event.entityPlayer instanceof EntityPlayerMP) || event.item == null) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.entityPlayer;
        World world = player.worldObj;
        if (world == null || world.isRemote || event.item.isDead) {
            return;
        }
        EntityItem entity = event.item;
        if (entity.delayBeforeCanPickup > 0) {
            return;
        }
        String thrower = entity.func_145800_j();
        if (thrower != null && thrower.equals(player.getCommandSenderName())) {
            return;
        }
        ItemStack stack = entity.getEntityItem();
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return;
        }
        try {
            State state = state(player);
            if (state == null || state.antenna == null || state.antenna.isInvalid()) {
                return;
            }
            TileEntityNetworkAntenna antenna = state.antenna;
            World antennaWorld = antenna.getWorldObj();
            if (antennaWorld == null || antennaWorld.isRemote) {
                return;
            }
            NetworkView view = NetworkCache.view(antennaWorld, antenna.xCoord, antenna.yCoord, antenna.zCoord);
            if (view == null || !RestockAccess.online(view)
                || view.storages()
                    .isEmpty()) {
                return;
            }
            if (!SccSecurity.may(player, view, SccSecurity.Right.PUT)) {
                return;
            }
            if (state.filter != null && !state.filter.accepts(stack)) {
                return;
            }
            int before = stack.stackSize;
            ItemStack remainder = view.insert(stack.copy(), false);
            int remaining = remainder == null || remainder.getItem() == null ? 0 : remainder.stackSize;
            if (remaining < 0) {
                remaining = 0;
            }
            if (remaining > before) {
                remaining = before;
            }
            int moved = before - remaining;
            if (moved <= 0) {
                return;
            }
            if (remaining == 0) {
                stack.stackSize = 0;
                entity.setEntityItemStack(stack);
                entity.setDead();
                NetworkEvents.cancel(event);
            } else {
                stack.stackSize = remaining;
                entity.setEntityItemStack(stack);
            }
        } catch (Throwable error) {
            SccPort.LOG.warn("Magnet pickup failed for " + player.getCommandSenderName(), error);
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event != null && event.player != null) {
            STATE.remove(event.player.getUniqueID());
        }
    }

    private static State state(EntityPlayerMP player) {
        long now = player.worldObj.getTotalWorldTime();
        UUID id = player.getUniqueID();
        State cached = STATE.get(id);
        if (cached != null && now >= cached.tick && now - cached.tick < CACHE_TICKS) {
            return cached;
        }
        State fresh = lookup(player, now);
        STATE.put(id, fresh);
        return fresh;
    }

    private static State lookup(EntityPlayerMP player, long now) {
        ItemStack terminal = WirelessAccess.find(player, new WirelessAccess.TerminalFilter() {

            @Override
            public boolean accept(ItemStack stack) {
                return RestockConfig.of(stack)
                    .magnet();
            }
        });
        if (terminal == null) {
            return new State(now, null, null);
        }
        RestockConfig config = RestockConfig.of(terminal);
        RestockAccess.Context context = RestockAccess.resolve(player, terminal, SccSecurity.Right.PUT, true);
        if (context == null) {
            return new State(now, null, null);
        }
        ItemFilter filter = null;
        if (!config.magnetFilter()
            .isEmpty() || config.magnetBlacklist()) {
            filter = new ItemFilter();
            for (int i = 0; i < config.magnetFilter()
                .size() && i < 9; i++) {
                filter.set(
                    i,
                    config.magnetFilter()
                        .get(i));
            }
            filter.setBlacklist(config.magnetBlacklist());
        }
        return new State(now, context.antenna, filter);
    }

    /** Drops the cached state after the terminal or its filters changed. */
    public static void forget(EntityPlayerMP player) {
        if (player != null) {
            STATE.remove(player.getUniqueID());
        }
    }

    /** Test hook: clears every cached player state. */
    static void clear() {
        STATE.clear();
    }
}
