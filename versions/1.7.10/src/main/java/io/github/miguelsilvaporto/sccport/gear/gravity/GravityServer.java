/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Walking on walls and ceilings, following Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/GravityBoots.java, gear/GravityFrame.java and client/gear/GravityClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gear.gravity;

import java.util.HashMap;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.gear.ExoEvents;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

/** The server's part of the Gravity Boots: energy, other players, and an upright player whenever in doubt. */
public final class GravityServer {

    private static final int FE_PER_TICK = 2;
    /** Ticks without fall damage after turning back to the floor. */
    private static final int GRACE_TICKS = 100;
    /** Ticks the client gets to turn back by itself. */
    private static final int FORCE_TICKS = 60;
    /** The farthest a step may be that comes with turning. */
    private static final double MAX_SHIFT = 4.0D;

    static GravityMessage.Receiver clientReceiver;

    private static final Map<UUID, Integer> DROP_ASKED = new HashMap<UUID, Integer>();
    private static final Map<UUID, Integer> GRACE = new HashMap<UUID, Integer>();
    private static final Queue<Runnable> WAITING = new ConcurrentLinkedQueue<Runnable>();
    private static SimpleNetworkWrapper channel;

    /** Register on both event buses. */
    public GravityServer() {}

    public static synchronized void init() {
        if (channel == null) {
            channel = NetworkRegistry.INSTANCE.newSimpleChannel("scc_walls");
            channel.registerMessage(GravityMessage.OnServer.class, GravityMessage.class, 0, Side.SERVER);
            channel.registerMessage(GravityMessage.OnClient.class, GravityMessage.class, 1, Side.CLIENT);
        }
    }

    public static void setClientReceiver(GravityMessage.Receiver receiver) {
        clientReceiver = receiver;
    }

    public static void tellServer(int side, boolean worldLook, Vec3 feet) {
        channel
            .sendToServer(new GravityMessage(0, side, worldLook, 0, feet.xCoord, feet.yCoord, feet.zCoord));
    }

    /** Called on a network thread. */
    static void asked(final EntityPlayerMP player, final int side, final boolean worldLook, final double x,
        final double y, final double z) {
        WAITING.add(new Runnable() {

            @Override
            public void run() {
                ForgeDirection down = ForgeDirection.getOrientation(side);
                if (down != ForgeDirection.DOWN && !mayRotate(player)) {
                    channel.sendTo(message(player, 0, false, GravityMessage.DROP), player);
                    return;
                }
                turn(player, down, worldLook, GravityFrame.vec(x, y, z));
            }
        });
    }

    private static boolean mayRotate(EntityPlayer player) {
        return player.isEntityAlive() && !player.capabilities.isFlying
            && player.ridingEntity == null
            && !player.isPlayerSleeping()
            && ExoEvents.wornActive(player, GearEffect.GRAVITY_BOOTS, FE_PER_TICK) != null;
    }

    private static GravityMessage message(EntityPlayer player, int side, boolean worldLook, int kind) {
        return new GravityMessage(player.getEntityId(), side, worldLook, kind, 0.0D, 0.0D, 0.0D);
    }

    private static void turn(EntityPlayerMP player, ForgeDirection down, boolean worldLook, Vec3 feet) {
        ForgeDirection before = GravityFrame.gravity(player);
        Vec3 old = GravityFrame.vec(player.posX, player.posY, player.posZ);
        ((GravityHolder) player).scc$setGravity(down.ordinal(), worldLook && down != ForgeDirection.DOWN);
        if (feet.distanceTo(old) < MAX_SHIFT && fits(player, down, feet)) {
            player.setPosition(feet.xCoord, feet.yCoord, feet.zCoord);
        } else {
            player.setPosition(old.xCoord, old.yCoord, old.zCoord);
        }
        player.fallDistance = 0.0F;
        if (down == ForgeDirection.DOWN) {
            DROP_ASKED.remove(player.getUniqueID());
            if (before != ForgeDirection.DOWN) {
                GRACE.put(player.getUniqueID(), Integer.valueOf(0));
            }
        }
        show(player);
    }

    private static boolean fits(EntityPlayer player, ForgeDirection down, Vec3 feet) {
        AxisAlignedBB box = GravityFrame.box(down, feet, player.width, player.height);
        return player.worldObj.getCollidingBoundingBoxes(player, box.contract(0.02D, 0.02D, 0.02D))
            .isEmpty();
    }

    /** Tells everybody who sees this player. */
    private static void show(EntityPlayer player) {
        if (player.worldObj instanceof WorldServer) {
            GravityHolder holder = (GravityHolder) player;
            ((WorldServer) player.worldObj).getEntityTracker()
                .func_151247_a(
                    player,
                    channel.getPacketFrom(
                        message(
                            player,
                            holder.scc$gravity(),
                            holder.scc$worldLook(),
                            GravityMessage.SHOW)));
        }
    }

    /**
     * The server puts a player somewhere (teleport, a refused step). A place given that way is for upright players.
     */
    public static void placed(EntityPlayerMP player) {
        if (GravityFrame.rotated(player)) {
            reset(player);
            channel.sendTo(message(player, 0, false, GravityMessage.RESET), player);
        }
    }

    private static void reset(EntityPlayer player) {
        if (!GravityFrame.rotated(player)) {
            return;
        }
        ((GravityHolder) player).scc$setGravity(0, false);
        player.setPosition(player.posX, player.posY, player.posZ);
        player.fallDistance = 0.0F;
        DROP_ASKED.remove(player.getUniqueID());
        GRACE.put(player.getUniqueID(), Integer.valueOf(0));
        show(player);
    }

    /**
     * A step of a turned player, in place of the ordinary check that thinks of the world's own height. Returns false
     * when the step is not possible; the player then stays where it is.
     */
    public static boolean step(EntityPlayerMP player, double x, double y, double z) {
        Vec3 feet = GravityFrame.vec(x, y, z);
        if (Double.isNaN(x + y + z) || feet.distanceTo(
            GravityFrame.vec(player.posX, player.posY, player.posZ)) > MAX_SHIFT
            || !fits(player, GravityFrame.gravity(player), feet)) {
            return false;
        }
        player.setPosition(x, y, z);
        return true;
    }

    /** True once for the fall that follows turning back to the floor. */
    public static boolean caughtFall(EntityPlayer player) {
        return GRACE.remove(player.getUniqueID()) != null;
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            for (Runnable next = WAITING.poll(); next != null; next = WAITING.poll()) {
                try {
                    next.run();
                } catch (RuntimeException e) {
                    SccLog.warning(SccLog.Part.GEAR, "Gravity Boots could not turn a player", e);
                }
            }
        }
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        UUID id = player.getUniqueID();
        Integer grace = GRACE.get(id);
        if (grace != null) {
            if (grace.intValue() > GRACE_TICKS) {
                GRACE.remove(id);
            } else {
                GRACE.put(id, Integer.valueOf(grace.intValue() + 1));
            }
        }
        if (!GravityFrame.rotated(player)) {
            DROP_ASKED.remove(id);
            return;
        }
        player.fallDistance = 0.0F;
        ItemStack boots = ExoEvents.wornActive(player, GearEffect.GRAVITY_BOOTS, FE_PER_TICK);
        if (boots != null && mayRotate(player) && StellarGear.use(boots, FE_PER_TICK, player)) {
            DROP_ASKED.remove(id);
            return;
        }
        Integer asked = DROP_ASKED.get(id);
        int ticks = asked == null ? 1 : asked.intValue() + 1;
        DROP_ASKED.put(id, Integer.valueOf(ticks));
        if (ticks % 10 == 1) {
            channel.sendTo(message(player, 0, false, GravityMessage.DROP), player);
        }
        if (ticks > FORCE_TICKS) {
            placed(player);
        }
    }

    @SubscribeEvent
    public void onSeen(PlayerEvent.StartTracking event) {
        if (GravityFrame.rotated(event.target) && event.entityPlayer instanceof EntityPlayerMP) {
            GravityHolder holder = (GravityHolder) event.target;
            channel.sendTo(
                message(
                    (EntityPlayer) event.target,
                    holder.scc$gravity(),
                    holder.scc$worldLook(),
                    GravityMessage.SHOW),
                (EntityPlayerMP) event.entityPlayer);
        }
    }

    @SubscribeEvent
    public void onDimension(PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            placed((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public void onRespawn(PlayerRespawnEvent event) {
        reset(event.player);
    }

    /** Saved upright, so that nobody comes back inside a block. */
    @SubscribeEvent
    public void onLeave(PlayerLoggedOutEvent event) {
        EntityPlayer player = event.player;
        if (GravityFrame.rotated(player)) {
            AxisAlignedBB box = GravityWalk.uprightBox(player, GravityFrame.gravity(player), false);
            ((GravityHolder) player).scc$setGravity(0, false);
            if (box != null) {
                player.setPosition((box.minX + box.maxX) / 2.0D, box.minY, (box.minZ + box.maxZ) / 2.0D);
            }
        }
        DROP_ASKED.remove(player.getUniqueID());
        GRACE.remove(player.getUniqueID());
    }

    /** Arrows and thrown things leave from the turned eyes, the way the player looks. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onShot(EntityJoinWorldEvent event) {
        if (event.world.isRemote) {
            return;
        }
        Entity shooter = event.entity instanceof EntityArrow ? ((EntityArrow) event.entity).shootingEntity
            : event.entity instanceof EntityThrowable ? ((EntityThrowable) event.entity).getThrower() : null;
        if (!GravityFrame.localLook(shooter) || event.entity.ticksExisted > 0) {
            return;
        }
        Entity shot = event.entity;
        ForgeDirection down = GravityFrame.gravity(shooter);
        Vec3 eye = GravityFrame
            .above(down, GravityFrame.vec(shooter.posX, shooter.posY, shooter.posZ), 1.52D);
        shot.setPosition(eye.xCoord, eye.yCoord, eye.zCoord);
        Vec3 motion = GravityFrame.toWorld(down, shot.motionX, shot.motionY, shot.motionZ);
        shot.motionX = motion.xCoord;
        shot.motionY = motion.yCoord;
        shot.motionZ = motion.zCoord;
        double flat = Math.sqrt(motion.xCoord * motion.xCoord + motion.zCoord * motion.zCoord);
        shot.prevRotationYaw = shot.rotationYaw = (float) Math.toDegrees(Math.atan2(motion.xCoord, motion.zCoord));
        shot.prevRotationPitch = shot.rotationPitch = (float) Math.toDegrees(Math.atan2(motion.yCoord, flat));
    }

    /** Thrown items leave from the turned eyes as well. */
    @SubscribeEvent
    public void onToss(ItemTossEvent event) {
        EntityPlayer player = event.player;
        if (!GravityFrame.localLook(player)) {
            return;
        }
        EntityItem item = event.entityItem;
        ForgeDirection down = GravityFrame.gravity(player);
        Vec3 eye = GravityFrame.above(down, GravityFrame.vec(player.posX, player.posY, player.posZ), 1.32D);
        item.setPosition(eye.xCoord, eye.yCoord, eye.zCoord);
        Vec3 motion = GravityFrame.toWorld(down, item.motionX, item.motionY, item.motionZ);
        item.motionX = motion.xCoord;
        item.motionY = motion.yCoord;
        item.motionZ = motion.zCoord;
    }
}
