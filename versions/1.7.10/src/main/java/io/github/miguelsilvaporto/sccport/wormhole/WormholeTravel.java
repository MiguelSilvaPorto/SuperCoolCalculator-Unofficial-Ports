/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Gate travel rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholeTravel.java, with the 1.7.10 entity/passenger/chunk-lease additions required
 * by this port.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.Teleporter;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Server rules for gate destinations, arrivals, cooldowns and moving players with companions. */
public final class WormholeTravel {

    public static final String READY_AT = "scc_wormhole_ready";
    public static final String REMOTE_READY_AT = "scc_wormhole_remote_ready";
    public static final int MAX_COMPANIONS = 128;

    /** Test seam: the real implementation moves players/entities through Forge's server classes. */
    public interface Mover {

        boolean movePlayer(EntityPlayerMP player, World targetWorld, double x, double y, double z, float yaw,
            float pitch);

        boolean moveEntity(Entity entity, World targetWorld, double x, double y, double z, float yaw, float pitch);
    }

    static Mover mover = new RealMover();

    static void resetMoverForTest() {
        mover = new RealMover();
    }

    /** One resolved arrival: target world, target gate tile, safe spot and chunk lease. */
    public static final class Arrival {

        private final World world;
        private final int dimension;
        private final TileEntityWormholeGate gate;
        private final Vec3 spot;
        private final WormholeChunkLease lease;

        Arrival(World world, int dimension, TileEntityWormholeGate gate, Vec3 spot, WormholeChunkLease lease) {
            this.world = world;
            this.dimension = dimension;
            this.gate = gate;
            this.spot = spot;
            this.lease = lease;
        }

        public World world() {
            return world;
        }

        public int dimension() {
            return dimension;
        }

        public TileEntityWormholeGate gate() {
            return gate;
        }

        public Vec3 spot() {
            return spot;
        }

        public WormholeChunkLease lease() {
            return lease;
        }

        public String label() {
            return gate == null ? "" : gate.label();
        }

        public int color() {
            return gate == null ? 0 : gate.portalColor();
        }

        public void releaseChunkIfUnused() {
            if (lease != null) {
                lease.release();
            }
        }
    }

    /** One companion to move, with its original state for rollback. */
    private static final class Moving {

        final Entity entity;
        final Entity parent;
        final boolean leashed;
        final World oldWorld;
        final double oldX;
        final double oldY;
        final double oldZ;
        final float oldYaw;
        final float oldPitch;
        Vec3 spot;
        boolean moved;

        Moving(Entity entity, Entity parent, boolean leashed) {
            this.entity = entity;
            this.parent = parent;
            this.leashed = leashed;
            this.oldWorld = entity.worldObj;
            this.oldX = entity.posX;
            this.oldY = entity.posY;
            this.oldZ = entity.posZ;
            this.oldYaw = entity.rotationYaw;
            this.oldPitch = entity.rotationPitch;
        }
    }

    private static final class Plan {

        final List<Moving> companions;
        final Entity playerParent;
        final EntityPlayerMP player;

        Plan(EntityPlayerMP player, Entity playerParent, List<Moving> companions) {
            this.player = player;
            this.playerParent = playerParent;
            this.companions = companions;
        }

        void dismount() {
            if (player.ridingEntity != null) {
                player.mountEntity(null);
            }
            for (Moving moving : companions) {
                if (moving.entity.ridingEntity != null) {
                    moving.entity.mountEntity(null);
                }
            }
        }

        void remount() {
            for (Moving moving : companions) {
                if (moving.parent != null && moving.parent != player
                    && !moving.parent.isDead
                    && moving.entity.ridingEntity == null) {
                    moving.entity.mountEntity(moving.parent);
                }
            }
            if (playerParent != null && !playerParent.isDead && player.ridingEntity == null) {
                player.mountEntity(playerParent);
            }
        }

        void clearLeashes() {
            for (Moving moving : companions) {
                if (moving.leashed && moving.entity instanceof EntityLiving) {
                    ((EntityLiving) moving.entity).clearLeashed(true, false);
                }
            }
        }

        void restoreLeashes() {
            for (Moving moving : companions) {
                if (moving.leashed && moving.entity instanceof EntityLiving && !moving.entity.isDead) {
                    ((EntityLiving) moving.entity).setLeashedToEntity(player, true);
                }
            }
        }
    }

    private WormholeTravel() {}

    // ------------------------------------------------------------------ destinations and cooldowns

    public static List<WormholeDestination> destinationsForGate(TileEntityWormholeGate gate) {
        if (gate == null || gate.getWorldObj() == null || gate.getWorldObj().isRemote) {
            return Collections.emptyList();
        }
        World world = gate.getWorldObj();
        int dim = world.provider == null ? 0 : world.provider.dimensionId;
        WormholeNetworks.Visit visit = WormholeNetworks.visit(world, gate.xCoord, gate.yCoord, gate.zCoord);
        return destinations(
            world,
            visit,
            dim,
            gate.xCoord,
            gate.yCoord,
            gate.zCoord,
            false,
            100,
            ControllerConfig.get());
    }

    public static List<WormholeDestination> destinations(World departureWorld, WormholeNetworks.Visit visit,
        int fromDim, int fx, int fy, int fz, boolean includeSelf, int percent, ControllerConfig config) {
        if (config == null) {
            config = ControllerConfig.get();
        }
        List<WormholeDestination> result = new ArrayList<WormholeDestination>();
        if (departureWorld == null || visit == null || WormholeRules.departureForbidden(config, fromDim)) {
            return result;
        }
        Map<String, GateSlot> gates = new LinkedHashMap<String, GateSlot>();
        for (WormholeNetworks.Segment segment : visit.segments()) {
            World world = segment.world();
            if (world == null || world.provider == null || world.isRemote) {
                continue;
            }
            int dim = world.provider.dimensionId;
            for (NetworkView.Site site : segment.view()
                .sites()) {
                if (!world.blockExists(site.x(), site.y(), site.z())) {
                    continue;
                }
                TileEntity tile = world.getTileEntity(site.x(), site.y(), site.z());
                if (tile instanceof TileEntityWormholeGate) {
                    String key = gateKey(dim, site.x(), site.y(), site.z());
                    if (!gates.containsKey(key) && gates.size() < WormholeRules.MAX_REMOTE_DESTINATIONS) {
                        gates.put(
                            key,
                            new GateSlot(dim, site.x(), site.y(), site.z(), ((TileEntityWormholeGate) tile).label()));
                    }
                }
            }
        }
        WormholeGates registry = WormholeGates.get(departureWorld);
        String network = visit.networkKey();
        if (registry != null && !network.isEmpty()) {
            for (WormholeGateStore.Entry entry : registry.ofNetwork(network)) {
                String key = gateKey(entry.dimension(), entry.x(), entry.y(), entry.z());
                if (!gates.containsKey(key) && gates.size() < WormholeRules.MAX_REMOTE_DESTINATIONS) {
                    gates.put(key, new GateSlot(entry.dimension(), entry.x(), entry.y(), entry.z(), entry.label()));
                }
            }
        }
        for (GateSlot gate : gates.values()) {
            if (!includeSelf && gate.dimension == fromDim && gate.x == fx && gate.y == fy && gate.z == fz) {
                continue;
            }
            if (WormholeRules.targetForbidden(config, gate.dimension)) {
                continue;
            }
            int distance = WormholeRules.distance(fromDim, fx, fy, fz, gate.dimension, gate.x, gate.y, gate.z);
            long cost = WormholeRules.gateCost(config, fromDim, fx, fy, fz, gate.dimension, gate.x, gate.y, gate.z);
            if (percent != 100) {
                cost = WormholeRules.percent(cost, percent);
            }
            result.add(new WormholeDestination(gate.dimension, gate.x, gate.y, gate.z, gate.label, cost, distance));
        }
        return result;
    }

    private static final class GateSlot {

        final int dimension;
        final int x;
        final int y;
        final int z;
        final String label;

        GateSlot(int dimension, int x, int y, int z, String label) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.label = label == null ? "" : label;
        }
    }

    private static String gateKey(int dim, int x, int y, int z) {
        return dim + ":" + x + ":" + y + ":" + z;
    }

    public static int cooldownLeft(EntityPlayer player) {
        if (player == null) {
            return 0;
        }
        ControllerConfig config = ControllerConfig.get();
        long now = overworldTime(player.worldObj);
        long ready = player.getEntityData()
            .getLong(READY_AT);
        return WormholeRules.cooldownTicks(ready, now, config.wormholeCooldown());
    }

    public static int remoteCooldownLeft(EntityPlayer player) {
        if (player == null) {
            return 0;
        }
        ControllerConfig config = ControllerConfig.get();
        long now = overworldTime(player.worldObj);
        long ready = player.getEntityData()
            .getLong(REMOTE_READY_AT);
        return WormholeRules.cooldownTicks(ready, now, config.wormholeRemoteCooldown());
    }

    public static void setGateCooldown(EntityPlayer player) {
        if (player == null) {
            return;
        }
        ControllerConfig config = ControllerConfig.get();
        player.getEntityData()
            .setLong(READY_AT, overworldTime(player.worldObj) + config.wormholeCooldown() * 20L);
    }

    public static void setRemoteCooldown(EntityPlayer player) {
        if (player == null) {
            return;
        }
        ControllerConfig config = ControllerConfig.get();
        player.getEntityData()
            .setLong(REMOTE_READY_AT, overworldTime(player.worldObj) + config.wormholeRemoteCooldown() * 20L);
    }

    public static long overworldTime(World world) {
        if (world == null) {
            return 0L;
        }
        World overworld = WormholeNetworks.worldFor(world, 0);
        if (overworld != null) {
            return overworld.getTotalWorldTime();
        }
        return world.getTotalWorldTime();
    }

    // ------------------------------------------------------------------ arrival and jump

    public static Arrival arrival(EntityPlayerMP player, int targetDim, int x, int y, int z) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote) {
            return null;
        }
        World target = WormholeNetworks.worldFor(player.worldObj, targetDim);
        if (target == null || target.isRemote) {
            WormholeText.warn(player, "scc.msg.wormhole.gone");
            return null;
        }
        WormholeChunkLease lease = WormholeChunkLease.acquire(target, x, z);
        if (!target.blockExists(x, y, z)) {
            lease.release();
            WormholeText.warn(player, "scc.msg.wormhole.gone");
            return null;
        }
        TileEntity tile = target.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityWormholeGate)) {
            lease.release();
            WormholeGates gates = WormholeGates.get(target);
            if (gates != null) {
                gates.remove(targetDim, x, y, z);
            }
            WormholeText.warn(player, "scc.msg.wormhole.gone");
            return null;
        }
        TileEntityWormholeGate gate = (TileEntityWormholeGate) tile;
        Vec3 spot = WormholeLanding.safeSpot(target, x, y, z, player, null);
        if (spot == null) {
            lease.release();
            WormholeText.warn(player, "scc.msg.wormhole.blocked", WormholeText.gateComponent(gate.label()));
            return null;
        }
        return new Arrival(target, targetDim, gate, spot, lease);
    }

    public static boolean jump(EntityPlayerMP player, int gateDim, int gateX, int gateY, int gateZ, int targetDim,
        int targetX, int targetY, int targetZ) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote) {
            return false;
        }
        World world = player.worldObj;
        if (!SccSecurity.inReach(player, world, gateX, gateY, gateZ)) {
            return false;
        }
        TileEntity tile = world.blockExists(gateX, gateY, gateZ) ? world.getTileEntity(gateX, gateY, gateZ) : null;
        if (!(tile instanceof TileEntityWormholeGate)) {
            return false;
        }
        TileEntityWormholeGate gate = (TileEntityWormholeGate) tile;
        ControllerConfig config = ControllerConfig.get();
        int departureDim = world.provider == null ? 0 : world.provider.dimensionId;
        if (WormholeRules.departureForbidden(config, departureDim)) {
            WormholeText.warn(player, "scc.msg.wormhole.forbidden", WormholeText.dimensionComponent(departureDim));
            return false;
        }
        if (WormholeRules.targetForbidden(config, targetDim)) {
            WormholeText.warn(player, "scc.msg.wormhole.forbidden", WormholeText.dimensionComponent(targetDim));
            return false;
        }
        WormholeNetworks.Visit visit = WormholeNetworks.visit(world, gateX, gateY, gateZ);
        if (!visit.online()) {
            WormholeText.warn(player, "scc.msg.wormhole.offline");
            return false;
        }
        NetworkView localView = null;
        try {
            localView = NetworkCache.view(world, gateX, gateY, gateZ);
        } catch (Throwable ignored) {
            localView = null;
        }
        if (localView != null) {
            if (!SccSecurity.check(player, localView, SccSecurity.Right.BUILD)) {
                return false;
            }
        } else if (!SccSecurity.check(player, world, gateX, gateY, gateZ, SccSecurity.Right.BUILD)) {
            return false;
        }
        int cooldown = cooldownLeft(player);
        if (cooldown > 0) {
            WormholeText
                .warn(player, "scc.msg.wormhole.cooldown", Integer.valueOf(WormholeRules.cooldownSeconds(cooldown)));
            return false;
        }
        List<WormholeDestination> destinations = destinations(
            world,
            visit,
            departureDim,
            gateX,
            gateY,
            gateZ,
            false,
            100,
            config);
        WormholeDestination target = null;
        for (WormholeDestination each : destinations) {
            if (each.isAt(targetDim, targetX, targetY, targetZ)) {
                target = each;
                break;
            }
        }
        if (target == null) {
            WormholeText.warn(player, "scc.msg.wormhole.gone");
            return false;
        }
        Arrival arrival = arrival(player, targetDim, targetX, targetY, targetZ);
        if (arrival == null) {
            return false;
        }
        long cost = target.cost();
        if (cost > 0L) {
            long spendable = WormholePower.spendable(visit);
            long simulated = WormholePower.draw(visit, cost, true);
            if (simulated < cost) {
                WormholeText.warn(player, "scc.msg.wormhole.nopower", Long.valueOf(cost), Long.valueOf(spendable));
                arrival.releaseChunkIfUnused();
                return false;
            }
            long drawn = WormholePower.draw(visit, cost, false);
            if (drawn < cost) {
                if (drawn > 0L) {
                    WormholePower.give(visit, drawn);
                }
                WormholeText.warn(
                    player,
                    "scc.msg.wormhole.nopower",
                    Long.valueOf(cost),
                    Long.valueOf(WormholePower.spendable(visit)));
                arrival.releaseChunkIfUnused();
                return false;
            }
        }
        player.closeScreen();
        if (!travel(player, arrival, tunnelBox(gateX, gateY, gateZ))) {
            if (cost > 0L) {
                WormholePower.give(visit, cost);
            }
            WormholeText.warn(player, "scc.msg.wormhole.refused");
            arrival.releaseChunkIfUnused();
            return false;
        }
        gate.rememberTarget(targetDim, targetX, targetY, targetZ);
        gate.pulse();
        io.github.miguelsilvaporto.sccport.achievement.SccAchievements.award(player, "wormhole");
        io.github.miguelsilvaporto.sccport.cosmos.StarStats
            .add(player, io.github.miguelsilvaporto.sccport.cosmos.StarStats.WORMHOLE, 1L);
        WormholeText
            .say(player, "scc.msg.wormhole.jumped", WormholeText.gateComponent(arrival.label()), Long.valueOf(cost));
        return true;
    }

    public static AxisAlignedBB tunnelBox(int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x + 0.1D, y + 0.3D, z + 0.1D, x + 0.9D, y + 4.2D, z + 0.9D);
    }

    // ------------------------------------------------------------------ travel with companions

    public static boolean travel(EntityPlayerMP player, Arrival arrival, AxisAlignedBB itemVolume) {
        if (player == null || arrival == null
            || player.worldObj == null
            || arrival.world == null
            || player.worldObj.isRemote
            || arrival.world.isRemote) {
            return false;
        }
        World oldWorld = player.worldObj;
        double oldX = player.posX;
        double oldY = player.posY;
        double oldZ = player.posZ;
        float oldYaw = player.rotationYaw;
        float oldPitch = player.rotationPitch;
        Entity playerParent = player.ridingEntity;
        Plan plan = planCompanions(player, arrival, itemVolume);
        if (plan == null) {
            return false;
        }
        effects(oldWorld, oldX, oldY, oldZ, true);
        plan.dismount();
        boolean crossDimension = oldWorld != arrival.world;
        if (crossDimension) {
            plan.clearLeashes();
        }
        boolean movedPlayer = mover.movePlayer(
            player,
            arrival.world,
            arrival.spot.xCoord,
            arrival.spot.yCoord,
            arrival.spot.zCoord,
            oldYaw,
            oldPitch);
        if (!movedPlayer || player.worldObj != arrival.world || player.isDead) {
            rollbackPlayer(player, oldWorld, oldX, oldY, oldZ, oldYaw, oldPitch);
            plan.remount();
            if (crossDimension) {
                plan.restoreLeashes();
            }
            return false;
        }
        List<Moving> moved = new ArrayList<Moving>();
        for (Moving moving : plan.companions) {
            boolean ok = mover.moveEntity(
                moving.entity,
                arrival.world,
                moving.spot.xCoord,
                moving.spot.yCoord,
                moving.spot.zCoord,
                moving.oldYaw,
                moving.oldPitch);
            if (!ok || moving.entity.worldObj != arrival.world || moving.entity.isDead) {
                rollbackEntity(moving, oldWorld);
                for (int i = moved.size() - 1; i >= 0; i--) {
                    rollbackEntity(moved.get(i), oldWorld);
                }
                rollbackPlayer(player, oldWorld, oldX, oldY, oldZ, oldYaw, oldPitch);
                plan.remount();
                if (crossDimension) {
                    plan.restoreLeashes();
                }
                return false;
            }
            moving.moved = true;
            moved.add(moving);
        }
        plan.remount();
        if (crossDimension) {
            plan.restoreLeashes();
        }
        effects(arrival.world, arrival.spot.xCoord, arrival.spot.yCoord, arrival.spot.zCoord, false);
        if (arrival.gate != null && !arrival.gate.isInvalid()) {
            arrival.gate.pulse();
        }
        player.fallDistance = 0.0F;
        if (arrival.world != null) {
            setGateCooldown(player);
        }
        return true;
    }

    private static Plan planCompanions(EntityPlayerMP player, Arrival arrival, AxisAlignedBB itemVolume) {
        List<Entity> ordered = new ArrayList<Entity>();
        Map<Entity, Entity> parents = new IdentityHashMap<Entity, Entity>();
        Map<Entity, Boolean> leashed = new IdentityHashMap<Entity, Boolean>();
        IdentityHashMap<Entity, Boolean> seen = new IdentityHashMap<Entity, Boolean>();
        seen.put(player, Boolean.TRUE);
        Entity playerParent = player.ridingEntity;
        if (playerParent != null) {
            Entity root = playerParent;
            while (root.ridingEntity != null && root.ridingEntity != player) {
                root = root.ridingEntity;
            }
            collectTree(root, null, player, ordered, parents, seen);
        }
        if (player.riddenByEntity != null) {
            collectTree(player, null, player, ordered, parents, seen);
        }
        ControllerConfig config = ControllerConfig.get();
        if (config == null) {
            config = new ControllerConfig();
        }
        if (config.wormholeLeashed() && player.worldObj != null) {
            AxisAlignedBB box = player.boundingBox.expand(10.0D, 10.0D, 10.0D);
            List<?> found = player.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, box);
            if (found != null) {
                for (Object each : found) {
                    if (!(each instanceof EntityLiving) || each == player || seen.containsKey(each)) {
                        continue;
                    }
                    EntityLiving living = (EntityLiving) each;
                    if (living.isDead || living.getLeashedToEntity() != player) {
                        continue;
                    }
                    if (living.ridingEntity != null || living.riddenByEntity != null) {
                        continue;
                    }
                    if (ordered.size() >= MAX_COMPANIONS) {
                        break;
                    }
                    seen.put(living, Boolean.TRUE);
                    ordered.add(living);
                    leashed.put(living, Boolean.TRUE);
                }
            }
        }
        if (itemVolume != null && player.worldObj != null) {
            List<?> items = player.worldObj.getEntitiesWithinAABB(EntityItem.class, itemVolume);
            if (items != null) {
                for (Object each : items) {
                    if (!(each instanceof EntityItem) || seen.containsKey(each)) {
                        continue;
                    }
                    EntityItem item = (EntityItem) each;
                    if (item.isDead) {
                        continue;
                    }
                    if (ordered.size() >= MAX_COMPANIONS) {
                        break;
                    }
                    seen.put(item, Boolean.TRUE);
                    ordered.add(item);
                }
            }
        }
        List<Moving> movingList = new ArrayList<Moving>(ordered.size());
        Map<Entity, Vec3> spots = new IdentityHashMap<Entity, Vec3>();
        List<AxisAlignedBB> reserved = new ArrayList<AxisAlignedBB>();
        reserved.add(WormholeLanding.boxAt(arrival.spot.xCoord, arrival.spot.yCoord, arrival.spot.zCoord, player));
        for (Entity entity : ordered) {
            Entity parent = parents.get(entity);
            Moving moving = new Moving(entity, parent, Boolean.TRUE.equals(leashed.get(entity)));
            Vec3 spot = WormholeLanding.safeSpot(
                arrival.world,
                MathHelper.floor_double(arrival.spot.xCoord),
                MathHelper.floor_double(arrival.spot.yCoord),
                MathHelper.floor_double(arrival.spot.zCoord),
                entity,
                reserved);
            if (spot == null) {
                Vec3 parentSpot = parent == player ? arrival.spot : (parent == null ? arrival.spot : spots.get(parent));
                if (parentSpot != null && WormholeLanding.fits(
                    arrival.world,
                    MathHelper.floor_double(parentSpot.xCoord),
                    MathHelper.floor_double(parentSpot.yCoord),
                    MathHelper.floor_double(parentSpot.zCoord),
                    entity,
                    true,
                    null)) {
                    spot = parentSpot;
                }
            }
            if (spot == null) {
                WormholeText.warn(player, "scc.msg.wormhole.blocked", WormholeText.gateComponent(arrival.label()));
                return null;
            }
            moving.spot = spot;
            spots.put(entity, spot);
            reserved.add(WormholeLanding.boxAt(spot.xCoord, spot.yCoord, spot.zCoord, entity));
            movingList.add(moving);
        }
        return new Plan(player, playerParent, movingList);
    }

    private static void collectTree(Entity node, Entity parent, EntityPlayerMP player, List<Entity> ordered,
        Map<Entity, Entity> parents, IdentityHashMap<Entity, Boolean> seen) {
        if (node == null || ordered.size() >= MAX_COMPANIONS) {
            return;
        }
        if (node != player && !seen.containsKey(node) && !node.isDead) {
            seen.put(node, Boolean.TRUE);
            ordered.add(node);
            if (parent != null) {
                parents.put(node, parent);
            }
        }
        Entity child = node.riddenByEntity;
        if (child != null) {
            collectTree(child, node, player, ordered, parents, seen);
        }
    }

    private static void rollbackPlayer(EntityPlayerMP player, World oldWorld, double x, double y, double z, float yaw,
        float pitch) {
        if (player == null || oldWorld == null) {
            return;
        }
        try {
            if (player.worldObj != oldWorld || Math.abs(player.posX - x) > 0.01D
                || Math.abs(player.posY - y) > 0.01D
                || Math.abs(player.posZ - z) > 0.01D) {
                mover.movePlayer(player, oldWorld, x, y, z, yaw, pitch);
            }
        } catch (Throwable ignored) {
            // Keep the player at the last known position rather than deleting him.
        }
        player.fallDistance = 0.0F;
        player.motionX = 0.0D;
        player.motionY = 0.0D;
        player.motionZ = 0.0D;
    }

    private static void rollbackEntity(Moving moving, World oldWorld) {
        if (moving == null || moving.entity == null) {
            return;
        }
        Entity entity = moving.entity;
        try {
            if (entity.worldObj != oldWorld || Math.abs(entity.posX - moving.oldX) > 0.01D
                || Math.abs(entity.posY - moving.oldY) > 0.01D
                || Math.abs(entity.posZ - moving.oldZ) > 0.01D
                || entity.isDead) {
                boolean back = mover.moveEntity(
                    entity,
                    oldWorld,
                    moving.oldX,
                    moving.oldY,
                    moving.oldZ,
                    moving.oldYaw,
                    moving.oldPitch);
                if (!back && (entity.worldObj != oldWorld || entity.isDead)) {
                    rescueEntity(moving);
                }
            }
        } catch (Throwable ignored) {
            try {
                rescueEntity(moving);
            } catch (Throwable ignoredAgain) {
                // Never delete: the entity object remains reachable by the caller.
            }
        }
    }

    private static void rescueEntity(Moving moving) {
        Entity entity = moving.entity;
        entity.setWorld(moving.oldWorld);
        if (moving.oldWorld != null && moving.oldWorld.provider != null) {
            entity.dimension = moving.oldWorld.provider.dimensionId;
        }
        entity.isDead = false;
        entity.setLocationAndAngles(moving.oldX, moving.oldY, moving.oldZ, moving.oldYaw, moving.oldPitch);
        entity.motionX = 0.0D;
        entity.motionY = 0.0D;
        entity.motionZ = 0.0D;
        if (moving.oldWorld != null && moving.oldWorld.loadedEntityList != null
            && !containsIdentity(moving.oldWorld.loadedEntityList, entity)) {
            moving.oldWorld.spawnEntityInWorld(entity);
        }
    }

    // ------------------------------------------------------------------ effects and helpers

    static void effects(World world, double x, double y, double z, boolean departure) {
        if (world == null || world.isRemote) {
            return;
        }
        Sparks.burst(
            world,
            departure ? SparkKind.PORTAL : SparkKind.REVERSE_PORTAL,
            x,
            y + 1.0D,
            z,
            60,
            0.35D,
            0.8D,
            0.35D,
            departure ? 0.9D : 0.08D);
        // 1.7.10 has no dragon breath particle; purple dust with the original spread/speed.
        Sparks.dust(world, x, y + 1.0D, z, 14, 0.25D, 0.5D, 0.25D, 0.01D, 0x8A2BE2, 1.0F);
        ServerSounds.playAt(world, x, y, z, SccSoundEvents.WORMHOLE_JUMP, 0.8F, departure ? 1.0F : 1.25F);
        ServerSounds.playAt(world, x, y, z, SccSoundEvents.VANILLA_ENDERMAN_PORTAL, 0.5F, 0.6F);
    }

    static boolean containsIdentity(List<?> list, Object value) {
        if (list == null) {
            return false;
        }
        for (Object each : list) {
            if (each == value) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ real 1.7.10 mover

    private static final class RealMover implements Mover {

        @Override
        public boolean movePlayer(EntityPlayerMP player, World targetWorld, double x, double y, double z, float yaw,
            float pitch) {
            if (player == null || targetWorld == null) {
                return false;
            }
            if (player.worldObj == targetWorld) {
                player.setLocationAndAngles(x, y, z, yaw, pitch);
                player.motionX = player.motionY = player.motionZ = 0.0D;
                player.fallDistance = 0.0F;
                sendPlayerPosition(player, x, y, z, yaw, pitch);
                return true;
            }
            if (!(targetWorld instanceof WorldServer) || !(player.worldObj instanceof WorldServer)) {
                return false;
            }
            MinecraftServer server = MinecraftServer.getServer();
            if (server == null || server.getConfigurationManager() == null) {
                return false;
            }
            WorldServer old = (WorldServer) player.worldObj;
            WorldServer target = (WorldServer) targetWorld;
            int oldDim = old.provider.dimensionId;
            int newDim = target.provider.dimensionId;
            WormholeTeleporter teleporter = new WormholeTeleporter(target, x, y, z, yaw, pitch);
            server.getConfigurationManager()
                .transferPlayerToDimension(player, newDim, teleporter);
            if (player.worldObj != target) {
                player.setWorld(target);
            }
            if (!containsIdentity(target.loadedEntityList, player)) {
                player.isDead = false;
                target.spawnEntityInWorld(player);
            }
            player.setLocationAndAngles(x, y, z, yaw, pitch);
            player.motionX = player.motionY = player.motionZ = 0.0D;
            player.fallDistance = 0.0F;
            sendPlayerPosition(player, x, y, z, yaw, pitch);
            return player.worldObj == target && !player.isDead;
        }

        private static void sendPlayerPosition(EntityPlayerMP player, double x, double y, double z, float yaw,
            float pitch) {
            try {
                if (player.playerNetServerHandler != null) {
                    player.playerNetServerHandler.setPlayerLocation(x, y, z, yaw, pitch);
                } else if (oldHandlerAvailable(player)) {
                    player.setPositionAndUpdate(x, y, z);
                }
            } catch (Throwable ignored) {
                // A test player has no network handler.
            }
        }

        private static boolean oldHandlerAvailable(EntityPlayerMP player) {
            try {
                player.setPositionAndUpdate(player.posX, player.posY, player.posZ);
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }

        @Override
        public boolean moveEntity(Entity entity, World targetWorld, double x, double y, double z, float yaw,
            float pitch) {
            if (entity == null || targetWorld == null) {
                return false;
            }
            if (entity instanceof EntityPlayerMP) {
                return movePlayer((EntityPlayerMP) entity, targetWorld, x, y, z, yaw, pitch);
            }
            if (entity.worldObj == targetWorld) {
                placeEntity(entity, x, y, z, yaw, pitch);
                return true;
            }
            if (!(targetWorld instanceof WorldServer) || !(entity.worldObj instanceof WorldServer)) {
                return false;
            }
            MinecraftServer server = MinecraftServer.getServer();
            if (server == null || server.getConfigurationManager() == null) {
                return false;
            }
            WorldServer old = (WorldServer) entity.worldObj;
            WorldServer target = (WorldServer) targetWorld;
            int newDim = target.provider.dimensionId;
            old.removePlayerEntityDangerously(entity);
            entity.dimension = newDim;
            entity.isDead = false;
            entity.setWorld(target);
            placeEntity(entity, x, y, z, yaw, pitch);
            if (!target.spawnEntityInWorld(entity)) {
                entity.isDead = false;
                entity.forceSpawn = true;
                try {
                    target.spawnEntityInWorld(entity);
                } finally {
                    entity.forceSpawn = false;
                }
            }
            if (containsIdentity(target.loadedEntityList, entity)) {
                target.updateEntityWithOptionalForce(entity, false);
                placeEntity(entity, x, y, z, yaw, pitch);
            }
            return entity.worldObj == target && !entity.isDead && containsIdentity(target.loadedEntityList, entity);
        }

        private static void placeEntity(Entity entity, double x, double y, double z, float yaw, float pitch) {
            entity.isDead = false;
            entity.setLocationAndAngles(x, y, z, yaw, pitch);
            entity.motionX = entity.motionY = entity.motionZ = 0.0D;
            entity.fallDistance = 0.0F;
        }
    }

    /** Places an entity at the exact arrival spot instead of searching/creating a portal. */
    static final class WormholeTeleporter extends Teleporter {

        private final double x;
        private final double y;
        private final double z;
        private final float yaw;
        private final float pitch;

        WormholeTeleporter(WorldServer world, double x, double y, double z, float yaw, float pitch) {
            super(world);
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
        }

        @Override
        public void placeInPortal(Entity entity, double oldX, double oldY, double oldZ, float oldYaw) {
            entity.setLocationAndAngles(x, y, z, yaw, pitch);
            entity.motionX = entity.motionY = entity.motionZ = 0.0D;
            entity.fallDistance = 0.0F;
        }

        @Override
        public boolean placeInExistingPortal(Entity entity, double oldX, double oldY, double oldZ, float oldYaw) {
            placeInPortal(entity, oldX, oldY, oldZ, oldYaw);
            return true;
        }
    }
}
