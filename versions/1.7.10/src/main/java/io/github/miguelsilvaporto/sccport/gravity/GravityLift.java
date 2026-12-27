/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Gravity Lift: finding the partner, starting a ride, power and protection of the rider,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), cosmos/GravityLift.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import java.util.HashMap;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;

/** Rides are decided on the server; the player's own game moves him, as in the original. */
public final class GravityLift {

    public static final int MAX_DISTANCE = 64;
    public static final int FE_BASE = 50;
    public static final int FE_PER_BLOCK = 5;
    static final int GUARD_TICKS = 40;

    /** Asked in the player's own game whether his ride leads through a lift block. */
    public interface ClientPass {

        boolean passes(Entity entity, int x, int y, int z);
    }

    public static volatile ClientPass clientPass;

    private static final class Guard {

        final int x;
        final int z;
        final long until;

        Guard(int x, int z, long until) {
            this.x = x;
            this.z = z;
            this.until = until;
        }
    }

    private static final class Request {

        final EntityPlayerMP player;
        final int x;
        final int y;
        final int z;
        final boolean up;

        Request(EntityPlayerMP player, int x, int y, int z, boolean up) {
            this.player = player;
            this.x = x;
            this.y = y;
            this.z = z;
            this.up = up;
        }
    }

    private static final Map<UUID, LiftRide> RIDES = new HashMap<UUID, LiftRide>();
    private static final Map<UUID, Guard> GUARDS = new HashMap<UUID, Guard>();
    /** Messages arrive on the network thread; the world belongs to the server thread. */
    private static final Queue<Request> REQUESTS = new ConcurrentLinkedQueue<Request>();
    private static boolean floatWarned;

    public static double feet(Entity entity) {
        return entity.boundingBox.minY;
    }

    public static boolean passesThrough(Entity entity, int x, int y, int z) {
        if (!(entity instanceof EntityPlayer) || entity.worldObj == null) {
            return false;
        }
        if (entity.worldObj.isRemote) {
            ClientPass pass = clientPass;
            return pass != null && pass.passes(entity, x, y, z);
        }
        if (RIDES.isEmpty()) {
            return false;
        }
        LiftRide ride = RIDES.get(entity.getUniqueID());
        return ride != null && ride.passes(x, y, z, feet(entity));
    }

    static boolean isLift(Block block) {
        return block instanceof BlockGravityLift;
    }

    private static boolean free(World world, int x, int y, int z) {
        return world.getBlock(x, y, z)
            .getCollisionBoundingBoxFromPool(world, x, y, z) == null;
    }

    public static int findUp(World world, int x, int y, int z) {
        return find(world, x, y, z, 1);
    }

    public static int findDown(World world, int x, int y, int z) {
        return find(world, x, y, z, -1);
    }

    /** Distance to the next lift with a free shaft in between, 0 for none. */
    private static int find(World world, int x, int y, int z, int step) {
        for (int distance = 1; distance <= MAX_DISTANCE; distance++) {
            int at = y + distance * step;
            if (!world.blockExists(x, at, z)) {
                return 0;
            }
            if (isLift(world.getBlock(x, at, z))) {
                return distance;
            }
            if (!free(world, x, at, z)) {
                return 0;
            }
        }
        return 0;
    }

    static void request(EntityPlayerMP player, int x, int y, int z, boolean up) {
        REQUESTS.add(new Request(player, x, y, z, up));
    }

    /** @return true when the ride began */
    static boolean start(EntityPlayer player, int x, int y, int z, boolean up) {
        World world = player.worldObj;
        if (world == null || !player.isEntityAlive() || player.ridingEntity != null) {
            return false;
        }
        double feet = feet(player);
        LiftRide old = RIDES.get(player.getUniqueID());
        if (old != null) {
            if (Math.abs(feet - old.targetY) > 0.6D) {
                return false;
            }
            RIDES.remove(player.getUniqueID());
        }
        if (!world.blockExists(x, y, z) || !isLift(world.getBlock(x, y, z))
            || LiftRide.offCentre(x, z, player.posX, player.posZ) > 2.25D
            || feet < y + 0.5D
            || feet > y + MAX_DISTANCE + 2) {
            return false;
        }
        int target = Integer.MIN_VALUE;
        int passMin;
        int passMax;
        if (up) {
            int from = y;
            for (int i = 0; i < MAX_DISTANCE && target == Integer.MIN_VALUE; i++) {
                int distance = findUp(world, x, from, z);
                if (distance == 0) {
                    break;
                }
                from += distance;
                if (from + 1 > feet + 0.5D) {
                    target = from;
                }
            }
            passMin = MathHelper.floor_double(feet);
            passMax = target;
        } else {
            if (y + 1 < feet - 0.5D) {
                target = y;
                for (int at = y + 1; at < MathHelper.floor_double(feet); at++) {
                    if (!free(world, x, at, z)) {
                        target = Integer.MIN_VALUE;
                        break;
                    }
                }
            } else {
                int distance = findDown(world, x, y, z);
                if (distance > 0) {
                    target = y - distance;
                }
            }
            passMin = target + 1;
            passMax = MathHelper.floor_double(feet) - 1;
        }
        if (target == Integer.MIN_VALUE) {
            GravityNotices.info(player, up ? "scc.lift.none_up" : "scc.lift.none_down");
            return false;
        }
        if (!headroom(world, x, target, z, player)) {
            GravityNotices.info(player, "scc.lift.blocked");
            return false;
        }
        double targetY = target + 1.0D;
        int distance = (int) Math.ceil(Math.abs(targetY - feet));
        long cost = cost(distance);
        if (!pay(world, x, y, target, z, cost, player)) {
            GravityNotices.info(player, "scc.lift.nopower", Long.valueOf(cost));
            ServerSounds.playAt(world, x + 0.5D, y + 0.5D, z + 0.5D, SccSoundEvents.BEACON_DEACTIVATE, 0.5F, 1.6F);
            return false;
        }
        LiftRide ride = new LiftRide(
            x,
            z,
            passMin,
            passMax,
            targetY,
            up,
            world.getTotalWorldTime() + distance * 2L + 60L);
        RIDES.put(player.getUniqueID(), ride);
        GUARDS.put(player.getUniqueID(), new Guard(x, z, ride.until + GUARD_TICKS));
        player.fallDistance = 0.0F;
        GravityNetwork.sendRide(player, ride);
        ServerSounds
            .playAt(world, player.posX, feet, player.posZ, SccSoundEvents.GRAVITY_LIFT, 0.8F, up ? 1.15F : 0.85F);
        return true;
    }

    public static long cost(int distance) {
        return FE_BASE + (long) FE_PER_BLOCK * distance;
    }

    static boolean headroom(World world, int x, int y, int z, Entity entity) {
        int blocks = entity.height > 1.0F ? 2 : 1;
        for (int i = 1; i <= blocks; i++) {
            if (!free(world, x, y + i, z)) {
                return false;
            }
        }
        return true;
    }

    private static boolean pay(World world, int x, int from, int to, int z, long cost, EntityPlayer player) {
        if (!ControllerConfig.get()
            .power() || player.capabilities.isCreativeMode) {
            return true;
        }
        int[] heights = { from, to };
        for (int y : heights) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityGravityLift && ((TileEntityGravityLift) tile).payFromBuffer(cost)) {
                return true;
            }
        }
        for (int y : heights) {
            if (GravityPower.pay(world, x, y, z, cost)) {
                return true;
            }
        }
        return false;
    }

    /** Text for a click with an empty hand. */
    static void status(EntityPlayer player, TileEntityGravityLift tile) {
        if (!ControllerConfig.get()
            .power()) {
            GravityNotices.info(player, "scc.lift.status.free");
            return;
        }
        long cost = cost(Math.max(1, tile.up()));
        boolean network = GravityPower.canPay(tile.getWorldObj(), tile.xCoord, tile.yCoord, tile.zCoord, cost);
        String key = network ? "scc.lift.status.net"
            : tile.energy() < cost ? "scc.lift.status.empty" : "scc.lift.status.buffer";
        GravityNotices.info(player, key, Integer.valueOf(tile.energy()), Integer.valueOf(TileEntityGravityLift.BUFFER));
    }

    static LiftRide rideOf(UUID player) {
        return RIDES.get(player);
    }

    static void clear() {
        RIDES.clear();
        GUARDS.clear();
        REQUESTS.clear();
    }

    private static void forget(EntityPlayer player) {
        RIDES.remove(player.getUniqueID());
        GUARDS.remove(player.getUniqueID());
    }

    /** One tick of a rider, called for every player who rides or is still protected. */
    static void tick(EntityPlayer player) {
        UUID id = player.getUniqueID();
        long now = player.worldObj.getTotalWorldTime();
        LiftRide ride = RIDES.get(id);
        if (ride != null) {
            player.fallDistance = 0.0F;
            neverKick(player);
            double feet = feet(player);
            boolean there = ride.up ? feet >= ride.targetY - 0.05D
                : player.onGround && Math.abs(feet - ride.targetY) < 0.6D;
            if (there || !player.isEntityAlive()
                || now > ride.until
                || ride.offCentre(player.posX, player.posZ) > LiftDrive.LEAVE) {
                RIDES.remove(id);
                GUARDS.put(id, new Guard(ride.x, ride.z, now + GUARD_TICKS));
            }
        }
        Guard guard = GUARDS.get(id);
        if (guard != null && now > guard.until) {
            GUARDS.remove(id);
        }
    }

    /** The server counts packets of a player in the air and kicks him after 80; a ride is no cheating. */
    private static void neverKick(EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP) || ((EntityPlayerMP) player).playerNetServerHandler == null) {
            return;
        }
        try {
            ReflectionHelper.setPrivateValue(
                NetHandlerPlayServer.class,
                ((EntityPlayerMP) player).playerNetServerHandler,
                Integer.valueOf(0),
                "floatingTickCount",
                "field_147365_f");
        } catch (RuntimeException error) {
            if (!floatWarned) {
                floatWarned = true;
                SccPort.LOG.warn("Gravity Lift: cannot reset the flight counter of the server", error);
            }
        }
    }

    static boolean guarded(EntityPlayer player) {
        Guard guard = GUARDS.isEmpty() ? null : GUARDS.get(player.getUniqueID());
        return guard != null && player.worldObj.getTotalWorldTime() <= guard.until
            && LiftRide.offCentre(guard.x, guard.z, player.posX, player.posZ) <= LiftDrive.LEAVE;
    }

    /** Feet on a lift that has a beam: with a slow connection a whole fall can arrive in one tick. */
    static boolean landsInBeam(EntityPlayer player) {
        World world = player.worldObj;
        int x = MathHelper.floor_double(player.posX);
        int y = MathHelper.floor_double(feet(player) - 0.05D);
        int z = MathHelper.floor_double(player.posZ);
        if (!world.blockExists(x, y, z)) {
            return false;
        }
        TileEntity tile = isLift(world.getBlock(x, y, z)) ? world.getTileEntity(x, y, z) : null;
        return tile instanceof TileEntityGravityLift && ((TileEntityGravityLift) tile).up() > 0;
    }

    GravityLift() {}

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            for (Request each = REQUESTS.poll(); each != null; each = REQUESTS.poll()) {
                start(each.player, each.x, each.y, each.z, each.up);
            }
            return;
        }
        if (RIDES.isEmpty() && GUARDS.isEmpty()) {
            return;
        }
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || server.getConfigurationManager() == null) {
            return;
        }
        for (Object each : server.getConfigurationManager().playerEntityList) {
            EntityPlayer player = (EntityPlayer) each;
            if (player.worldObj != null
                && (RIDES.containsKey(player.getUniqueID()) || GUARDS.containsKey(player.getUniqueID()))) {
                tick(player);
            }
        }
    }

    @SubscribeEvent
    public void onFall(LivingFallEvent event) {
        if (event.entityLiving instanceof EntityPlayer && event.entityLiving.worldObj != null
            && !event.entityLiving.worldObj.isRemote) {
            EntityPlayer player = (EntityPlayer) event.entityLiving;
            if (guarded(player) || landsInBeam(player)) {
                event.distance = 0.0F;
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public void onAttack(LivingAttackEvent event) {
        if ((event.source == DamageSource.inWall || event.source == DamageSource.fall)
            && event.entityLiving instanceof EntityPlayer
            && event.entityLiving.worldObj != null
            && !event.entityLiving.worldObj.isRemote
            && guarded((EntityPlayer) event.entityLiving)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        forget(event.player);
    }

    @SubscribeEvent
    public void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        forget(event.player);
    }
}
