/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Gravity Gauntlet: lifting, holding, throwing and pulling,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/Gauntlet.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockCake;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockFalling;
import net.minecraft.block.BlockPistonExtension;
import net.minecraft.block.BlockPistonMoving;
import net.minecraft.block.BlockSnow;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

/**
 * What is held stays an entity of the world all the time: it is saved with its chunk and nothing about the holding is
 * written into it. Whatever ends the holding, a restart included, leaves an ordinary creature, item or falling block.
 */
public final class Gauntlet {

    private static final class Held {

        final EntityPlayer player;
        final Entity entity;
        int ticks;

        Held(EntityPlayer player, Entity entity) {
            this.player = player;
            this.entity = entity;
        }
    }

    private static final class Click {

        final Entity target;
        final long time;

        Click(Entity target, long time) {
            this.target = target;
            this.time = time;
        }
    }

    private static final Map<UUID, Held> HELD = new HashMap<UUID, Held>();
    private static final Map<UUID, Click> CLICKS = new HashMap<UUID, Click>();

    private Gauntlet() {}

    static boolean holding(EntityPlayer player) {
        return HELD.containsKey(player.getUniqueID());
    }

    static Entity heldBy(EntityPlayer player) {
        Held held = HELD.get(player.getUniqueID());
        return held == null ? null : held.entity;
    }

    static boolean heldByAnyone(Entity entity) {
        if (!HELD.isEmpty()) {
            for (Held held : HELD.values()) {
                if (held.entity == entity) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * The game sends the click on a creature first and then the use of the item. Only the creature is remembered here,
     * or the second message would throw what the first one lifted.
     */
    static void click(EntityPlayer player, Entity target) {
        CLICKS.put(player.getUniqueID(), new Click(target, player.worldObj.getTotalWorldTime()));
    }

    static Entity takeClick(EntityPlayer player) {
        Click click = CLICKS.remove(player.getUniqueID());
        if (click == null || click.target.isDead || click.target.worldObj != player.worldObj) {
            return null;
        }
        long age = player.worldObj.getTotalWorldTime() - click.time;
        return age >= 0L && age <= 2L ? click.target : null;
    }

    static void use(EntityPlayer player, ItemStack glove) {
        Entity clicked = takeClick(player);
        if (holding(player)) {
            throwHeld(player);
            return;
        }
        if (Gadgets.cooling(player, glove.getItem())) {
            return;
        }
        if (clicked != null) {
            lift(player, glove, clicked);
            return;
        }
        if (player.isSneaking()) {
            pull(player, glove);
            return;
        }
        Vec3 eye = eye(player);
        Vec3 look = player.getLookVec();
        Vec3 end = eye.addVector(
            look.xCoord * Gadgets.GAUNTLET_REACH,
            look.yCoord * Gadgets.GAUNTLET_REACH,
            look.zCoord * Gadgets.GAUNTLET_REACH);
        MovingObjectPosition block = player.worldObj.func_147447_a(copy(eye), copy(end), false, false, false);
        boolean hit = block != null && block.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK;
        Entity entity = lookingAt(player, eye, hit ? block.hitVec : end);
        if (entity == null) {
            entity = inFlight(player, eye, look);
        }
        if (entity != null) {
            lift(player, glove, entity);
        } else if (hit) {
            liftBlock(player, glove, block.blockX, block.blockY, block.blockZ);
        }
    }

    /** On the server posY is the height of the feet. */
    static Vec3 eye(EntityPlayer player) {
        return Vec3.createVectorHelper(player.posX, player.boundingBox.minY + player.getEyeHeight(), player.posZ);
    }

    private static Vec3 copy(Vec3 vector) {
        return Vec3.createVectorHelper(vector.xCoord, vector.yCoord, vector.zCoord);
    }

    private static Entity lookingAt(EntityPlayer player, Vec3 from, Vec3 to) {
        AxisAlignedBB box = AxisAlignedBB
            .getBoundingBox(
                Math.min(from.xCoord, to.xCoord),
                Math.min(from.yCoord, to.yCoord),
                Math.min(from.zCoord, to.zCoord),
                Math.max(from.xCoord, to.xCoord),
                Math.max(from.yCoord, to.yCoord),
                Math.max(from.zCoord, to.zCoord))
            .expand(1.0D, 1.0D, 1.0D);
        Entity best = null;
        double nearest = Double.MAX_VALUE;
        for (Object each : player.worldObj.getEntitiesWithinAABBExcludingEntity(player, box)) {
            Entity entity = (Entity) each;
            if (entity.isDead || !(entity instanceof EntityLivingBase || entity instanceof EntityItem)) {
                continue;
            }
            float border = entity.getCollisionBorderSize();
            AxisAlignedBB target = entity.boundingBox.expand(border, border, border);
            MovingObjectPosition hit = target.calculateIntercept(from, to);
            double distance = target.isVecInside(from) ? 0.0D
                : hit == null ? Double.MAX_VALUE : from.squareDistanceTo(hit.hitVec);
            if (distance < nearest) {
                nearest = distance;
                best = entity;
            }
        }
        return best;
    }

    /** The nearest block in flight the player looks at. It is small and quick, so half a block beside it counts. */
    private static LiftedBlockEntity inFlight(EntityPlayer player, Vec3 eye, Vec3 look) {
        Vec3 to = eye.addVector(
            look.xCoord * Gadgets.GAUNTLET_CATCH,
            look.yCoord * Gadgets.GAUNTLET_CATCH,
            look.zCoord * Gadgets.GAUNTLET_CATCH);
        MovingObjectPosition wall = player.worldObj.func_147447_a(copy(eye), copy(to), false, true, false);
        if (wall != null && wall.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            to = wall.hitVec;
        }
        LiftedBlockEntity best = null;
        double nearest = Double.MAX_VALUE;
        double far = Gadgets.GAUNTLET_CATCH + 1.0D;
        for (Object each : player.worldObj
            .getEntitiesWithinAABBExcludingEntity(player, player.boundingBox.expand(far, far + 1.0D, far))) {
            if (!(each instanceof LiftedBlockEntity) || ((Entity) each).isDead || heldByAnyone((Entity) each)) {
                continue;
            }
            LiftedBlockEntity flying = (LiftedBlockEntity) each;
            AxisAlignedBB target = flying.boundingBox.expand(0.5D, 0.5D, 0.5D);
            MovingObjectPosition hit = target.calculateIntercept(eye, to);
            double distance = target.isVecInside(eye) ? 0.0D
                : hit == null ? Double.MAX_VALUE : eye.squareDistanceTo(hit.hitVec);
            if (distance < nearest) {
                nearest = distance;
                best = flying;
            }
        }
        return best;
    }

    /** @return the key of the reason, or null when the player may lift it */
    static String refusal(EntityPlayer player, Entity entity) {
        if (heldByAnyone(entity)) {
            return "scc.gauntlet.no.owned";
        }
        if (entity instanceof EntityItem || entity instanceof LiftedBlockEntity) {
            return entity.isDead ? "scc.gauntlet.no.kind" : null;
        }
        if (!(entity instanceof EntityLivingBase) || entity instanceof EntityPlayer
            || Gadgets.isArmourStand(entity)
            || !entity.isEntityAlive()) {
            return "scc.gauntlet.no.kind";
        }
        EntityLivingBase living = (EntityLivingBase) entity;
        if (Gadgets.isBoss(living)) {
            return "scc.gauntlet.no.boss";
        }
        if (Gadgets.ownedByOther(player, entity)) {
            return "scc.gauntlet.no.owned";
        }
        return living.getMaxHealth() > Gadgets.LIFT_MAX_HEALTH ? "scc.gauntlet.no.heavy" : null;
    }

    static boolean lift(EntityPlayer player, ItemStack glove, Entity entity) {
        String refusal = refusal(player, entity);
        if (refusal == null && !GravityProtection
            .mayPlaceAt(player, player.worldObj, entity.posX, entity.boundingBox.minY, entity.posZ)) {
            refusal = "scc.gauntlet.no.claim";
        }
        if (refusal == null && !Gadgets.pay(player, glove, Gadgets.FE_LIFT)) {
            refusal = "scc.gadget.nofe";
        }
        if (refusal != null) {
            GravityNotices.refuse(player, refusal);
            return false;
        }
        if (entity.ridingEntity != null) {
            entity.mountEntity(null);
        }
        if (entity.riddenByEntity != null) {
            entity.riddenByEntity.mountEntity(null);
        }
        hold(player, entity);
        if (entity instanceof LiftedBlockEntity) {
            ((LiftedBlockEntity) entity).caughtBy(player);
            // At once: from far away the next tick would find it out of reach and let it go.
            carry(entity, player);
        }
        return true;
    }

    private static void hold(EntityPlayer player, Entity entity) {
        HELD.put(player.getUniqueID(), new Held(player, entity));
        double middle = entity.boundingBox.minY + entity.height / 2.0F;
        Sparks.burst(
            player.worldObj,
            SparkKind.REVERSE_PORTAL,
            entity.posX,
            middle,
            entity.posZ,
            16,
            0.3D,
            0.3D,
            0.3D,
            0.05D);
        ServerSounds
            .playAt(player.worldObj, entity.posX, middle, entity.posZ, SccSoundEvents.BEACON_SELECT, 0.5F, 1.8F);
    }

    static boolean loose(World world, int x, int y, int z, Block block, int meta) {
        Material material = block.getMaterial();
        if (material == Material.air || material.isLiquid()
            || material == Material.fire
            || material == Material.portal) {
            return false;
        }
        if (block.hasTileEntity(meta) || world.getTileEntity(x, y, z) != null) {
            return false;
        }
        if (block instanceof BlockBed || block instanceof BlockDoor
            || block instanceof BlockDoublePlant
            || block instanceof BlockPistonExtension
            || block instanceof BlockPistonMoving
            || block instanceof BlockCake) {
            return false;
        }
        float hardness = block.getBlockHardness(world, x, y, z);
        return hardness >= 0.0F && (block instanceof BlockFalling || hardness <= Gadgets.LIFT_MAX_HARDNESS);
    }

    /** What is left of the block when it cannot be placed again; empty means that it must not be lifted. */
    static List<ItemStack> itemForm(World world, int x, int y, int z, Block block, int meta) {
        List<ItemStack> result = new ArrayList<ItemStack>();
        for (ItemStack each : block.getDrops(world, x, y, z, meta, 0)) {
            if (each != null && each.getItem() != null && each.stackSize > 0) {
                result.add(each);
            }
        }
        if (result.isEmpty() && !(block instanceof BlockSnow)) {
            Item item = Item.getItemFromBlock(block);
            if (item != null) {
                result.add(new ItemStack(item, 1, block.damageDropped(meta)));
            }
        }
        return result;
    }

    static boolean liftBlock(EntityPlayer player, ItemStack glove, int x, int y, int z) {
        World world = player.worldObj;
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        List<ItemStack> drops = loose(world, x, y, z, block, meta) ? itemForm(world, x, y, z, block, meta)
            : new ArrayList<ItemStack>();
        String refusal = drops.isEmpty() ? "scc.gauntlet.no.block"
            : !GravityProtection.mayBreak(player, world, x, y, z, block, meta) ? "scc.gauntlet.no.claim"
                : !Gadgets.canPay(player, glove, Gadgets.FE_LIFT) ? "scc.gadget.nofe" : null;
        // Whoever listens to the break event may have changed the block already.
        if (refusal == null && (world.getBlock(x, y, z) != block || world.getBlockMetadata(x, y, z) != meta)) {
            refusal = "scc.gauntlet.no.block";
        }
        if (refusal != null) {
            GravityNotices.refuse(player, refusal);
            return false;
        }
        LiftedBlockEntity entity = new LiftedBlockEntity(world, x, y, z, block, meta, drops, player);
        entity.setHolder(player);
        if (!world.spawnEntityInWorld(entity)) {
            GravityNotices.refuse(player, "scc.gauntlet.no.claim");
            return false;
        }
        if (!world.setBlockToAir(x, y, z)) {
            entity.setDead();
            GravityNotices.refuse(player, "scc.gauntlet.no.block");
            return false;
        }
        Gadgets.pay(player, glove, Gadgets.FE_LIFT);
        hold(player, entity);
        return true;
    }

    /** Once per server tick, not per movement of the player: a slow connection must not stretch the ten seconds. */
    static void tick() {
        if (HELD.isEmpty()) {
            return;
        }
        for (Held held : new ArrayList<Held>(HELD.values())) {
            tick(held);
        }
    }

    private static void tick(Held held) {
        EntityPlayer player = held.player;
        Entity entity = held.entity;
        ItemStack glove = player.getCurrentEquippedItem();
        held.ticks++;
        if (glove == null || !(glove.getItem() instanceof GravityGauntletItem)
            || !player.isEntityAlive()
            || !inWorld(entity)
            || entity.worldObj != player.worldObj
            || held.ticks > Gadgets.HOLD_MAX
            || distanceSq(player, entity) > 64.0D
            || held.ticks % 4 == 0 && !Gadgets.pay(player, glove, Gadgets.FE_HOLD * 4)) {
            release(player, 0.0D, 0.0D, 0.0D);
            return;
        }
        carry(entity, player);
        entity.motionX = 0.0D;
        entity.motionY = 0.0D;
        entity.motionZ = 0.0D;
        entity.fallDistance = 0.0F;
        entity.isAirBorne = true;
        if (entity instanceof EntityItem) {
            EntityItem item = (EntityItem) entity;
            item.delayBeforeCanPickup = 10;
            // It must not vanish of old age in the player's hand.
            item.age = Math.max(0, item.age - 1);
        }
        if (held.ticks % 3 == 0) {
            Sparks.burst(
                player.worldObj,
                SparkKind.REVERSE_PORTAL,
                entity.posX,
                entity.boundingBox.minY + entity.height / 2.0F,
                entity.posZ,
                2,
                entity.width / 2.0F,
                entity.height / 2.0F,
                entity.width / 2.0F,
                0.01D);
        }
    }

    /**
     * Puts the load where the player looks. Where something is in the way it comes nearer or rests on the ground: the
     * original leaves it behind there, and it was lost as soon as the player walked on. The client asks the same for
     * the block in its own hand, so that it follows the view at once.
     */
    static void carry(Entity entity, EntityPlayer player) {
        World world = entity.worldObj;
        Vec3 eye = Vec3.createVectorHelper(
            player.posX,
            player.boundingBox.minY + (world.isRemote ? 1.62F : player.getEyeHeight()),
            player.posZ);
        Vec3 look = player.getLookVec();
        double half = entity.height / 2.0F;
        double reach = Gadgets.GAUNTLET_HOLD + entity.width / 2.0F;
        double farX = eye.xCoord + look.xCoord * reach;
        double farY = eye.yCoord + look.yCoord * reach;
        double farZ = eye.zCoord + look.zCoord * reach;
        if (loaded(world, farX, farY, farZ)) {
            // Never to the other side of a wall or of the ground.
            MovingObjectPosition hit = world
                .func_147447_a(copy(eye), Vec3.createVectorHelper(farX, farY, farZ), false, true, false);
            if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
                reach = Math.min(reach, eye.distanceTo(hit.hitVec));
            }
        }
        for (double at = reach; at >= 0.3D; at -= 0.1D) {
            double x = eye.xCoord + look.xCoord * at;
            double y = eye.yCoord + look.yCoord * at - half;
            double z = eye.zCoord + look.zCoord * at;
            if (!loaded(world, x, y, z)) {
                continue;
            }
            double top = obstacle(entity, x, y, z);
            if (top > y && top - y <= half + 0.05D) {
                y = top + 0.001D;
                top = obstacle(entity, x, y, z);
            }
            if (top == Double.NEGATIVE_INFINITY) {
                entity.setPosition(x, y + entity.yOffset - entity.ySize, z);
                return;
            }
        }
    }

    private static double distanceSq(EntityPlayer player, Entity entity) {
        double dx = entity.posX - player.posX;
        double dy = entity.boundingBox.minY - player.boundingBox.minY;
        double dz = entity.posZ - player.posZ;
        return dx * dx + dy * dy + dz * dz;
    }

    /** An entity of an unloaded chunk is saved and gone, but not marked as dead. */
    private static boolean inWorld(Entity entity) {
        return !entity.isDead && entity.worldObj.getEntityByID(entity.getEntityId()) == entity;
    }

    private static boolean loaded(World world, double x, double y, double z) {
        int blockY = Math.max(0, Math.min(255, MathHelper.floor_double(y)));
        return world.blockExists(MathHelper.floor_double(x), blockY, MathHelper.floor_double(z));
    }

    /**
     * @return the upper edge of what is in the way there, or minus infinity when the place is free. Even a hair's
     *         breadth counts: whatever is let go inside the ground falls through it.
     */
    private static double obstacle(Entity entity, double x, double y, double z) {
        AxisAlignedBB box = entity.boundingBox
            .getOffsetBoundingBox(x - entity.posX, y - entity.boundingBox.minY, z - entity.posZ);
        double top = Double.NEGATIVE_INFINITY;
        for (Object each : entity.worldObj.getCollidingBoundingBoxes(entity, box)) {
            top = Math.max(top, ((AxisAlignedBB) each).maxY);
        }
        return top;
    }

    private static void throwHeld(EntityPlayer player) {
        Held held = HELD.get(player.getUniqueID());
        double speed = held.entity instanceof LiftedBlockEntity ? 1.2D : 1.5D;
        Vec3 look = player.getLookVec();
        boolean upright = look.yCoord > Gadgets.GAUNTLET_UPRIGHT;
        release(
            player,
            upright ? 0.0D : look.xCoord * speed,
            upright ? speed : look.yCoord * speed,
            upright ? 0.0D : look.zCoord * speed);
        ItemStack glove = player.getCurrentEquippedItem();
        if (glove != null) {
            Gadgets.cool(player, glove.getItem(), Gadgets.CD_THROW);
        }
        ServerSounds.playAt(
            player.worldObj,
            player.posX,
            player.boundingBox.minY,
            player.posZ,
            SccSoundEvents.VANILLA_DRAGON_WINGS,
            0.4F,
            1.6F);
    }

    static void release(EntityPlayer player, double motionX, double motionY, double motionZ) {
        Held held = HELD.remove(player.getUniqueID());
        if (held == null) {
            return;
        }
        Entity entity = held.entity;
        if (entity instanceof LiftedBlockEntity) {
            ((LiftedBlockEntity) entity).setHolder(null);
        }
        entity.motionX = motionX;
        entity.motionY = motionY;
        entity.motionZ = motionZ;
        entity.isAirBorne = true;
        entity.velocityChanged = true;
        if (entity instanceof EntityItem) {
            ((EntityItem) entity).delayBeforeCanPickup = 20;
        }
    }

    static void forget(EntityPlayer player) {
        CLICKS.remove(player.getUniqueID());
        release(player, 0.0D, 0.0D, 0.0D);
    }

    /** The server stops: let everything go, so that it is saved as an ordinary entity. */
    static void clear() {
        for (Held held : new ArrayList<Held>(HELD.values())) {
            release(held.player, 0.0D, 0.0D, 0.0D);
        }
        CLICKS.clear();
    }

    static boolean pull(EntityPlayer player, ItemStack glove) {
        World world = player.worldObj;
        double x = player.posX;
        double y = player.boundingBox.minY + 0.5D;
        double z = player.posZ;
        List<EntityItem> items = new ArrayList<EntityItem>();
        List<EntityXPOrb> orbs = new ArrayList<EntityXPOrb>();
        double radius = Gadgets.PULL_RADIUS;
        for (Object each : world
            .getEntitiesWithinAABBExcludingEntity(player, player.boundingBox.expand(radius, radius, radius))) {
            Entity entity = (Entity) each;
            if (entity.isDead || distanceSq(player, entity) > radius * radius) {
                continue;
            }
            if (entity instanceof EntityXPOrb) {
                if (GravityProtection.mayPlaceAt(player, world, entity.posX, entity.boundingBox.minY, entity.posZ)) {
                    orbs.add((EntityXPOrb) entity);
                }
            } else if (entity instanceof EntityItem && !fixed(entity)
                && !heldByAnyone(entity)
                && GravityProtection.mayPlaceAt(player, world, entity.posX, entity.boundingBox.minY, entity.posZ)) {
                    items.add((EntityItem) entity);
                }
        }
        if (items.isEmpty() && orbs.isEmpty()) {
            GravityNotices.send(player, EnumChatFormatting.GRAY, "scc.gauntlet.nothing");
            return false;
        }
        if (!Gadgets.pay(player, glove, Gadgets.FE_PULL)) {
            GravityNotices.refuse(player, "scc.gadget.nofe");
            return false;
        }
        for (EntityItem item : items) {
            trail(world, item.posX, item.boundingBox.minY, item.posZ, x, y, z);
            move(item, x, y, z);
            item.delayBeforeCanPickup = 0;
        }
        for (EntityXPOrb orb : orbs) {
            move(orb, x, y, z);
        }
        Gadgets.cool(player, glove.getItem(), Gadgets.CD_PULL);
        ServerSounds.playAt(world, x, player.boundingBox.minY, z, SccSoundEvents.VANILLA_ENDERMAN_PORTAL, 0.4F, 1.8F);
        return true;
    }

    /** Other mods mark items on their conveyors that nobody may pull away. */
    static boolean fixed(Entity entity) {
        return entity.getEntityData()
            .hasKey("PreventRemoteMovement");
    }

    private static void move(Entity entity, double x, double y, double z) {
        entity.setPosition(x, y + entity.yOffset - entity.ySize, z);
        entity.motionX = 0.0D;
        entity.motionY = 0.0D;
        entity.motionZ = 0.0D;
        entity.isAirBorne = true;
    }

    private static void trail(World world, double x1, double y1, double z1, double x2, double y2, double z2) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double dz = z2 - z1;
        int steps = (int) Math.min(12.0D, Math.max(2.0D, Math.sqrt(dx * dx + dy * dy + dz * dz) * 1.5D));
        for (int i = 0; i <= steps; i++) {
            double part = (double) i / steps;
            Sparks.burst(
                world,
                SparkKind.REVERSE_PORTAL,
                x1 + dx * part,
                y1 + dy * part + 0.2D,
                z1 + dz * part,
                1,
                0.0D,
                0.0D,
                0.0D,
                0.0D);
        }
    }
}
