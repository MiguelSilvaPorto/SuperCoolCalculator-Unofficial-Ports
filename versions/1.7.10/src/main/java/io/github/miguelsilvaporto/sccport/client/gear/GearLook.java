/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Drill spin and whir loop adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/gear/GearLook.java (spinFrame, whirs, DrillLoop).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.AttackEntityEvent;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.client.sparks.SparkClient;
import io.github.miguelsilvaporto.sccport.gear.StellarBladeItem;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.itemmodel.DrillSpinState;
import io.github.miguelsilvaporto.sccport.sound.LoopRules;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.github.miguelsilvaporto.sccport.sound.client.LoopSound;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalClientConfig;

/**
 * Client state of the Stellar Drill: the turning head, heat and the positional drill_whir loop.
 * One loop per holding player entity; every client hears nearby players' drills. The loop stops
 * at once when the drill is put away, the player dies or leaves, or the sound setting is off.
 */
@SideOnly(Side.CLIENT)
public final class GearLook {

    private static final Map<Integer, DrillSpinState> SPINS = new HashMap<Integer, DrillSpinState>();
    private static final Map<Integer, DrillLoop> WHIRS = new HashMap<Integer, DrillLoop>();

    private GearLook() {}

    /** Value of the original scc:spin item property (frame / 8.0F). */
    public static float spinValue(ItemStack stack, EntityLivingBase entity) {
        if (stack == null || entity == null
            || entity.getHeldItem() != stack
            || !(stack.getItem() instanceof StellarDrillItem)) {
            return 0.0F;
        }
        DrillSpinState state = SPINS.get(Integer.valueOf(entity.getEntityId()));
        if (state == null) {
            state = new DrillSpinState();
            SPINS.put(Integer.valueOf(entity.getEntityId()), state);
        }
        boolean active = activeUse(entity, Minecraft.getMinecraft());
        return state.property(System.currentTimeMillis(), active);
    }

    private static boolean activeUse(EntityLivingBase entity, Minecraft mc) {
        if (entity == null || mc == null) {
            return false;
        }
        boolean local = entity == mc.thePlayer;
        boolean use = local ? mc.currentScreen == null && isPlayerMining(mc) : entity.isSwingInProgress;
        boolean holding = holdingDrill(entity);
        return LoopRules.drillSpinning(holding, use);
    }

    private static boolean isPlayerMining(Minecraft mc) {
        if (mc == null || mc.thePlayer == null || mc.objectMouseOver == null || mc.currentScreen != null) {
            return false;
        }
        if (mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return false;
        }
        try {
            return mc.gameSettings != null && mc.gameSettings.keyBindAttack.getIsKeyPressed();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean holdingDrill(EntityLivingBase entity) {
        if (entity == null || entity.isDead) {
            return false;
        }
        ItemStack held = entity.getHeldItem();
        return held != null && held.getItem() instanceof StellarDrillItem;
    }

    private static boolean settingsOn() {
        try {
            TerminalPreferences preferences = TerminalClientConfig.get();
            return LoopRules.drillWhirSetting(preferences.isSounds(), preferences.isMuted("drill_whir"));
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void tickClient(Minecraft mc) {
        if (mc == null) {
            stopAll();
            return;
        }
        World world = mc.theWorld;
        EntityPlayer local = mc.thePlayer;
        if (world == null || local == null) {
            stopAll();
            return;
        }
        boolean settings = settingsOn();
        if (!settings) {
            haltAll();
        }
        removeFinished();
        long now = System.currentTimeMillis();
        List<?> players = world.playerEntities;
        List<EntityLivingBase> holders = new ArrayList<EntityLivingBase>();
        for (int i = 0; i < players.size(); i++) {
            Object value = players.get(i);
            if (!(value instanceof EntityPlayer)) {
                continue;
            }
            EntityPlayer player = (EntityPlayer) value;
            int id = player.getEntityId();
            if (!holdingDrill(player)) {
                DrillLoop removed = WHIRS.remove(Integer.valueOf(id));
                if (removed != null) {
                    removed.halt();
                }
                SPINS.remove(Integer.valueOf(id));
                continue;
            }
            DrillSpinState state = SPINS.get(Integer.valueOf(id));
            if (state == null) {
                state = new DrillSpinState();
                SPINS.put(Integer.valueOf(id), state);
            }
            state.update(now, activeUse(player, mc));
            holders.add(player);
        }
        pruneEntities(world);
        if (!mc.isGamePaused()) {
            tickBladeSparks(mc, world);
            tickDrillSparks(mc, world, local);
        }
        if (!settings) {
            return;
        }
        for (EntityLivingBase holder : holders) {
            int id = holder.getEntityId();
            DrillSpinState state = SPINS.get(Integer.valueOf(id));
            DrillLoop loop = WHIRS.get(Integer.valueOf(id));
            if (loop != null && loop.isDonePlaying()) {
                WHIRS.remove(Integer.valueOf(id));
                loop = null;
            }
            if (state == null || loop != null) {
                continue;
            }
            double distanceSq = holder.getDistanceSqToEntity(local);
            if (!LoopRules.drillLoopStartable(true, holdingDrill(holder), state.speed, false, distanceSq)) {
                continue;
            }
            DrillLoop created = new DrillLoop(id, holder);
            WHIRS.put(Integer.valueOf(id), created);
            mc.getSoundHandler()
                .playSound(created);
        }
    }

    /** Original GearLook.tick blade sparks: every nearby player holding a powered blade. */
    private static void tickBladeSparks(Minecraft mc, World world) {
        if (mc.renderViewEntity == null) {
            return;
        }
        double camX = mc.renderViewEntity.posX;
        double camY = mc.renderViewEntity.posY + mc.renderViewEntity.getEyeHeight();
        double camZ = mc.renderViewEntity.posZ;
        List<?> players = world.playerEntities;
        for (int i = 0; i < players.size(); i++) {
            Object value = players.get(i);
            if (!(value instanceof EntityPlayer)) {
                continue;
            }
            EntityPlayer player = (EntityPlayer) value;
            ItemStack held = player.getCurrentEquippedItem();
            boolean blade = held != null && held.getItem() instanceof StellarBladeItem;
            int key = GearLookMath.heldBladeKey(
                blade,
                player.inventory == null ? 0 : player.inventory.currentItem,
                blade ? StellarGear.tier(held) : 0);
            if (key < 0) {
                continue;
            }
            double dx = player.posX - camX;
            double dy = player.boundingBox.minY - camY;
            double dz = player.posZ - camZ;
            if (dx * dx + dy * dy + dz * dz > GearLookMath.BLADE_SPARK_RANGE_SQ || player.isInvisible()) {
                continue;
            }
            if (world.rand.nextInt(GearLookMath.BLADE_SPARK_CHANCE) != 0) {
                continue;
            }
            double[] point = alongBlade(mc, player, 0.25D + world.rand.nextDouble() * 0.75D);
            double vx = (world.rand.nextDouble() - 0.5D) * 0.02D;
            double vy = 0.01D + world.rand.nextDouble() * 0.02D;
            double vz = (world.rand.nextDouble() - 0.5D) * 0.02D;
            int tier = key % 8;
            if (GearLookMath.bladeSparkIsElectric(tier, world.rand.nextInt(3))) {
                SparkClient
                    .spawn(world, SparkKind.ELECTRIC_SPARK, point[0], point[1], point[2], vx, vy, vz, 0xFFFFFF, 1.0F);
            } else {
                int rgb = GearLookMath.bladeColor(tier, world.rand.nextBoolean());
                float size = GearLookMath.bladeSparkDustSize(world.rand.nextFloat());
                SparkClient.dust(world, point[0], point[1], point[2], vx, vy, vz, rgb, size);
            }
        }
    }

    /** Original GearLook.drillSparks: crumbs and tier-coloured sparks where the drill bites. */
    private static void tickDrillSparks(Minecraft mc, World world, EntityPlayer local) {
        if (mc.objectMouseOver == null || mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK
            || !isPlayerMining(mc)) {
            return;
        }
        ItemStack held = local.getCurrentEquippedItem();
        if (held == null || !(held.getItem() instanceof StellarDrillItem)) {
            return;
        }
        MovingObjectPosition hit = mc.objectMouseOver;
        int x = hit.blockX;
        int y = hit.blockY;
        int z = hit.blockZ;
        if (!world.blockExists(x, y, z)) {
            return;
        }
        Block block = world.getBlock(x, y, z);
        if (block == null || block.getMaterial() == Material.air) {
            return;
        }
        int tier = StellarGear.tier(held);
        double[] normal = new double[3];
        GearLookMath.sideNormal(hit.sideHit, normal);
        if (hit.hitVec == null) {
            return;
        }
        double hitX = hit.hitVec.xCoord;
        double hitY = hit.hitVec.yCoord;
        double hitZ = hit.hitVec.zCoord;
        if (world.rand.nextBoolean()) {
            double[] velocity = new double[3];
            GearLookMath.crumbVelocity(
                normal[0],
                normal[1],
                normal[2],
                world.rand.nextDouble(),
                world.rand.nextDouble(),
                world.rand.nextDouble(),
                velocity);
            SparkClient.blockCrack(
                world,
                block,
                world.getBlockMetadata(x, y, z),
                hit.sideHit,
                hitX + normal[0] * 0.1D,
                hitY + normal[1] * 0.1D,
                hitZ + normal[2] * 0.1D,
                velocity[0],
                velocity[1],
                velocity[2],
                x,
                y,
                z);
        }
        for (int i = 0; i < 2; i++) {
            double[] velocity = new double[3];
            GearLookMath.biteVelocity(
                normal[0],
                normal[1],
                normal[2],
                world.rand.nextDouble(),
                world.rand.nextDouble(),
                world.rand.nextDouble(),
                velocity);
            double px = hitX + normal[0] * 0.05D;
            double py = hitY + normal[1] * 0.05D;
            double pz = hitZ + normal[2] * 0.05D;
            if (tier == 0) {
                SparkClient
                    .spawn(world, SparkKind.CRIT, px, py, pz, velocity[0], velocity[1], velocity[2], 0xFFFFFF, 1.0F);
            } else if (world.rand.nextInt(3) == 0) {
                SparkClient.spawn(
                    world,
                    SparkKind.ELECTRIC_SPARK,
                    px,
                    py,
                    pz,
                    velocity[0],
                    velocity[1],
                    velocity[2],
                    0xFFFFFF,
                    1.0F);
            } else {
                int rgb = GearLookMath.bladeColor(tier, world.rand.nextBoolean());
                SparkClient
                    .dust(world, px, py, pz, velocity[0], velocity[1], velocity[2], rgb, GearLookMath.DRILL_DUST_SIZE);
            }
        }
    }

    private static double[] alongBlade(Minecraft mc, EntityPlayer player, double t) {
        double[] out = new double[3];
        if (player == mc.thePlayer && mc.gameSettings != null && mc.gameSettings.thirdPersonView == 0) {
            Vec3 look = player.getLookVec();
            double[] view = { look.xCoord, look.yCoord, look.zCoord };
            double[] up = new double[3];
            GearLookMath.cameraUp(player.rotationYaw, player.rotationPitch, up);
            double[] cross = new double[3];
            GearLookMath.crossNormalized(view, up, cross);
            double[] eye = { player.posX, ClientEyes.y(player), player.posZ };
            GearLookMath.alongBladeFirstPerson(view, up, cross, eye, t, out);
        } else {
            GearLookMath.alongBladeThirdPerson(
                player.posX,
                player.boundingBox.minY,
                player.posZ,
                player.renderYawOffset,
                player.isSneaking(),
                t,
                out);
        }
        return out;
    }

    /** Original GearLook.onAttack: an arc of blade dust and electric sparks toward the target. */
    public static void onAttack(AttackEntityEvent event) {
        if (event == null || event.entityPlayer == null || event.target == null) {
            return;
        }
        EntityPlayer player = event.entityPlayer;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.theWorld == null || player != mc.thePlayer || !player.worldObj.isRemote) {
            return;
        }
        ItemStack held = player.getCurrentEquippedItem();
        boolean blade = held != null && held.getItem() instanceof StellarBladeItem;
        int key = GearLookMath.heldBladeKey(
            blade,
            player.inventory == null ? 0 : player.inventory.currentItem,
            blade ? StellarGear.tier(held) : 0);
        if (key < 0) {
            return;
        }
        double[] from = alongBlade(mc, player, 0.9D);
        AxisAlignedBB box = event.target.boundingBox;
        double[] to = { (box.minX + box.maxX) * 0.5D, (box.minY + box.maxY) * 0.5D, (box.minZ + box.maxZ) * 0.5D };
        World world = player.worldObj;
        int tier = key % 8;
        for (int i = 0; i <= GearLookMath.ATTACK_STEPS; i++) {
            double t = (double) i / (double) GearLookMath.ATTACK_STEPS;
            double[] point = new double[3];
            GearLookMath.attackPoint(from, to, t, point);
            double jitter = GearLookMath.attackJitter(t);
            point[0] += (world.rand.nextDouble() - 0.5D) * jitter;
            point[1] += (world.rand.nextDouble() - 0.5D) * jitter;
            point[2] += (world.rand.nextDouble() - 0.5D) * jitter;
            if (i % 3 == 0) {
                SparkClient.spawn(
                    world,
                    SparkKind.ELECTRIC_SPARK,
                    point[0],
                    point[1],
                    point[2],
                    0.0D,
                    0.0D,
                    0.0D,
                    0xFFFFFF,
                    1.0F);
            } else {
                SparkClient.dust(
                    world,
                    point[0],
                    point[1],
                    point[2],
                    0.0D,
                    0.0D,
                    0.0D,
                    GearLookMath.bladeColor(tier, true),
                    GearLookMath.ATTACK_DUST_SIZE);
            }
        }
    }

    private static void removeFinished() {
        Iterator<Map.Entry<Integer, DrillLoop>> iterator = WHIRS.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, DrillLoop> entry = iterator.next();
            if (entry.getValue()
                .isDonePlaying()) {
                iterator.remove();
            }
        }
    }

    private static void pruneEntities(World world) {
        Iterator<Map.Entry<Integer, DrillSpinState>> iterator = SPINS.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, DrillSpinState> entry = iterator.next();
            Entity entity = world.getEntityByID(
                entry.getKey()
                    .intValue());
            if (entity == null || entity.isDead) {
                DrillLoop loop = WHIRS.remove(entry.getKey());
                if (loop != null) {
                    loop.halt();
                }
                iterator.remove();
            }
        }
    }

    private static void haltAll() {
        for (DrillLoop loop : WHIRS.values()) {
            loop.halt();
        }
        WHIRS.clear();
    }

    /** Stops every drill loop (world left or client shutdown). */
    public static void stopAll() {
        haltAll();
        SPINS.clear();
    }

    public static void reset() {
        stopAll();
    }

    private static final class DrillLoop extends LoopSound {

        private final int entityId;
        private final EntityLivingBase entity;

        DrillLoop(int entityId, EntityLivingBase entity) {
            super(new ResourceLocation(SccPort.MODID, "drill_whir"));
            this.entityId = entityId;
            this.entity = entity;
            moveTo((float) entity.posX, (float) (entity.posY + 1.0D), (float) entity.posZ);
            tune(SoundCues.DRILL_WHIR_START.volume, SoundCues.DRILL_WHIR_START.pitch);
        }

        @Override
        protected void tick() {
            DrillSpinState state = SPINS.get(Integer.valueOf(entityId));
            boolean alive = !entity.isDead && entity.worldObj != null;
            float speed = state == null ? 0.0F : state.speed;
            if (!LoopRules.drillLoopContinues(settingsOn(), holdingDrill(entity), speed, alive)) {
                halt();
                return;
            }
            moveTo((float) entity.posX, (float) (entity.posY + 1.0D), (float) entity.posZ);
            tune(LoopRules.drillVolume(speed), LoopRules.drillPitch(speed, state.heat));
        }
    }
}
