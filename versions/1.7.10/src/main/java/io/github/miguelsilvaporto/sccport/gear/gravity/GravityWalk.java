/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Walking on walls and ceilings, following Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/GravityBoots.java, gear/GravityFrame.java and client/gear/GravityClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gear.gravity;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.potion.Potion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.gear.ExoEvents;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;

/**
 * How the player of this computer walks with Gravity Boots. The client decides where it walks, as for
 * ordinary walking; the server follows and checks ({@link GravityServer}).
 */
public final class GravityWalk {

    private static final int FE_PER_TICK = 2;
    private static final int MAX_AIR = 30;
    private static final double REACH_WALK = 0.7D;
    private static final double REACH_JUMP = 2.3D;
    private static final int PUSH_FLOOR = 3;
    private static final int PUSH_EDGE = 2;
    private static final int COOLDOWN = 4;
    private static final double GRAVITY = 0.08D;

    /** What only the client can do; null on a dedicated server. */
    public interface Hooks {

        boolean isLocal(EntityPlayer player);

        /** Another way of moving is at work (wings, flight). */
        boolean busy(EntityPlayer player);

        boolean cameraFollows();

        void switched(EntityPlayer player, ForgeDirection from, ForgeDirection to, double[] turn, Vec3 eyeBefore,
            Vec3 eyeAfter);

        void tellServer(int side, boolean worldLook, Vec3 feet);
    }

    public static Hooks hooks;

    private static EntityPlayer tracked;
    private static ForgeDirection pushSide;
    private static int pushTicks;
    private static int airTicks;
    private static boolean jumped;
    private static boolean dropRequested;
    private static int cooldown;
    private static double stepDistance;

    private GravityWalk() {}

    private static void track(EntityPlayer player) {
        if (tracked != player) {
            tracked = player;
            forget();
            cooldown = 0;
            dropRequested = false;
        }
    }

    private static void forget() {
        pushSide = null;
        pushTicks = 0;
        airTicks = 0;
        jumped = false;
    }

    /** The server wants the player back on the floor, for instance because the boots are empty. */
    public static void requestDrop() {
        dropRequested = true;
    }

    static boolean mayRotate(EntityPlayer player) {
        return player.isEntityAlive() && !player.noClip
            && !player.capabilities.isFlying
            && player.ridingEntity == null
            && !player.isPlayerSleeping()
            && !player.isInWater()
            && !player.handleLavaMovement()
            && ExoEvents.wornActive(player, GearEffect.GRAVITY_BOOTS, FE_PER_TICK) != null;
    }

    private static boolean local(Object entity) {
        return entity instanceof EntityPlayer && hooks != null && hooks.isLocal((EntityPlayer) entity);
    }

    /** Walking on a wall or ceiling. True when it replaces the ordinary walking. */
    public static boolean travel(Object entity, float strafe, float forward) {
        if (!(entity instanceof EntityPlayer) || !GravityFrame.rotated((EntityPlayer) entity)) {
            return false;
        }
        if (!local(entity)) {
            return true;
        }
        EntityPlayer player = (EntityPlayer) entity;
        track(player);
        ForgeDirection down = GravityFrame.gravity(player);
        if (cooldown > 0) {
            cooldown--;
        }
        if ((dropRequested || player.isSneaking() || !mayRotate(player)) && revert(player, down, false)) {
            return false;
        }
        walk(player, down, strafe, forward);
        return true;
    }

    private static void walk(EntityPlayer player, ForgeDirection down, float strafe, float forward) {
        Vec3 motion = GravityFrame.toLocal(down, player.motionX, player.motionY, player.motionZ);
        boolean ground = player.onGround;
        Vec3 input = inputDir(player, down, strafe, forward);
        double strength = Math.min(1.0D, Math.sqrt(strafe * strafe + forward * forward));
        double speed = (ground ? player.getAIMoveSpeed() : player.isSprinting() ? 0.026D : 0.02D) * strength;
        double wantX = motion.xCoord + input.xCoord * speed;
        double wantY = motion.yCoord;
        double wantZ = motion.zCoord + input.zCoord * speed;

        Vec3 before = GravityFrame.feet(down, player.boundingBox);
        Vec3 want = GravityFrame.toWorld(down, wantX, wantY, wantZ);
        float step = player.stepHeight;
        // Stepping up works along the world's own height, which is sideways here.
        player.stepHeight = 0.0F;
        try {
            player.moveEntity(want.xCoord, want.yCoord, want.zCoord);
        } finally {
            player.stepHeight = step;
        }
        Vec3 after = GravityFrame.feet(down, player.boundingBox);
        Vec3 done = GravityFrame.toLocal(
            down,
            after.xCoord - before.xCoord,
            after.yCoord - before.yCoord,
            after.zCoord - before.zCoord);
        boolean hitX = Math.abs(done.xCoord - wantX) > 1.0E-6D;
        boolean hitY = Math.abs(done.yCoord - wantY) > 1.0E-6D;
        boolean hitZ = Math.abs(done.zCoord - wantZ) > 1.0E-6D;
        ground = hitY && wantY < 0.0D;

        double drag = ground ? 0.546D : 0.91D;
        Vec3 next = GravityFrame.toWorld(
            down,
            (hitX ? 0.0D : wantX) * drag,
            ((hitY ? 0.0D : wantY) - GRAVITY) * 0.98D,
            (hitZ ? 0.0D : wantZ) * drag);
        player.motionX = next.xCoord;
        player.motionY = next.yCoord;
        player.motionZ = next.zCoord;
        player.onGround = ground;
        player.isCollidedVertically = hitY;
        player.isCollidedHorizontally = hitX || hitZ;
        player.isCollided = hitX || hitY || hitZ;
        player.fallDistance = 0.0F;
        double walked = Math.sqrt(done.xCoord * done.xCoord + done.zCoord * done.zCoord);
        swingLegs(player, walked);
        stepSound(player, down, ground, walked);

        if (turnIntoWall(player, down, input, hitX, wantX, hitZ, wantZ)) {
            return;
        }
        if (ground) {
            airTicks = 0;
            jumped = false;
            return;
        }
        airTicks++;
        double reach = jumped ? REACH_JUMP : REACH_WALK;
        boolean surface = !free(
            player,
            player.boundingBox.addCoord(down.offsetX * reach, down.offsetY * reach, down.offsetZ * reach));
        if (!surface && !jumped && airTicks <= 4) {
            boolean steering = lengthSquared(input) > 0.01D;
            if (outer(player, down, steering ? input.xCoord : wantX, steering ? input.zCoord : wantZ)) {
                return;
            }
        }
        if (!surface || airTicks > MAX_AIR) {
            revert(player, down, true);
        }
    }

    private static boolean turnIntoWall(EntityPlayer player, ForgeDirection down, Vec3 input, boolean hitX,
        double wantX, boolean hitZ, double wantZ) {
        ForgeDirection wall = null;
        if (cooldown == 0 && lengthSquared(input) > 0.01D && !hooks.busy(player)) {
            if (hitX && Math.abs(wantX) > 1.0E-4D && Math.signum(wantX) * input.xCoord > 0.6D) {
                wall = GravityFrame.nearest(GravityFrame.toWorld(down, Math.signum(wantX), 0.0D, 0.0D));
            } else if (hitZ && Math.abs(wantZ) > 1.0E-4D && Math.signum(wantZ) * input.zCoord > 0.6D) {
                wall = GravityFrame.nearest(GravityFrame.toWorld(down, 0.0D, 0.0D, Math.signum(wantZ)));
            }
        }
        if (wall == null || !touching(player, player.boundingBox, wall)) {
            pushSide = null;
            pushTicks = 0;
            return false;
        }
        push(wall);
        return pushTicks >= PUSH_EDGE && corner(player, down, wall);
    }

    private static void push(ForgeDirection side) {
        pushTicks = side == pushSide ? pushTicks + 1 : 1;
        pushSide = side;
    }

    private static void swingLegs(EntityPlayer player, double walked) {
        player.prevLimbSwingAmount = player.limbSwingAmount;
        float amount = Math.min(1.0F, (float) walked * 4.0F);
        player.limbSwingAmount += (amount - player.limbSwingAmount) * 0.4F;
        player.limbSwing += player.limbSwingAmount;
    }

    private static void stepSound(EntityPlayer player, ForgeDirection down, boolean ground, double walked) {
        if (!ground) {
            return;
        }
        stepDistance += walked;
        if (stepDistance < (player.isSprinting() ? 1.3D : 1.7D)) {
            return;
        }
        stepDistance = 0.0D;
        Vec3 under = GravityFrame.above(down, GravityFrame.feet(down, player.boundingBox), -0.2D);
        Block block = player.worldObj.getBlock(
            MathHelper.floor_double(under.xCoord),
            MathHelper.floor_double(under.yCoord),
            MathHelper.floor_double(under.zCoord));
        if (block.getMaterial() != net.minecraft.block.material.Material.air) {
            player.playSound(
                block.stepSound.getStepResourcePath(),
                block.stepSound.getVolume() * 0.15F,
                block.stepSound.getPitch());
        }
    }

    /** After ordinary walking: looks whether the player pushes into a wall or bumps the ceiling. */
    public static void afterTravel(Object entity, float strafe, float forward, boolean jumping) {
        if (!local(entity) || GravityFrame.rotated((EntityPlayer) entity)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) entity;
        track(player);
        dropRequested = false;
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        if (player.isSneaking() || !mayRotate(player) || hooks.busy(player)) {
            pushTicks = 0;
            return;
        }
        AxisAlignedBB box = player.boundingBox;
        if (player.isCollidedVertically && !player.onGround
            && jumping
            && touching(player, box, ForgeDirection.UP)) {
            apply(player, ForgeDirection.DOWN, ForgeDirection.UP, box.copy(), false);
            return;
        }
        ForgeDirection wall = wallAhead(player, box, inputDir(player, ForgeDirection.DOWN, strafe, forward));
        if (wall == null) {
            pushTicks = 0;
            pushSide = null;
            return;
        }
        push(wall);
        if (pushTicks >= PUSH_FLOOR) {
            corner(player, ForgeDirection.DOWN, wall);
        }
    }

    /** A wall at least two blocks high that the player walks into. */
    private static ForgeDirection wallAhead(EntityPlayer player, AxisAlignedBB box, Vec3 input) {
        if (!player.isCollidedHorizontally || lengthSquared(input) <= 0.01D) {
            return null;
        }
        AxisAlignedBB upper = AxisAlignedBB
            .getBoundingBox(box.minX, box.minY + 1.0D, box.minZ, box.maxX, box.maxY, box.maxZ);
        for (int i = 2; i < 6; i++) {
            ForgeDirection side = ForgeDirection.getOrientation(i);
            if (side.offsetX * input.xCoord + side.offsetZ * input.zCoord >= 0.6D && touching(player, box, side)
                && touching(player, upper, side)) {
                return side;
            }
        }
        return null;
    }

    /** A jump away from a wall or ceiling. True when it replaces the ordinary jump. */
    public static boolean jump(Object entity) {
        if (!(entity instanceof EntityPlayer) || !GravityFrame.rotated((EntityPlayer) entity)) {
            return false;
        }
        if (!local(entity)) {
            return true;
        }
        EntityPlayer player = (EntityPlayer) entity;
        ForgeDirection down = GravityFrame.gravity(player);
        Vec3 motion = GravityFrame.toLocal(down, player.motionX, player.motionY, player.motionZ);
        double up = 0.42D;
        if (player.isPotionActive(Potion.jump)) {
            up += (player.getActivePotionEffect(Potion.jump)
                .getAmplifier() + 1) * 0.1D;
        }
        double x = motion.xCoord;
        double z = motion.zCoord;
        if (player.isSprinting()) {
            Vec3 ahead = inputDir(player, down, 0.0F, 1.0F);
            x += ahead.xCoord * 0.2D;
            z += ahead.zCoord * 0.2D;
        }
        Vec3 next = GravityFrame.toWorld(down, x, up, z);
        player.motionX = next.xCoord;
        player.motionY = next.yCoord;
        player.motionZ = next.zCoord;
        player.isAirBorne = true;
        jumped = true;
        ForgeHooks.onLivingJump(player);
        return true;
    }

    private static double lengthSquared(Vec3 v) {
        return v.xCoord * v.xCoord + v.yCoord * v.yCoord + v.zCoord * v.zCoord;
    }

    /** Where the keys point to, on the surface the player stands on. */
    static Vec3 inputDir(EntityPlayer player, ForgeDirection down, float strafe, float forward) {
        double length = Math.sqrt(strafe * strafe + forward * forward);
        if (length < 1.0E-4D) {
            return GravityFrame.vec(0.0D, 0.0D, 0.0D);
        }
        double side = strafe / length;
        double ahead = forward / length;
        double yaw = Math.toRadians(player.rotationYaw);
        double x = -Math.sin(yaw);
        double z = Math.cos(yaw);
        if (down != ForgeDirection.DOWN && !GravityFrame.localLook(player)) {
            Vec3 look = GravityFrame.toLocal(down, player.getLook(1.0F));
            double flat = Math.sqrt(look.xCoord * look.xCoord + look.zCoord * look.zCoord);
            if (flat < 0.35D) {
                Vec3 up = GravityFrame.toLocal(down, 0.0D, 1.0D, 0.0D);
                double upFlat = Math.sqrt(up.xCoord * up.xCoord + up.zCoord * up.zCoord);
                look = upFlat > 0.5D ? up : GravityFrame.toLocal(down, x, 0.0D, z);
                flat = Math.sqrt(look.xCoord * look.xCoord + look.zCoord * look.zCoord);
            }
            if (flat > 1.0E-4D) {
                x = look.xCoord / flat;
                z = look.zCoord / flat;
            }
        }
        return GravityFrame.vec(ahead * x + side * z, 0.0D, ahead * z - side * x);
    }

    private static boolean touching(EntityPlayer player, AxisAlignedBB box, ForgeDirection side) {
        return !free(player, box.addCoord(side.offsetX * 0.06D, side.offsetY * 0.06D, side.offsetZ * 0.06D));
    }

    static boolean free(EntityPlayer player, AxisAlignedBB box) {
        return player.worldObj.getCollidingBoundingBoxes(player, box.contract(1.0E-7D, 1.0E-7D, 1.0E-7D))
            .isEmpty();
    }

    /** From one surface onto the one the player walks into. */
    static boolean corner(EntityPlayer player, ForgeDirection from, ForgeDirection to) {
        AxisAlignedBB box = from == to.getOpposite() ? player.boundingBox.copy()
            : cornerBox(player.boundingBox, from, to, player.width, player.height);
        return free(player, box) && touching(player, box, to) && apply(player, from, to, box, true);
    }

    static AxisAlignedBB cornerBox(AxisAlignedBB body, ForgeDirection from, ForgeDirection to, double width,
        double height) {
        double[] min = new double[3];
        double[] max = new double[3];
        for (int axis = 0; axis < 3; axis++) {
            boolean along = axis == GravityFrame.axisOf(to);
            double size = along ? height : width;
            ForgeDirection against = along ? to : axis == GravityFrame.axisOf(from) ? from : null;
            if (against == null) {
                double middle = (GravityFrame.min(body, axis) + GravityFrame.max(body, axis)) / 2.0D;
                min[axis] = middle - size / 2.0D;
                max[axis] = middle + size / 2.0D;
            } else if (GravityFrame.offset(against, axis) > 0) {
                max[axis] = GravityFrame.max(body, axis);
                min[axis] = max[axis] - size;
            } else {
                min[axis] = GravityFrame.min(body, axis);
                max[axis] = min[axis] + size;
            }
        }
        return GravityFrame.boxOf(min, max);
    }

    /** Around an outer edge: from the top of a block onto its side. */
    static boolean outer(EntityPlayer player, ForgeDirection down, double x, double z) {
        if (Math.abs(x) < 1.0E-4D && Math.abs(z) < 1.0E-4D) {
            return false;
        }
        ForgeDirection ahead = GravityFrame.nearest(
            Math.abs(x) >= Math.abs(z) ? GravityFrame.toWorld(down, Math.signum(x), 0.0D, 0.0D)
                : GravityFrame.toWorld(down, 0.0D, 0.0D, Math.signum(z)));
        int aheadAxis = GravityFrame.axisOf(ahead);
        int downAxis = GravityFrame.axisOf(down);
        if (aheadAxis == downAxis) {
            return false;
        }
        AxisAlignedBB body = player.boundingBox;
        boolean aheadPlus = GravityFrame.offset(ahead, aheadAxis) > 0;
        boolean downPlus = GravityFrame.offset(down, downAxis) > 0;
        double sole = downPlus ? GravityFrame.max(body, downAxis) : GravityFrame.min(body, downAxis);
        AxisAlignedBB search = body
            .addCoord(-ahead.offsetX * 1.2D, -ahead.offsetY * 1.2D, -ahead.offsetZ * 1.2D)
            .addCoord(down.offsetX * 0.3D, down.offsetY * 0.3D, down.offsetZ * 0.3D);
        double edge = Double.NaN;
        double top = Double.NaN;
        @SuppressWarnings("unchecked")
        List<AxisAlignedBB> blocks = player.worldObj.getCollidingBoundingBoxes(player, search);
        for (AxisAlignedBB block : blocks) {
            double surface = downPlus ? GravityFrame.min(block, downAxis) : GravityFrame.max(block, downAxis);
            boolean level = downPlus ? surface >= sole - 0.8D && surface <= sole + 0.3D
                : surface <= sole + 0.8D && surface >= sole - 0.3D;
            double side = aheadPlus ? GravityFrame.max(block, aheadAxis) : GravityFrame.min(block, aheadAxis);
            if (level && (Double.isNaN(edge) || (aheadPlus ? side > edge : side < edge))) {
                edge = side;
                top = surface;
            }
        }
        if (Double.isNaN(edge) || (aheadPlus ? edge > GravityFrame.min(body, aheadAxis) + 0.001D
            : edge < GravityFrame.max(body, aheadAxis) - 0.001D)) {
            return false;
        }
        double[] min = new double[3];
        double[] max = new double[3];
        for (int axis = 0; axis < 3; axis++) {
            if (axis == aheadAxis) {
                min[axis] = aheadPlus ? edge : edge - player.height;
                max[axis] = min[axis] + player.height;
            } else if (axis == downAxis) {
                min[axis] = downPlus ? top : top - player.width;
                max[axis] = min[axis] + player.width;
            } else {
                double middle = (GravityFrame.min(body, axis) + GravityFrame.max(body, axis)) / 2.0D;
                min[axis] = middle - player.width / 2.0D;
                max[axis] = middle + player.width / 2.0D;
            }
        }
        AxisAlignedBB box = GravityFrame.boxOf(min, max);
        ForgeDirection to = ahead.getOpposite();
        return free(player, box) && touching(player, box, to) && apply(player, down, to, box, true);
    }

    /** Back to the ordinary floor; false when there is no room to stand upright. */
    static boolean revert(EntityPlayer player, ForgeDirection from, boolean overEdge) {
        AxisAlignedBB box = uprightBox(player, from, overEdge);
        if (box == null) {
            return false;
        }
        dropRequested = false;
        return apply(player, from, ForgeDirection.DOWN, box, false);
    }

    /** Room for the upright player near where the turned player is, or null. */
    static AxisAlignedBB uprightBox(EntityPlayer player, ForgeDirection from, boolean overEdge) {
        AxisAlignedBB body = player.boundingBox;
        if (from.offsetY != 0) {
            return body.copy();
        }
        double width = player.width;
        double height = player.height;
        int axis = GravityFrame.axisOf(from);
        int other = axis == 0 ? 2 : 0;
        boolean plus = GravityFrame.offset(from, axis) > 0;
        double middle = (GravityFrame.min(body, other) + GravityFrame.max(body, other)) / 2.0D;
        if (overEdge) {
            double start = plus ? GravityFrame.max(body, axis) : GravityFrame.min(body, axis) - width;
            AxisAlignedBB box = upright(axis, start, middle, body.minY, width, height);
            if (free(player, box) && !free(player, box.addCoord(0.0D, -1.0D, 0.0D))) {
                return box;
            }
        }
        double start = plus ? GravityFrame.max(body, axis) - width : GravityFrame.min(body, axis);
        double low = (body.minY + body.maxY) / 2.0D - height / 2.0D;
        for (int i = 0; i <= 16; i++) {
            double shift = (i + 1) / 2 * 0.15D * (i % 2 == 0 ? 1 : -1);
            AxisAlignedBB box = upright(axis, start, middle, low + shift, width, height);
            if (free(player, box)) {
                return box;
            }
        }
        return null;
    }

    private static AxisAlignedBB upright(int axis, double start, double middle, double low, double width,
        double height) {
        double half = width / 2.0D;
        return axis == 0
            ? AxisAlignedBB.getBoundingBox(start, low, middle - half, start + width, low + height, middle + half)
            : AxisAlignedBB.getBoundingBox(middle - half, low, start, middle + half, low + height, start + width);
    }

    private static boolean apply(EntityPlayer player, ForgeDirection from, ForgeDirection to, AxisAlignedBB box,
        boolean keepSpeed) {
        GravityHolder holder = (GravityHolder) player;
        boolean worldBefore = from != ForgeDirection.DOWN && holder.scc$worldLook();
        boolean worldAfter = to != ForgeDirection.DOWN && !hooks.cameraFollows();
        Vec3 look = player.getLook(1.0F);
        double[] turn = GravityFrame.turn(from, to, look);
        float[] angles = turnedLook(player, from, to, turn, look, worldBefore, worldAfter);
        Vec3 eyeBefore = eye(player, from, GravityFrame.feet(from, player.boundingBox));

        Vec3 motion = GravityFrame.vec(player.motionX, player.motionY, player.motionZ);
        if (keepSpeed && from != to.getOpposite()) {
            motion = GravityFrame.rotate(turn, motion);
        }
        holder.scc$setGravity(to.ordinal(), worldAfter);
        Vec3 feet = GravityFrame.feet(to, box);
        place(player, to, feet);
        look(player, angles);
        player.motionX = motion.xCoord;
        player.motionY = motion.yCoord;
        player.motionZ = motion.zCoord;
        player.onGround = false;
        player.fallDistance = 0.0F;
        forget();
        cooldown = COOLDOWN;
        hooks.tellServer(to.ordinal(), worldAfter, feet);
        hooks.switched(player, from, to, turn, eyeBefore, eye(player, to, feet));
        return true;
    }

    private static Vec3 eye(EntityPlayer player, ForgeDirection down, Vec3 feet) {
        return GravityFrame.above(down, feet, player.yOffset);
    }

    static void place(EntityPlayer player, ForgeDirection down, Vec3 feet) {
        Vec3 at = GravityFrame.above(down, feet, player.yOffset);
        player.ySize = 0.0F;
        player.setPosition(at.xCoord, at.yCoord, at.zCoord);
        player.prevPosX = player.lastTickPosX = at.xCoord;
        player.prevPosY = player.lastTickPosY = at.yCoord;
        player.prevPosZ = player.lastTickPosZ = at.zCoord;
    }

    private static void look(EntityPlayer player, float[] angles) {
        float by = MathHelper.wrapAngleTo180_float(angles[0] - player.rotationYaw);
        player.rotationYaw += by;
        player.prevRotationYaw += by;
        player.rotationYawHead += by;
        player.prevRotationYawHead += by;
        player.renderYawOffset += by;
        player.prevRenderYawOffset += by;
        player.rotationPitch = Math.max(-90.0F, Math.min(90.0F, angles[1]));
        player.prevRotationPitch = player.rotationPitch;
    }

    /** Yaw and pitch after the switch, so that the player goes on looking ahead. */
    private static float[] turnedLook(EntityPlayer player, ForgeDirection from, ForgeDirection to, double[] turn,
        Vec3 look, boolean worldBefore, boolean worldAfter) {
        float yaw = player.rotationYaw;
        float pitch = player.rotationPitch;
        if (!worldBefore && !worldAfter) {
            double angle = Math.toRadians(yaw);
            Vec3 ahead = GravityFrame.toLocal(
                to,
                GravityFrame.rotate(turn, GravityFrame.toWorld(from, -Math.sin(angle), 0.0D, Math.cos(angle))));
            return new float[] { yawOf(ahead, yaw), pitch };
        }
        if (worldBefore && !worldAfter && to != ForgeDirection.DOWN) {
            Vec3 local = GravityFrame.toLocal(to, look);
            return new float[] { yawOf(local, yaw), pitchOf(local) };
        }
        if (!worldBefore && from != ForgeDirection.DOWN) {
            return new float[] { yawOf(look, yaw), pitchOf(look) };
        }
        return new float[] { yaw, pitch };
    }

    private static float yawOf(Vec3 v, float otherwise) {
        return v.xCoord * v.xCoord + v.zCoord * v.zCoord < 1.0E-6D ? otherwise
            : (float) Math.toDegrees(Math.atan2(-v.xCoord, v.zCoord));
    }

    private static float pitchOf(Vec3 v) {
        return (float) -Math.toDegrees(Math.asin(Math.max(-1.0D, Math.min(1.0D, v.yCoord))));
    }

    /** The server moved the player (teleport, death, another dimension): upright at once. */
    public static void hardReset(EntityPlayer player) {
        if (!GravityFrame.rotated(player)) {
            return;
        }
        ForgeDirection from = GravityFrame.gravity(player);
        GravityHolder holder = (GravityHolder) player;
        Vec3 look = player.getLook(1.0F);
        float[] angles = turnedLook(
            player,
            from,
            ForgeDirection.DOWN,
            GravityFrame.turn(from, ForgeDirection.DOWN, look),
            look,
            holder.scc$worldLook(),
            false);
        holder.scc$setGravity(0, false);
        look(player, angles);
        player.motionX = 0.0D;
        player.motionY = 0.0D;
        player.motionZ = 0.0D;
        forget();
        dropRequested = false;
        cooldown = COOLDOWN;
    }
}
