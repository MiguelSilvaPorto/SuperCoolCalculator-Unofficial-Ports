/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Every satellite effect, energy use, sync and buff of the Orbit Formation,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/OrbitTicker.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;

import cpw.mods.fml.common.eventhandler.Event;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.gear.BladeAbilities;
import io.github.miguelsilvaporto.sccport.gear.ExoEvents;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.GearLink;
import io.github.miguelsilvaporto.sccport.gear.GearNetworkDrops;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Server-side rules and effects of the Orbit Formation. */
public final class OrbitTicker {

    public static final int FE_COLLECT = 2;
    public static final int FE_COLLECT_NET = 20;
    public static final int FE_SHOT = 150;
    public static final int FE_HEAL = 400;
    public static final int FE_CLEANSE = 1000;
    public static final int CLEANSE_TICKS = 600;
    public static final int FE_LIGHT = 10;
    public static final int FE_GLOW = 5;
    public static final int FE_SHIELD_BLOCK = 300;
    public static final int FE_ABSORB = 150;
    public static final int FE_REPAIR = 40;
    public static final int FE_COMET = 20;
    public static final int FE_MAGIC = 60;
    public static final String TAG_ABSORB = "SccOrbitAbsorb";

    private static final UUID SPEED_ID = UUID.fromString("b14c5a2e-2f0d-4c47-9b1f-6a6f5f0c1d01");
    private static final Map<UUID, Integer> SENT = new HashMap<UUID, Integer>();
    private static final Set<UUID> LIGHTING = new HashSet<UUID>();
    private static final Map<UUID, State> STATE = new HashMap<UUID, State>();
    private static final Map<UUID, Float> STEP_BASE = new HashMap<UUID, Float>();

    private OrbitTicker() {}

    public static final class State {

        public float shield;
        public boolean shieldCombo;
        public long shieldReady;
        public float magic;
        public float light;
        public boolean shootCombo;
        public long lastCleanse = -4611686018427387904L;
        public float absorbCap;
    }

    public static synchronized void clear() {
        SENT.clear();
        LIGHTING.clear();
        STATE.clear();
        STEP_BASE.clear();
    }

    public static synchronized Map<UUID, State> states() {
        return STATE;
    }

    public static ItemStack anyFormation(EntityPlayer player) {
        if (player == null || player.inventory == null) {
            return null;
        }
        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack != null && stack.getItem() instanceof OrbitFormationItem) {
                return stack;
            }
        }
        return findBaubles(player, false);
    }

    public static ItemStack formation(EntityPlayer player) {
        if (player == null || player.inventory == null) {
            return null;
        }
        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack != null && stack.getItem() instanceof OrbitFormationItem && OrbitFormationItem.on(stack)) {
                return stack;
            }
        }
        return findBaubles(player, true);
    }

    private static ItemStack findBaubles(EntityPlayer player, boolean onlyOn) {
        try {
            Class<?> api = Class.forName("baubles.api.BaublesApi");
            Object inventory = api.getMethod("getBaubles", EntityPlayer.class)
                .invoke(null, player);
            if (inventory instanceof IInventory) {
                IInventory baubles = (IInventory) inventory;
                for (int i = 0; i < baubles.getSizeInventory(); i++) {
                    ItemStack stack = baubles.getStackInSlot(i);
                    if (stack != null && stack.getItem() instanceof OrbitFormationItem
                        && (!onlyOn || OrbitFormationItem.on(stack))) {
                        return stack;
                    }
                }
            }
        } catch (Throwable ignored) {
            // Baubles is optional; without it the inventory alone is searched.
        }
        return null;
    }

    public static void toggleCarried(EntityPlayer player) {
        ItemStack stack = anyFormation(player);
        if (stack == null) {
            OrbitText.message(player, net.minecraft.util.EnumChatFormatting.GRAY, "scc.orbit.none");
        } else {
            OrbitFormationItem.flip(player, stack);
        }
    }

    public static Vec3 offset(int index, int count, float time) {
        double[] position = OrbitPose.classic(index, count, time);
        return Vec3.createVectorHelper(position[0], position[1], position[2]);
    }

    /** Called once per server player tick. */
    public static void tickPlayer(EntityPlayerMP player) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        UUID id = player.getUniqueID();
        ItemStack formation = player.isEntityAlive() ? formation(player) : null;
        List<Integer> ring = formation == null ? OrbitFormationItem.emptyRing() : OrbitFormationItem.ring(formation);
        int packed = formation == null ? 0 : OrbitSync.pack(ring);
        Integer sent = SENT.get(id);
        if (sent == null || sent.intValue() != packed) {
            SENT.put(id, Integer.valueOf(packed));
            OrbitNetwork.sendSyncToWorld(player.worldObj, player.getEntityId(), packed);
        }
        if (packed == 0) {
            LIGHTING.remove(id);
            State removed = STATE.remove(id);
            if (removed != null) {
                clearBuffs(player);
            }
            return;
        }
        State state = STATE.get(id);
        if (state == null) {
            state = new State();
            STATE.put(id, state);
            if (absorb(player) > 0.0F) {
                sendWard(player, state);
            }
        }
        float[] power = OrbitRole.power(ring);
        int tick = player.ticksExisted;

        if (power[OrbitRole.COLLECT.ordinal()] > 0.0F && tick % 5 == 0) {
            collect(player, formation, power[OrbitRole.COLLECT.ordinal()]);
        }

        float shoot = power[OrbitRole.SHOOT.ordinal()];
        state.shootCombo = OrbitRole.combo(ring, OrbitRole.SHOOT, OrbitRole.LIGHT);
        if (shoot > 0.0F && tick % OrbitRole.shootInterval(shoot) == 0) {
            shoot(player, formation, ring, shoot, state.shootCombo);
        }

        float heal = power[OrbitRole.HEAL.ordinal()];
        if (heal > 0.0F && tick % OrbitRole.healInterval(heal) == 0
            && player.getHealth() < player.getMaxHealth()
            && pay(player, formation, FE_HEAL)) {
            player.heal(1.0F);
            player.worldObj.spawnParticle("heart", player.posX, player.posY + 2.1D, player.posZ, 0.2D, 0.1D, 0.2D);
        }
        if (OrbitRole.healCleanses(heal) && tick % 20 == 0) {
            cleanse(player, formation, state);
        }

        float light = power[OrbitRole.LIGHT.ordinal()];
        if (light > 0.0F) {
            light(player, formation, light);
        } else {
            LIGHTING.remove(id);
        }
        state.light = LIGHTING.contains(id) ? light : 0.0F;
        state.shield = power[OrbitRole.SHIELD.ordinal()];
        state.shieldCombo = OrbitRole.combo(ring, OrbitRole.HEAL, OrbitRole.SHIELD);
        float magic = power[OrbitRole.MAGIC.ordinal()];
        state.magic = magic > 0.0F && canPay(player, formation, FE_MAGIC) ? magic : 0.0F;
        float repair = power[OrbitRole.REPAIR.ordinal()];
        if (repair > 0.0F && tick % OrbitRole.repairInterval(repair) == 0) {
            repair(player, formation);
        }

        if (tick % 20 == 0) {
            absorption(player, formation, state, heal, state.shield);
            comet(player, formation, power[OrbitRole.COMET.ordinal()]);
        } else if (state.absorbCap > 0.0F && tick % (state.shieldCombo ? 12 : 20) == 10) {
            refill(player, formation, state);
        }
    }

    // ------------------------------------------------------------------ energy

    public static boolean pay(EntityPlayer player, ItemStack formation, int cost) {
        if (player != null && player.capabilities != null && player.capabilities.isCreativeMode) {
            return true;
        }
        if (cost <= 0) {
            return true;
        }
        if (formation != null && StellarGear.use(formation, cost, player)) {
            return true;
        }
        ItemStack chest = ExoEvents.worn(player, GearEffect.Kind.EXO_CHEST);
        return chest != null && StellarGear.use(chest, cost, player);
    }

    public static boolean canPay(EntityPlayer player, ItemStack formation, int cost) {
        if (player != null && player.capabilities != null && player.capabilities.isCreativeMode) {
            return true;
        }
        if (cost <= 0) {
            return true;
        }
        if (formation != null && StellarGear.hasEnergy(formation, cost)) {
            return true;
        }
        ItemStack chest = ExoEvents.worn(player, GearEffect.Kind.EXO_CHEST);
        return chest != null && StellarGear.hasEnergy(chest, cost);
    }

    // ------------------------------------------------------------------ collector

    private static void collect(EntityPlayerMP player, ItemStack formation, float power) {
        double radius = OrbitRole.collectRadius(power);
        World world = player.worldObj;
        double cx = player.posX;
        double cy = player.posY + 0.6D;
        double cz = player.posZ;
        int moved = 0;
        NetworkView view = null;
        boolean linkedChecked = false;
        boolean inserted = false;
        String playerName = player.getCommandSenderName();
        List<EntityItem> items = world
            .getEntitiesWithinAABB(EntityItem.class, player.boundingBox.expand(radius, radius, radius));
        for (EntityItem item : items) {
            if (item == null || item.isDead || !item.isEntityAlive()) {
                continue;
            }
            NBTTagCompound data = item.getEntityData();
            if (data != null && data.hasKey("PreventRemoteMovement")) {
                continue;
            }
            if (item.getDistanceSq(cx, cy, cz) > radius * radius) {
                continue;
            }
            if (playerName.equals(item.func_145800_j()) && item.age < 100) {
                continue;
            }
            if (!linkedChecked) {
                linkedChecked = true;
                if (GearLink.link(formation) != null) {
                    view = OrbitLink.view(player, formation);
                }
            }
            if (view != null && item.delayBeforeCanPickup <= 0 && canPay(player, formation, FE_COLLECT_NET)) {
                ItemStack lying = item.getEntityItem();
                if (lying != null && lying.stackSize > 0) {
                    List<ItemStack> one = new ArrayList<ItemStack>(1);
                    one.add(lying.copy());
                    int taken = GearNetworkDrops.insertInto(view, one);
                    if (taken > 0) {
                        pay(player, formation, FE_COLLECT_NET);
                        inserted = true;
                        Sparks.burst(
                            world,
                            SparkKind.ELECTRIC_SPARK,
                            item.posX,
                            item.posY + 0.2D,
                            item.posZ,
                            3,
                            0.1D,
                            0.1D,
                            0.1D,
                            0.05D);
                    }
                    if (one.isEmpty()) {
                        item.setDead();
                        continue;
                    }
                    if (taken > 0) {
                        item.setEntityItemStack(one.get(0));
                    }
                }
            }
            if (!pay(player, formation, FE_COLLECT)) {
                return;
            }
            pull(item, cx, cy, cz);
            moved++;
        }
        List<EntityXPOrb> orbs = world
            .getEntitiesWithinAABB(EntityXPOrb.class, player.boundingBox.expand(radius, radius, radius));
        for (EntityXPOrb orb : orbs) {
            if (orb == null || orb.isDead || !orb.isEntityAlive()) {
                continue;
            }
            if (orb.getDistanceSq(cx, cy, cz) > radius * radius) {
                continue;
            }
            if (!pay(player, formation, FE_COLLECT)) {
                return;
            }
            pull(orb, cx, cy, cz);
            moved++;
        }
        if ((moved > 0 || inserted) && player.ticksExisted % 20 == 0) {
            Sparks
                .burst(world, SparkKind.GLOW, player.posX, player.posY + 1.3D, player.posZ, 2, 0.6D, 0.2D, 0.6D, 0.0D);
        }
    }

    private static void pull(Entity entity, double x, double y, double z) {
        double dx = x - entity.posX;
        double dy = y - entity.posY;
        double dz = z - entity.posZ;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance < 0.8D || distance <= 1.0E-6D) {
            return;
        }
        double speed = Math.min(0.7D, 0.2D + distance * 0.06D);
        entity.motionX = dx / distance * speed;
        entity.motionY = dy / distance * speed;
        entity.motionZ = dz / distance * speed;
        entity.isAirBorne = true;
        entity.velocityChanged = true;
    }

    // ------------------------------------------------------------------ gunner

    private static void shoot(EntityPlayerMP player, ItemStack formation, List<Integer> ring, float power,
        boolean combo) {
        World world = player.worldObj;
        double range = OrbitRole.shootRange(power);
        EntityLivingBase target = null;
        double best = range * range;
        List<EntityLivingBase> living = world
            .getEntitiesWithinAABB(EntityLivingBase.class, player.boundingBox.expand(range, range, range));
        for (EntityLivingBase candidate : living) {
            if (candidate == null || !BladeAbilities.isFoe(player, candidate)) {
                continue;
            }
            double distance = candidate.getDistanceSqToEntity(player);
            if (distance < best && player.canEntityBeSeen(candidate)) {
                best = distance;
                target = candidate;
            }
        }
        if (target == null || !pay(player, formation, FE_SHOT)) {
            return;
        }
        int index = ring.indexOf(Integer.valueOf(OrbitRole.SHOOT.ordinal()));
        Vec3 offset = offset(Math.max(0, index), ring.size(), player.ticksExisted);
        Vec3 start = Vec3
            .createVectorHelper(player.posX + offset.xCoord, player.posY + offset.yCoord, player.posZ + offset.zCoord);
        Vec3 end = Vec3
            .createVectorHelper(target.posX, target.posY + target.getEyeHeight() - target.height * 0.25D, target.posZ);
        StarBoltEntity bolt = new StarBoltEntity(world, player, start, end, OrbitRole.shootTargets(power), combo);
        if (!world.spawnEntityInWorld(bolt)) {
            return;
        }
        ServerSounds.playAt(world, start.xCoord, start.yCoord, start.zCoord, SccSoundEvents.AMETHYST_CHIME, 0.6F, 1.8F);
    }

    // ------------------------------------------------------------------ healer

    private static void cleanse(EntityPlayerMP player, ItemStack formation, State state) {
        long now = player.worldObj.getTotalWorldTime();
        if (now - state.lastCleanse < CLEANSE_TICKS) {
            return;
        }
        PotionEffect harmful = null;
        for (Object each : player.getActivePotionEffects()) {
            PotionEffect effect = (PotionEffect) each;
            if (effect == null || effect.getPotionID() < 0 || effect.getPotionID() >= Potion.potionTypes.length) {
                continue;
            }
            Potion potion = Potion.potionTypes[effect.getPotionID()];
            if (potion != null && potion.isBadEffect()) {
                harmful = effect;
                break;
            }
        }
        if (harmful == null || !pay(player, formation, FE_CLEANSE)) {
            return;
        }
        player.removePotionEffect(harmful.getPotionID());
        state.lastCleanse = now;
        Sparks.burst(
            player.worldObj,
            SparkKind.GLOW,
            player.posX,
            player.posY + 1.0D,
            player.posZ,
            8,
            0.4D,
            0.5D,
            0.4D,
            0.0D);
        ServerSounds.playAt(
            player.worldObj,
            player.posX,
            player.posY,
            player.posZ,
            SccSoundEvents.AMETHYST_RESONATE,
            0.5F,
            1.5F);
    }

    private static void absorption(EntityPlayerMP player, ItemStack formation, State state, float heal, float shield) {
        float cap = (OrbitRole.healAbsorbs(heal) ? 4.0F : 0.0F) + (OrbitRole.shieldAbsorbs(shield) ? 4.0F : 0.0F);
        if (cap != state.absorbCap) {
            state.absorbCap = cap;
            if (absorb(player) > cap) {
                setAbsorb(player, cap);
            }
            sendWard(player, state);
        }
        if (cap > 0.0F) {
            refill(player, formation, state);
        }
    }

    private static void refill(EntityPlayerMP player, ItemStack formation, State state) {
        float current = absorb(player);
        if (current < state.absorbCap && pay(player, formation, FE_ABSORB)) {
            setAbsorb(player, Math.min(state.absorbCap, current + 1.0F));
            sendWard(player, state);
        }
    }

    public static float absorb(EntityPlayer player) {
        if (player == null) {
            return 0.0F;
        }
        NBTTagCompound data = player.getEntityData();
        return data == null ? 0.0F : Math.max(0.0F, data.getFloat(TAG_ABSORB));
    }

    private static void setAbsorb(EntityPlayer player, float value) {
        if (player == null) {
            return;
        }
        NBTTagCompound data = player.getEntityData();
        if (data != null) {
            data.setFloat(TAG_ABSORB, Math.max(0.0F, value));
        }
    }

    private static void sendWard(EntityPlayerMP player, State state) {
        if (player == null) {
            return;
        }
        OrbitNetwork.sendWard(player, absorb(player), state == null ? 0.0F : state.absorbCap);
    }

    // ------------------------------------------------------------------ lantern

    private static void light(EntityPlayerMP player, ItemStack formation, float power) {
        World world = player.worldObj;
        int tick = player.ticksExisted;
        if (tick % 10 == 0) {
            int level = OrbitRole.lightLevel(power);
            int x = MathHelper.floor_double(player.posX);
            int y = MathHelper.floor_double(player.posY + player.getEyeHeight());
            int z = MathHelper.floor_double(player.posZ);
            net.minecraft.block.Block block = world.getBlock(x, y, z);
            boolean isLight = block != null && (block == OrbitContent.ORBIT_LIGHT || block instanceof OrbitLightBlock);
            boolean canPlace = block != null && (block.isAir(world, x, y, z)
                && world.getSavedLightValue(net.minecraft.world.EnumSkyBlock.Block, x, y, z) < level);
            if (isLight || canPlace) {
                if (!pay(player, formation, FE_LIGHT)) {
                    LIGHTING.remove(player.getUniqueID());
                    return;
                }
                LIGHTING.add(player.getUniqueID());
                if (OrbitContent.ORBIT_LIGHT == null) {
                    // Without the registered block (headless tests) the light state still counts.
                } else if (!isLight && OrbitProtection.mayPlace(player, world, x, y, z)) {
                    world.setBlock(x, y, z, OrbitContent.ORBIT_LIGHT, level, 3);
                } else if (isLight && OrbitContent.ORBIT_LIGHT != null && world.getBlockMetadata(x, y, z) != level) {
                    world.setBlockMetadataWithNotify(x, y, z, level, 3);
                }
            } else {
                LIGHTING.add(player.getUniqueID());
            }
        }
        if (tick % 40 == 0) {
            double radius = OrbitRole.glowRadius(power);
            List<EntityLivingBase> targets = world
                .getEntitiesWithinAABB(EntityLivingBase.class, player.boundingBox.expand(radius, radius, radius));
            for (EntityLivingBase target : targets) {
                if (!(target instanceof IMob) || !target.isEntityAlive()
                    || target.getDistanceSqToEntity(player) > radius * radius) {
                    continue;
                }
                if (!pay(player, formation, FE_GLOW)) {
                    break;
                }
                OrbitGlow.mark(target, 60);
                Sparks.burst(
                    world,
                    SparkKind.GLOW,
                    target.posX,
                    target.posY + target.height * 0.5D,
                    target.posZ,
                    3,
                    0.15D,
                    0.3D,
                    0.15D,
                    0.0D);
            }
        }
    }

    public static boolean lightsHere(World world, int x, int y, int z) {
        if (world == null || LIGHTING.isEmpty() || world.playerEntities == null) {
            return false;
        }
        double cx = x + 0.5D;
        double cy = y + 0.5D;
        double cz = z + 0.5D;
        for (Object each : world.playerEntities) {
            if (!(each instanceof EntityPlayer)) {
                continue;
            }
            EntityPlayer player = (EntityPlayer) each;
            if (!LIGHTING.contains(player.getUniqueID())) {
                continue;
            }
            double ex = player.posX - cx;
            double ey = player.posY + player.getEyeHeight() - cy;
            double ez = player.posZ - cz;
            if (ex * ex + ey * ey + ez * ez <= 2.0D) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ repair

    private static void repair(EntityPlayerMP player, ItemStack formation) {
        boolean repaired = false;
        for (int i = 0; i < player.inventory.armorInventory.length; i++) {
            ItemStack stack = player.inventory.armorInventory[i];
            if (!repairable(stack, formation)) {
                continue;
            }
            if (!pay(player, formation, FE_REPAIR)) {
                if (repaired) {
                    PlayerItems.changed(player);
                }
                return;
            }
            stack.setItemDamage(stack.getItemDamage() - 1);
            repaired = true;
        }
        ItemStack held = player.inventory.getCurrentItem();
        if (repairable(held, formation)) {
            if (!pay(player, formation, FE_REPAIR)) {
                if (repaired) {
                    PlayerItems.changed(player);
                }
                return;
            }
            held.setItemDamage(held.getItemDamage() - 1);
            repaired = true;
        }
        if (repaired && player.ticksExisted % 40 < OrbitRole.repairInterval(1.0F)) {
            Sparks.burst(
                player.worldObj,
                SparkKind.WAX_ON,
                player.posX,
                player.posY + 1.0D,
                player.posZ,
                2,
                0.3D,
                0.4D,
                0.3D,
                0.0D);
        }
        if (repaired) {
            PlayerItems.changed(player);
        }
    }

    private static boolean repairable(ItemStack stack, ItemStack formation) {
        return stack != null && stack != formation
            && stack.getItem() != null
            && stack.isItemStackDamageable()
            && stack.isItemDamaged();
    }

    // ------------------------------------------------------------------ comet

    private static void comet(EntityPlayerMP player, ItemStack formation, float power) {
        boolean active = power > 0.0F && pay(player, formation, FE_COMET);
        modifier(player, active ? OrbitRole.cometSpeed(power) : 0.0D);
        setStep(player, active && power > 0.0F);
    }

    private static void modifier(EntityPlayer player, double amount) {
        IAttributeInstance instance = player.getEntityAttribute(SharedMonsterAttributes.movementSpeed);
        if (instance == null) {
            return;
        }
        AttributeModifier current = instance.getModifier(SPEED_ID);
        if (amount == 0.0D) {
            if (current != null) {
                instance.removeModifier(current);
            }
        } else if (current == null || current.getAmount() != amount || current.getOperation() != 1) {
            if (current != null) {
                instance.removeModifier(current);
            }
            instance.applyModifier(new AttributeModifier(SPEED_ID, "scc_orbit_comet_speed", amount, 1));
        }
    }

    static void setStep(EntityPlayer player, boolean active) {
        UUID id = player.getUniqueID();
        if (active) {
            if (id != null && !STEP_BASE.containsKey(id)) {
                STEP_BASE.put(id, Float.valueOf(player.stepHeight));
            }
            if (player.stepHeight < 1.0F) {
                player.stepHeight = 1.0F;
            }
        } else if (id != null) {
            Float base = STEP_BASE.remove(id);
            if (base != null) {
                player.stepHeight = base.floatValue();
            } else if (player.stepHeight == 1.0F) {
                player.stepHeight = 0.5F;
            }
        } else if (player.stepHeight == 1.0F) {
            player.stepHeight = 0.5F;
        }
    }

    private static void clearBuffs(EntityPlayer player) {
        modifier(player, 0.0D);
        setStep(player, false);
        setAbsorb(player, 0.0F);
        if (player instanceof EntityPlayerMP) {
            OrbitNetwork.sendWard((EntityPlayerMP) player, 0.0F, 0.0F);
        }
    }

    // ------------------------------------------------------------------ damage and spawn rules

    public static boolean isMagic(DamageSource source) {
        if (source == null) {
            return false;
        }
        if (source == DamageSource.magic || source == DamageSource.wither || source.isMagicDamage()) {
            return true;
        }
        String type = source.damageType;
        return type != null && (type.toLowerCase(Locale.ROOT)
            .contains("magic") || type.equals("wither")
            || type.equals("dragonAttack"));
    }

    /** Called from OrbitEvents on LivingHurtEvent. */
    public static void onHurt(LivingHurtEvent event) {
        if (event == null || event.source == null || event.entityLiving == null) {
            return;
        }
        EntityLivingBase victim = event.entityLiving;
        if (victim.worldObj == null || victim.worldObj.isRemote) {
            return;
        }
        if (victim instanceof EntityPlayerMP) {
            EntityPlayerMP player = (EntityPlayerMP) victim;
            State state = STATE.get(player.getUniqueID());
            if (state != null) {
                DamageSource source = event.source;
                boolean bypass = source == DamageSource.outOfWorld || source.canHarmInCreative();
                if (state.magic > 0.0F && isMagic(source)) {
                    ItemStack formation = formation(player);
                    if (formation != null && pay(player, formation, FE_MAGIC)) {
                        float resist = OrbitRole.magicResist(state.magic);
                        event.ammount = event.ammount * (1.0F - resist / 100.0F);
                    }
                }
                if (!bypass && event.ammount > 0.0F) {
                    float ward = absorb(player);
                    if (ward > 0.0F) {
                        float taken = Math.min(ward, event.ammount);
                        setAbsorb(player, ward - taken);
                        event.ammount = Math.max(0.0F, event.ammount - taken);
                        sendWard(player, state);
                        if (event.ammount <= 0.0F) {
                            event.setCanceled(true);
                            return;
                        }
                    }
                }
            }
        }
        Entity attackerEntity = event.source.getEntity();
        if (attackerEntity instanceof EntityPlayerMP && attackerEntity != victim) {
            EntityPlayerMP attacker = (EntityPlayerMP) attackerEntity;
            State state = STATE.get(attacker.getUniqueID());
            if (state != null && state.light > 0.0F && OrbitGlow.glowing(victim)) {
                event.ammount *= 1.15F;
            }
        }
    }

    /** Called from OrbitEvents on LivingAttackEvent: the Shield satellite catches projectiles. */
    public static void onAttack(LivingAttackEvent event) {
        if (event == null || event.source == null || !(event.entityLiving instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.entityLiving;
        if (player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        State state = STATE.get(player.getUniqueID());
        if (state == null || state.shield <= 0.0F) {
            return;
        }
        Entity projectile = projectileOf(event.source);
        if (projectile == null || projectile == player
            || !isProjectile(projectile)
            || !ExoEvents.hostileShot(player, projectile)) {
            return;
        }
        long now = player.worldObj.getTotalWorldTime();
        if (now < state.shieldReady) {
            return;
        }
        ItemStack formation = formation(player);
        if (formation == null || !pay(player, formation, FE_SHIELD_BLOCK)) {
            return;
        }
        event.setCanceled(true);
        state.shieldReady = now + OrbitRole.shieldCooldown(state.shield, state.shieldCombo);
        Sparks.burst(
            player.worldObj,
            SparkKind.ELECTRIC_SPARK,
            projectile.posX,
            projectile.posY,
            projectile.posZ,
            12,
            0.2D,
            0.2D,
            0.2D,
            0.08D);
        Sparks.burst(
            player.worldObj,
            SparkKind.END_ROD,
            projectile.posX,
            projectile.posY,
            projectile.posZ,
            4,
            0.1D,
            0.1D,
            0.1D,
            0.02D);
        ServerSounds.playAt(
            player.worldObj,
            player.posX,
            player.posY,
            player.posZ,
            SccSoundEvents.VANILLA_IRONGOLEM_HIT,
            0.8F,
            1.5F);
        ServerSounds
            .playAt(player.worldObj, player.posX, player.posY, player.posZ, SccSoundEvents.AMETHYST_CHIME, 0.8F, 1.2F);
        projectile.setDead();
    }

    static Entity projectileOf(DamageSource source) {
        Entity direct = source.getSourceOfDamage();
        if (direct != null && isProjectile(direct)) {
            return direct;
        }
        Entity causing = source.getEntity();
        return causing != null && isProjectile(causing) ? causing : null;
    }

    static boolean isProjectile(Entity entity) {
        return entity instanceof EntityArrow || entity instanceof EntityThrowable || entity instanceof EntityFireball;
    }

    /** Called from OrbitEvents on LivingSpawnEvent.CheckSpawn. */
    public static void onSpawn(LivingSpawnEvent.CheckSpawn event) {
        if (event == null || event.world == null || event.world.isRemote || LIGHTING.isEmpty()) {
            return;
        }
        if (!(event.entityLiving instanceof IMob)) {
            return;
        }
        if (event.world.playerEntities == null) {
            return;
        }
        for (Object each : event.world.playerEntities) {
            if (!(each instanceof EntityPlayerMP)) {
                continue;
            }
            EntityPlayerMP player = (EntityPlayerMP) each;
            State state = STATE.get(player.getUniqueID());
            if (state == null || state.light <= 0.0F) {
                continue;
            }
            double radius = OrbitRole.spawnRadius(state.light);
            double dx = player.posX - event.x;
            double dy = player.posY - event.y;
            double dz = player.posZ - event.z;
            if (dx * dx + dy * dy + dz * dz <= radius * radius) {
                event.setResult(Event.Result.DENY);
                return;
            }
        }
    }

    /** Test and diagnostic text of the current state. */
    public static String state(EntityPlayer player) {
        ItemStack formation = formation(player);
        if (formation == null) {
            return "no formation";
        }
        List<Integer> ring = OrbitFormationItem.ring(formation);
        float[] power = OrbitRole.power(ring);
        State state = STATE.get(player.getUniqueID());
        String extra = state == null ? ""
            : String.format(
                Locale.ROOT,
                " shield=%.2f ready=%d combo=%b magic=%.2f(%.1f%%) light=%.2f shootCombo=%b absorbCap=%.0f absorb=%.1f",
                Float.valueOf(state.shield),
                Long.valueOf(Math.max(0L, state.shieldReady - player.worldObj.getTotalWorldTime())),
                Boolean.valueOf(state.shieldCombo),
                Float.valueOf(state.magic),
                Float.valueOf(OrbitRole.magicResist(state.magic)),
                Float.valueOf(state.light),
                Boolean.valueOf(state.shootCombo),
                Float.valueOf(state.absorbCap),
                Float.valueOf(absorb(player)));
        return "ring=" + ring
            + " full="
            + OrbitRole.fullFormation(ring)
            + " power="
            + java.util.Arrays.toString(power)
            + " fe="
            + StellarGear.energy(formation)
            + " lighting="
            + LIGHTING.contains(player.getUniqueID())
            + extra
            + " step="
            + player.stepHeight;
    }

    /** Clears the step-height map when a player leaves the game. */
    public static void forget(EntityPlayer player) {
        if (player != null) {
            STEP_BASE.remove(player.getUniqueID());
        }
    }

    public static void sendToTracker(EntityPlayerMP tracker, EntityPlayerMP target) {
        if (tracker == null || target == null) {
            return;
        }
        Integer packed = SENT.get(target.getUniqueID());
        if (packed != null && packed.intValue() != 0) {
            OrbitNetwork.sendSyncTo(tracker, target.getEntityId(), packed.intValue());
        }
    }

    public static void onLogout(EntityPlayer player) {
        if (player == null) {
            return;
        }
        UUID id = player.getUniqueID();
        SENT.remove(id);
        LIGHTING.remove(id);
        STATE.remove(id);
        STEP_BASE.remove(id);
    }

    public static void onDimension(EntityPlayer player) {
        if (player != null) {
            SENT.remove(player.getUniqueID());
        }
    }

    public static void onRespawn(EntityPlayer player) {
        if (player == null) {
            return;
        }
        UUID id = player.getUniqueID();
        SENT.remove(id);
        LIGHTING.remove(id);
        STATE.remove(id);
        STEP_BASE.remove(id);
    }
}
