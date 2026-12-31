/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side resolution of the linked antenna and network for restocking and magnet pickup,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/RestockTicker.java,
 * network/MagnetPickup.java and network/WirelessAccess.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wireless;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityNetworkAntenna;

/** Resolved antenna and network of a player's wireless terminal, used on the server only. */
final class RestockAccess {

    static final class Context {

        final TileEntityNetworkAntenna antenna;
        final NetworkView view;

        Context(TileEntityNetworkAntenna antenna, NetworkView view) {
            this.antenna = antenna;
            this.view = view;
        }
    }

    private RestockAccess() {}

    /**
     * Returns the linked antenna and its network when the terminal exists, the antenna is loaded
     * and in range, the security right is granted and the linked controller (if any) is online.
     */
    static Context resolve(EntityPlayer player, ItemStack terminal, SccSecurity.Right right, boolean requireStorage) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote || terminal == null) {
            return null;
        }
        TileEntityNetworkAntenna antenna = WirelessAccess.antenna(player, terminal);
        if (antenna == null || antenna.getWorldObj() == null || antenna.getWorldObj().isRemote) {
            return null;
        }
        if (!WirelessAccess.inRange(player, antenna)) {
            return null;
        }
        World world = antenna.getWorldObj();
        if (!world.blockExists(antenna.xCoord, antenna.yCoord, antenna.zCoord)) {
            return null;
        }
        NetworkView view;
        try {
            view = NetworkCache.view(world, antenna.xCoord, antenna.yCoord, antenna.zCoord);
        } catch (Throwable ignored) {
            return null;
        }
        if (view == null || !online(view)) {
            return null;
        }
        if (requireStorage && view.storages()
            .isEmpty()) {
            return null;
        }
        if (!SccSecurity.may(player, view, right)) {
            return null;
        }
        return new Context(antenna, view);
    }

    /** True while the controller, if there is one, has not gone offline. */
    static boolean online(NetworkView view) {
        if (view == null) {
            return false;
        }
        TileEntityCalculatorController controller = SccSecurity.firstController(view);
        return controller == null || controller.isOnline();
    }

    static boolean hasStorage(NetworkView view) {
        return view != null && !view.storages()
            .isEmpty();
    }
}
