/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pocket rift entity adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholePortalEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessTransmitter;

/** Server-synced pocket rift opened by a Wormhole Remote; not saved. */
public class WormholePortalEntity extends Entity {

    public static final int CLOSE_TICKS = 12;
    public static final int OPEN_TICKS = 12;
    public static final int WATCH_CLOSING = 20;
    public static final int WATCH_COLOR = 21;
    private static final int NO_TARGET = Integer.MIN_VALUE;

    private UUID owner;
    private int targetDimension = NO_TARGET;
    private int targetX;
    private int targetY;
    private int targetZ;
    private String label = "";
    private int linkDimension = NO_TARGET;
    private int linkX;
    private int linkY;
    private int linkZ;
    private long cost;
    private int life = 200;
    private int closeTimer = -1;
    private boolean used;
    private final Map<UUID, Integer> retry = new HashMap<UUID, Integer>();
    /** Client-only tick at which closing started (renderer uses it for the shrink animation). */
    public int clientClosingSince = -1;

    public WormholePortalEntity(World world) {
        super(world);
        this.noClip = true;
        this.isImmuneToFire = true;
        this.ignoreFrustumCheck = true;
        setSize(1.2F, 2.2F);
    }

    @Override
    protected void entityInit() {
        dataWatcher.addObject(WATCH_CLOSING, Byte.valueOf((byte) 0));
        dataWatcher.addObject(WATCH_COLOR, Integer.valueOf(0));
    }

    void setup(UUID owner, int targetDimension, int targetX, int targetY, int targetZ, String label, int linkDimension,
        int linkX, int linkY, int linkZ, long cost, int openTicks, int color) {
        this.owner = owner;
        this.targetDimension = targetDimension;
        this.targetX = targetX;
        this.targetY = targetY;
        this.targetZ = targetZ;
        this.label = WormholeText.sanitizeLabel(label);
        this.linkDimension = linkDimension;
        this.linkX = linkX;
        this.linkY = linkY;
        this.linkZ = linkZ;
        this.cost = Math.max(0L, cost);
        this.life = Math.max(40, openTicks);
        setPortalColor(color);
    }

    public UUID owner() {
        return owner;
    }

    public boolean hasTarget() {
        return targetDimension != NO_TARGET;
    }

    public int targetDimension() {
        return targetDimension;
    }

    public int targetX() {
        return targetX;
    }

    public int targetY() {
        return targetY;
    }

    public int targetZ() {
        return targetZ;
    }

    public String label() {
        return label;
    }

    public boolean hasLink() {
        return linkDimension != NO_TARGET;
    }

    public int linkDimension() {
        return linkDimension;
    }

    public int linkX() {
        return linkX;
    }

    public int linkY() {
        return linkY;
    }

    public int linkZ() {
        return linkZ;
    }

    public long cost() {
        return cost;
    }

    public boolean used() {
        return used;
    }

    public int closeTimer() {
        return closeTimer;
    }

    public int life() {
        return life;
    }

    public int portalColor() {
        return dataWatcher.getWatchableObjectInt(WATCH_COLOR);
    }

    void setPortalColor(int color) {
        dataWatcher.updateObject(WATCH_COLOR, Integer.valueOf(WormholeColors.clamp(color)));
    }

    public boolean closing() {
        return dataWatcher.getWatchableObjectByte(WATCH_CLOSING) != 0;
    }

    private void setClosing(boolean value) {
        dataWatcher.updateObject(WATCH_CLOSING, Byte.valueOf((byte) (value ? 1 : 0)));
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (worldObj == null) {
            return;
        }
        if (worldObj.isRemote) {
            WormholeMod.proxy.portalClientTick(this);
            return;
        }
        if (closeTimer >= 0) {
            closeTimer--;
            if (closeTimer <= 0) {
                setDead();
            }
            return;
        }
        if (owner == null || !hasTarget()) {
            setDead();
            return;
        }
        if (ticksExisted >= life) {
            close(null, false);
            return;
        }
        if (ticksExisted % 20 == 0 && !stillUseful()) {
            return;
        }
        if (ticksExisted % 40 == 0) {
            ServerSounds.playAt(worldObj, posX, posY + 1.0D, posZ, "portal.portal", 0.35F, 1.4F);
        }
        if (ticksExisted >= OPEN_TICKS) {
            List<?> players = worldObj.getEntitiesWithinAABB(EntityPlayerMP.class, boundingBox);
            if (players != null) {
                for (Object each : players) {
                    if (each instanceof EntityPlayerMP) {
                        EntityPlayerMP player = (EntityPlayerMP) each;
                        if (player.isEntityAlive() && !player.isPlayerSleeping()) {
                            enter(player);
                        }
                    }
                }
            }
        }
    }

    private boolean stillUseful() {
        World targetWorld = WormholeNetworks.worldFor(worldObj, targetDimension);
        boolean gone = targetWorld == null;
        if (!gone) {
            if (targetWorld.blockExists(targetX, targetY, targetZ)) {
                gone = !(targetWorld.getTileEntity(targetX, targetY, targetZ) instanceof TileEntityWormholeGate);
            } else {
                WormholeGates gates = WormholeGates.get(worldObj);
                gone = gates == null || gates.entry(targetDimension, targetX, targetY, targetZ) == null;
            }
        }
        if (gone) {
            close("scc.msg.wormhole_remote.target_gone", true);
            return false;
        }
        WormholeNetworks.Visit visit = linkVisit(false, null);
        if (visit != null && !visit.online()) {
            close("scc.msg.wormhole_remote.offline", true);
            return false;
        }
        return true;
    }

    private WormholeNetworks.Visit linkVisit(boolean loadChunk, WormholeChunkLease[] leaseOut) {
        if (!hasLink() || worldObj == null || worldObj.isRemote) {
            return null;
        }
        World linkWorld = WormholeNetworks.worldFor(worldObj, linkDimension);
        if (linkWorld == null || linkWorld.isRemote) {
            return null;
        }
        WormholeChunkLease lease = null;
        if (!linkWorld.blockExists(linkX, linkY, linkZ)) {
            if (!loadChunk) {
                return null;
            }
            lease = WormholeChunkLease.acquire(linkWorld, linkX, linkZ);
            if (!linkWorld.blockExists(linkX, linkY, linkZ)) {
                lease.release();
                return null;
            }
        }
        TileEntity tile = linkWorld.getTileEntity(linkX, linkY, linkZ);
        if (!(tile instanceof TileEntityWormholeGate) && !(tile instanceof TileEntityNetworkAntenna)
            && !(tile instanceof TileEntityWirelessTransmitter)
            && !(tile instanceof TileEntityWirelessReceiver)) {
            if (lease != null) {
                lease.release();
            }
            return null;
        }
        WormholeNetworks.Visit visit = WormholeNetworks.visit(linkWorld, linkX, linkY, linkZ);
        if (lease != null) {
            if (leaseOut != null && leaseOut.length > 0) {
                leaseOut[0] = lease;
            } else {
                lease.release();
            }
        }
        return visit;
    }

    private void enter(EntityPlayerMP player) {
        if (player == null || owner == null) {
            return;
        }
        Integer retryAt = retry.get(player.getUniqueID());
        if (retryAt != null && ticksExisted < retryAt.intValue()) {
            return;
        }
        boolean isOwner = owner.equals(player.getUniqueID());
        ControllerConfig config = ControllerConfig.get();
        if (!isOwner && !config.wormholeRemoteShared()) {
            retry.put(player.getUniqueID(), Integer.valueOf(ticksExisted + 60));
            WormholeText.warn(player, "scc.msg.wormhole_remote.private");
            return;
        }
        int departureDim = player.worldObj == null || player.worldObj.provider == null ? 0
            : player.worldObj.provider.dimensionId;
        if (WormholeRules.departureForbidden(config, departureDim)) {
            retry.put(player.getUniqueID(), Integer.valueOf(ticksExisted + 60));
            WormholeText.warn(player, "scc.msg.wormhole.forbidden", WormholeText.dimensionComponent(departureDim));
            return;
        }
        if (WormholeRules.targetForbidden(config, targetDimension)) {
            retry.put(player.getUniqueID(), Integer.valueOf(ticksExisted + 60));
            WormholeText.warn(player, "scc.msg.wormhole.forbidden", WormholeText.dimensionComponent(targetDimension));
            return;
        }
        if (WormholeTravel.cooldownLeft(player) > 0) {
            retry.put(player.getUniqueID(), Integer.valueOf(ticksExisted + 20));
            return;
        }
        WormholeTravel.Arrival arrival = WormholeTravel.arrival(player, targetDimension, targetX, targetY, targetZ);
        if (arrival == null) {
            retry.put(player.getUniqueID(), Integer.valueOf(ticksExisted + 40));
            return;
        }
        if (!isOwner && arrival.world()
            .blockExists(targetX, targetY, targetZ)) {
            NetworkView view = null;
            try {
                view = NetworkCache.view(arrival.world(), targetX, targetY, targetZ);
            } catch (Throwable ignored) {
                view = null;
            }
            if (view != null && !SccSecurity.check(player, view, SccSecurity.Right.BUILD)) {
                arrival.releaseChunkIfUnused();
                retry.put(player.getUniqueID(), Integer.valueOf(ticksExisted + 60));
                return;
            }
        }
        if (!WormholeTravel.travel(player, arrival, boundingBox.expand(0.8D, 0.4D, 0.8D))) {
            arrival.releaseChunkIfUnused();
            retry.put(player.getUniqueID(), Integer.valueOf(ticksExisted + 40));
            return;
        }
        used = true;
        WormholeText.say(player, "scc.msg.wormhole_remote.arrived", WormholeText.gateComponent(arrival.label()));
    }

    /** Starts the closing animation; optionally refunds an unused rift to the link network. */
    public void close(String messageKey, boolean refund) {
        if (worldObj == null || worldObj.isRemote || closeTimer >= 0) {
            return;
        }
        closeTimer = CLOSE_TICKS;
        setClosing(true);
        ServerSounds.playAt(worldObj, posX, posY + 1.0D, posZ, SccSoundEvents.BEACON_DEACTIVATE, 0.8F, 1.3F);
        long refunded = 0L;
        if (refund && !used && cost > 0L) {
            WormholeChunkLease[] lease = new WormholeChunkLease[1];
            WormholeNetworks.Visit visit = linkVisit(true, lease);
            try {
                if (visit != null) {
                    refunded = WormholePower.give(visit, cost);
                }
            } finally {
                if (lease[0] != null) {
                    lease[0].release();
                }
            }
        }
        if (messageKey != null && owner != null) {
            EntityPlayerMP player = findOwner();
            if (player != null) {
                WormholeText.warn(player, messageKey, WormholeText.gateComponent(label));
                if (refunded > 0L) {
                    WormholeText.say(player, "scc.msg.wormhole_remote.refund", WormholeText.num(refunded));
                }
            }
        }
    }

    private EntityPlayerMP findOwner() {
        if (owner == null) {
            return null;
        }
        try {
            MinecraftServer server = MinecraftServer.getServer();
            if (server != null && server.getConfigurationManager() != null) {
                for (EntityPlayerMP player : server.getConfigurationManager().playerEntityList) {
                    if (player != null && owner.equals(player.getUniqueID())) {
                        return player;
                    }
                }
            }
        } catch (Throwable ignored) {
            // fall through to world players
        }
        if (worldObj != null && worldObj.playerEntities != null) {
            for (Object each : worldObj.playerEntities) {
                if (each instanceof EntityPlayerMP && owner.equals(((EntityPlayerMP) each).getUniqueID())) {
                    return (EntityPlayerMP) each;
                }
            }
        }
        return null;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean interactFirst(EntityPlayer player) {
        return false;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean writeToNBTOptional(NBTTagCompound tag) {
        return false;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {}

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {}

    @Override
    public boolean isEntityAlive() {
        return !isDead;
    }

}
