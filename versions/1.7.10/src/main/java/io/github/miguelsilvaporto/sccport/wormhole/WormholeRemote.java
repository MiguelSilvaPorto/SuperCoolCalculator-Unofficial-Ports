/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wormhole Remote rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholeRemote.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import java.util.Collections;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityNetworkAntenna;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;

/** Link resolution, range, remote list data and pocket rift opening. */
public final class WormholeRemote {

    /** Data shown in the remote window. */
    public static final class WindowData {

        private final List<WormholeDestination> targets;
        private final long stored;
        private final int cooldown;

        WindowData(List<WormholeDestination> targets, long stored, int cooldown) {
            this.targets = Collections.unmodifiableList(targets);
            this.stored = stored;
            this.cooldown = cooldown;
        }

        public List<WormholeDestination> targets() {
            return targets;
        }

        public long stored() {
            return stored;
        }

        public int cooldown() {
            return cooldown;
        }
    }

    private static final class Link {

        final WormholeNetworks.Visit visit;
        final World linkWorld;
        final int dimension;
        final int x;
        final int y;
        final int z;

        Link(WormholeNetworks.Visit visit, World linkWorld, int dimension, int x, int y, int z) {
            this.visit = visit;
            this.linkWorld = linkWorld;
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private WormholeRemote() {}

    public static ItemStack held(EntityPlayer player) {
        if (player == null) {
            return null;
        }
        ItemStack stack = player.getCurrentEquippedItem();
        return stack != null && stack.getItem() instanceof ItemWormholeRemote ? stack : null;
    }

    private static Link link(EntityPlayerMP player, ItemStack stack) {
        return resolveLink(player, stack, true);
    }

    private static Link resolveLink(EntityPlayerMP player, ItemStack stack, boolean notify) {
        if (player == null || player.worldObj == null || stack == null) {
            return null;
        }
        WirelessLink link = WirelessLink.read(stack);
        if (link == null) {
            if (notify) {
                WormholeText.say(player, "scc.msg.wormhole_remote.unlinked");
            }
            return null;
        }
        World target = WormholeNetworks.worldFor(player.worldObj, link.dimension());
        if (target == null || target.isRemote || !target.blockExists(link.x(), link.y(), link.z())) {
            if (notify) {
                WormholeText.warn(player, "scc.msg.wormhole_remote.nolink");
            }
            return null;
        }
        TileEntity tile = target.getTileEntity(link.x(), link.y(), link.z());
        int playerDim = player.worldObj.provider == null ? 0 : player.worldObj.provider.dimensionId;
        if (tile instanceof TileEntityNetworkAntenna) {
            TileEntityNetworkAntenna antenna = (TileEntityNetworkAntenna) tile;
            if (!antenna.reaches(playerDim, player.posX, player.posY + 0.5D, player.posZ)) {
                if (notify) {
                    WormholeText.warn(player, "scc.msg.wireless.outofrange", Integer.valueOf(antenna.range()));
                }
                return null;
            }
            WormholeNetworks.Visit visit = WormholeNetworks.visit(target, link.x(), link.y(), link.z());
            return new Link(visit, target, link.dimension(), link.x(), link.y(), link.z());
        }
        if (tile instanceof TileEntityWormholeGate) {
            WormholeNetworks.Visit visit = WormholeNetworks.visit(target, link.x(), link.y(), link.z());
            if (!gateInRange(player, visit, target, link.x(), link.y(), link.z(), playerDim)) {
                if (notify) {
                    WormholeText
                        .warn(player, "scc.msg.wormhole_remote.range", Integer.valueOf(WormholeRules.REMOTE_RANGE));
                }
                return null;
            }
            return new Link(visit, target, link.dimension(), link.x(), link.y(), link.z());
        }
        if (notify) {
            WormholeText.warn(player, "scc.msg.wormhole_remote.nolink");
        }
        return null;
    }

    private static boolean gateInRange(EntityPlayerMP player, WormholeNetworks.Visit visit, World linkWorld, int gateX,
        int gateY, int gateZ, int playerDim) {
        for (WormholeNetworks.Segment segment : visit.segments()) {
            World world = segment.world();
            if (world == null || world.provider == null) {
                continue;
            }
            for (NetworkView.Site site : segment.view()
                .sites()) {
                if (!world.blockExists(site.x(), site.y(), site.z())) {
                    continue;
                }
                TileEntity tile = world.getTileEntity(site.x(), site.y(), site.z());
                if (tile instanceof TileEntityNetworkAntenna) {
                    TileEntityNetworkAntenna antenna = (TileEntityNetworkAntenna) tile;
                    if (antenna.reaches(playerDim, player.posX, player.posY + 0.5D, player.posZ)) {
                        return true;
                    }
                }
            }
        }
        if (player.worldObj != linkWorld) {
            return false;
        }
        double dx = player.posX - (gateX + 0.5D);
        double dy = player.posY + 0.5D - (gateY + 0.5D);
        double dz = player.posZ - (gateZ + 0.5D);
        double limit = WormholeRules.REMOTE_RANGE;
        return dx * dx + dy * dy + dz * dz <= limit * limit;
    }

    private static NetworkView localView(Link link) {
        try {
            return NetworkCache.view(link.linkWorld, link.x, link.y, link.z);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void openList(EntityPlayerMP player, ItemStack stack) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        Link link = link(player, stack);
        if (link == null) {
            return;
        }
        ControllerConfig config = ControllerConfig.get();
        int departureDim = player.worldObj.provider == null ? 0 : player.worldObj.provider.dimensionId;
        if (WormholeRules.departureForbidden(config, departureDim)) {
            WormholeText.warn(player, "scc.msg.wormhole.forbidden", WormholeText.dimensionComponent(departureDim));
            return;
        }
        if (!link.visit.online()) {
            WormholeText.warn(player, "scc.msg.wormhole.offline");
            return;
        }
        NetworkView view = localView(link);
        if (view != null) {
            if (!SccSecurity.check(player, view, SccSecurity.Right.BUILD)) {
                return;
            }
        } else if (!SccSecurity.check(player, link.linkWorld, link.x, link.y, link.z, SccSecurity.Right.BUILD)) {
            return;
        }
        player.openGui(
            WormholeMod.instance,
            WormholeMod.GUI_REMOTE,
            player.worldObj,
            MathHelper.floor_double(player.posX),
            MathHelper.floor_double(player.posY),
            MathHelper.floor_double(player.posZ));
    }

    /** Rebuilds the current remote window data for the server container. */
    public static WindowData windowData(EntityPlayerMP player) {
        ItemStack stack = held(player);
        if (stack == null) {
            return null;
        }
        Link link = resolveLink(player, stack, false);
        if (link == null) {
            return null;
        }
        List<WormholeDestination> targets = targets(player, link, ControllerConfig.get());
        return new WindowData(targets, WormholePower.spendable(link.visit), WormholeTravel.remoteCooldownLeft(player));
    }

    private static List<WormholeDestination> targets(EntityPlayerMP player, Link link, ControllerConfig config) {
        int departureDim = player.worldObj.provider == null ? 0 : player.worldObj.provider.dimensionId;
        return WormholeTravel.destinations(
            player.worldObj,
            link.visit,
            departureDim,
            MathHelper.floor_double(player.posX),
            MathHelper.floor_double(player.posY),
            MathHelper.floor_double(player.posZ),
            true,
            config.wormholeRemoteCost(),
            config);
    }

    public static boolean openPortal(EntityPlayerMP player, int targetDim, int targetX, int targetY, int targetZ) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote) {
            return false;
        }
        ItemStack stack = held(player);
        if (stack == null) {
            return false;
        }
        Link link = link(player, stack);
        if (link == null) {
            return false;
        }
        ControllerConfig config = ControllerConfig.get();
        int departureDim = player.worldObj.provider == null ? 0 : player.worldObj.provider.dimensionId;
        if (WormholeRules.departureForbidden(config, departureDim)) {
            WormholeText.warn(player, "scc.msg.wormhole.forbidden", WormholeText.dimensionComponent(departureDim));
            return false;
        }
        if (WormholeRules.targetForbidden(config, targetDim)) {
            WormholeText.warn(player, "scc.msg.wormhole.forbidden", WormholeText.dimensionComponent(targetDim));
            return false;
        }
        if (!link.visit.online()) {
            WormholeText.warn(player, "scc.msg.wormhole.offline");
            return false;
        }
        NetworkView view = localView(link);
        if (view != null) {
            if (!SccSecurity.check(player, view, SccSecurity.Right.BUILD)) {
                return false;
            }
        } else if (!SccSecurity.check(player, link.linkWorld, link.x, link.y, link.z, SccSecurity.Right.BUILD)) {
            return false;
        }
        int cooldown = WormholeTravel.remoteCooldownLeft(player);
        if (cooldown > 0) {
            WormholeText.warn(
                player,
                "scc.msg.wormhole_remote.cooldown",
                Integer.valueOf(WormholeRules.cooldownSeconds(cooldown)));
            return false;
        }
        WormholeDestination target = null;
        for (WormholeDestination each : targets(player, link, config)) {
            if (each.isAt(targetDim, targetX, targetY, targetZ)) {
                target = each;
                break;
            }
        }
        if (target == null) {
            WormholeText.warn(player, "scc.msg.wormhole.gone");
            return false;
        }
        WormholeTravel.Arrival arrival = WormholeTravel.arrival(player, targetDim, targetX, targetY, targetZ);
        if (arrival == null) {
            return false;
        }
        Vec3 spot = WormholeLanding.portalSpot(player.worldObj, player);
        if (spot == null) {
            arrival.releaseChunkIfUnused();
            WormholeText.warn(player, "scc.msg.wormhole_remote.noroom");
            return false;
        }
        if (!WormholeProtection.mayPlaceAt(player, player.worldObj, spot.xCoord, spot.yCoord, spot.zCoord)) {
            arrival.releaseChunkIfUnused();
            WormholeText.warn(player, "scc.msg.wormhole_remote.protected");
            return false;
        }
        long cost = target.cost();
        if (cost > 0L) {
            long spendable = WormholePower.spendable(link.visit);
            long simulated = WormholePower.draw(link.visit, cost, true);
            if (simulated < cost) {
                WormholeText
                    .warn(player, "scc.msg.wormhole.nopower", WormholeText.num(cost), WormholeText.num(spendable));
                arrival.releaseChunkIfUnused();
                return false;
            }
            long drawn = WormholePower.draw(link.visit, cost, false);
            if (drawn < cost) {
                if (drawn > 0L) {
                    WormholePower.give(link.visit, drawn);
                }
                WormholeText.warn(
                    player,
                    "scc.msg.wormhole.nopower",
                    WormholeText.num(cost),
                    WormholeText.num(WormholePower.spendable(link.visit)));
                arrival.releaseChunkIfUnused();
                return false;
            }
        }
        String gateLabel = arrival.label();
        int gateColor = arrival.color();
        arrival.releaseChunkIfUnused();

        List<?> old = player.worldObj
            .getEntitiesWithinAABB(WormholePortalEntity.class, player.boundingBox.expand(64.0D, 64.0D, 64.0D));
        if (old != null) {
            for (Object each : old) {
                if (each instanceof WormholePortalEntity) {
                    WormholePortalEntity portal = (WormholePortalEntity) each;
                    if (player.getUniqueID()
                        .equals(portal.owner())) {
                        portal.close(null, false);
                    }
                }
            }
        }
        World world = player.worldObj;
        WormholePortalEntity portal = new WormholePortalEntity(world);
        portal.setLocationAndAngles(spot.xCoord, spot.yCoord, spot.zCoord, player.rotationYaw + 180.0F, 0.0F);
        portal.setup(
            player.getUniqueID(),
            targetDim,
            targetX,
            targetY,
            targetZ,
            gateLabel,
            link.dimension,
            link.x,
            link.y,
            link.z,
            cost,
            config.wormholeRemoteOpen() * 20,
            gateColor);
        if (!world.spawnEntityInWorld(portal)) {
            if (cost > 0L) {
                WormholePower.give(link.visit, cost);
            }
            WormholeText.warn(player, "scc.msg.wormhole_remote.noroom");
            return false;
        }
        player.closeContainer();
        WormholeTravel.setRemoteCooldown(player);
        WormholeText.say(
            player,
            "scc.msg.wormhole_remote.opened",
            WormholeText.gateComponent(gateLabel),
            WormholeText.num(cost),
            Integer.valueOf(config.wormholeRemoteOpen()));
        return true;
    }

    /** All gates the remote can currently see, used by tests and menu-like consumers. */
    public static List<WormholeDestination> destinationsForTest(EntityPlayerMP player) {
        ItemStack stack = held(player);
        if (stack == null) {
            return Collections.emptyList();
        }
        Link link = resolveLink(player, stack, false);
        return link == null ? Collections.<WormholeDestination>emptyList()
            : targets(player, link, ControllerConfig.get());
    }
}
