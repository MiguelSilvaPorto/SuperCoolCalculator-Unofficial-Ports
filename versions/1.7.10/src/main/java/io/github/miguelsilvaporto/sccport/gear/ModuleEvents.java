package io.github.miguelsilvaporto.sccport.gear;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent.LivingJumpEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

/**
 * Stellar Modules runtime adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), ModuleEvents.java. No window module is built; the module item
 * installs into gear NBT and these effects read it.
 */
public class ModuleEvents {

    private static final UUID VITALITY_ID = UUID.fromString("0e4e8e2a-1c3f-4f1e-8d5a-000000000001");
    private static final UUID SPEED_ID = UUID.fromString("0e4e8e2a-1c3f-4f1e-8d5a-000000000002");
    private static final Map<UUID, Float> STEP_BASE = new HashMap<UUID, Float>();
    private static final Map<EntityLivingBase, GearLooting.Boost> LOOTING_BOOSTS = new IdentityHashMap<EntityLivingBase, GearLooting.Boost>();

    public static ItemStack worn(EntityPlayer player, StellarModule module) {
        if (player == null || module == null) {
            return null;
        }
        for (int i = 0; i < player.inventory.armorInventory.length; i++) {
            ItemStack stack = player.inventory.armorInventory[i];
            if (stack != null && StellarGear.isGear(stack) && GearModules.fits(stack, module)) {
                return stack;
            }
        }
        return null;
    }

    public static int wornLevel(EntityPlayer player, StellarModule module) {
        ItemStack stack = worn(player, module);
        return stack == null ? 0 : GearModules.level(stack, module, player);
    }

    @SubscribeEvent
    public void onPlayerTickStart(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.START || event.player == null || event.player.worldObj == null) {
            return;
        }
        waterWalk(event.player);
        stepAssist(event.player);
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayer player = event.player;
        if (player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        flushLooting();
        if (!player.isEntityAlive()) {
            clearAttributes(player);
            return;
        }
        int ticks = player.ticksExisted;
        breath(player, ticks);
        // Attributes are cheap to check every tick; this removes them at once when the piece is
        // taken off or runs out of energy instead of waiting for the next 10-tick pass.
        attributes(player);
        if (ticks % 10 == 0) {
            cleanse(player);
            light(player);
        }
        if (ticks % 20 == 0) {
            upkeep(player);
        }
        regeneration(player, ticks);
    }

    static void attributes(EntityPlayer player) {
        if (player == null) {
            return;
        }
        int vitality = wornLevel(player, StellarModule.VITALITY);
        setAttribute(player, SharedMonsterAttributes.maxHealth, VITALITY_ID, "scc_vitality", vitality * 4.0D, 0);
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
        int speed = wornLevel(player, StellarModule.SPEED);
        setAttribute(player, SharedMonsterAttributes.movementSpeed, SPEED_ID, "scc_speed", speed * 0.15D, 1);
    }

    /** Removes every attribute and step-height change this class can apply. */
    static void clearAttributes(EntityPlayer player) {
        if (player == null) {
            return;
        }
        setAttribute(player, SharedMonsterAttributes.maxHealth, VITALITY_ID, "scc_vitality", 0.0D, 0);
        setAttribute(player, SharedMonsterAttributes.movementSpeed, SPEED_ID, "scc_speed", 0.0D, 1);
        setStepHeight(player, false);
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    static void stepAssist(EntityPlayer player) {
        if (player == null || player.worldObj == null) {
            return;
        }
        boolean active = wornLevel(player, StellarModule.STEP_ASSIST) > 0 && !player.isSneaking();
        setStepHeight(player, active);
    }

    private static void setStepHeight(EntityPlayer player, boolean active) {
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
                player.stepHeight = player instanceof EntityPlayerMP ? 0.0F : 0.5F;
            }
        } else if (player.stepHeight == 1.0F) {
            player.stepHeight = player instanceof EntityPlayerMP ? 0.0F : 0.5F;
        }
    }

    private static void setAttribute(EntityPlayer player, IAttribute attribute, UUID id, String name, double amount,
        int operation) {
        IAttributeInstance instance = player.getEntityAttribute(attribute);
        if (instance == null) {
            return;
        }
        AttributeModifier current = instance.getModifier(id);
        if (amount == 0.0D) {
            if (current != null) {
                instance.removeModifier(current);
            }
        } else if (current == null || current.getAmount() != amount || current.getOperation() != operation) {
            if (current != null) {
                instance.removeModifier(current);
            }
            instance.applyModifier(new AttributeModifier(id, name, amount, operation));
        }
    }

    private static void upkeep(EntityPlayer player) {
        pay(player, StellarModule.VITALITY, 20);
        pay(player, StellarModule.SPEED, 10);
        pay(player, StellarModule.STAR_SIGHT, 20);
        ItemStack step = worn(player, StellarModule.STEP_ASSIST);
        if (step != null && GearModules.level(step, StellarModule.STEP_ASSIST, player) > 0
            && !StellarGear.use(step, ModuleInfo.cost(StellarModule.STEP_ASSIST, 1), player)) {
            StellarGear.setEnergy(step, 0);
        }
    }

    private static void pay(EntityPlayer player, StellarModule module, int perLevel) {
        ItemStack stack = worn(player, module);
        if (stack != null) {
            int level = GearModules.level(stack, module, player);
            if (level > 0 && !StellarGear.use(stack, perLevel * level, player)) {
                StellarGear.setEnergy(stack, 0);
            }
        }
    }

    private static void cleanse(EntityPlayer player) {
        ItemStack helmet = worn(player, StellarModule.CLARITY);
        if (helmet != null && GearModules.level(helmet, StellarModule.CLARITY, player) > 0
            && player.isPotionActive(Potion.blindness)) {
            if (StellarGear.use(helmet, ModuleInfo.cost(StellarModule.CLARITY, 1), player)) {
                player.removePotionEffect(Potion.blindness.id);
            }
        }
        helmet = worn(player, StellarModule.DETOX);
        if (helmet != null && GearModules.level(helmet, StellarModule.DETOX, player) > 0) {
            int[] bad = { Potion.poison.id, Potion.wither.id, Potion.weakness.id };
            for (int id : bad) {
                if (player.isPotionActive(id)
                    && StellarGear.use(helmet, ModuleInfo.cost(StellarModule.DETOX, 1), player)) {
                    player.removePotionEffect(id);
                }
            }
        }
    }

    private static void breath(EntityPlayer player, int ticks) {
        int bx = MathHelper.floor_double(player.posX);
        int by = MathHelper.floor_double(player.posY + player.getEyeHeight());
        int bz = MathHelper.floor_double(player.posZ);
        boolean eyeInWater = player.worldObj.getBlock(bx, by, bz)
            .getMaterial() == Material.water;
        if (!eyeInWater) {
            return;
        }
        ItemStack helmet = worn(player, StellarModule.WATER_BREATHING);
        if (helmet == null || GearModules.level(helmet, StellarModule.WATER_BREATHING, player) <= 0) {
            return;
        }
        if (ticks % 20 == 0 && !StellarGear.use(helmet, ModuleInfo.cost(StellarModule.WATER_BREATHING, 1), player)) {
            StellarGear.setEnergy(helmet, 0);
        } else {
            player.setAir(300);
        }
    }

    static void regeneration(EntityPlayer player, int ticks) {
        if (ticks % 20 != 0) {
            return;
        }
        ItemStack chest = worn(player, StellarModule.REGENERATION);
        int level = chest == null ? 0 : Math.min(4, GearModules.level(chest, StellarModule.REGENERATION, player));
        if (level > 0 && player.getHealth() < player.getMaxHealth() && !StellarGear.use(chest, 60 * level, player)) {
            level = 0;
        }
        PotionEffect active = player.getActivePotionEffect(Potion.regeneration);
        boolean ours = active != null && active.getIsAmbient() && active.getDuration() <= 60;
        if (level <= 0) {
            if (ours) {
                player.removePotionEffect(Potion.regeneration.id);
            }
        } else if (active == null || ours || active.getAmplifier() < level - 1) {
            if (!ours || active.getAmplifier() != level - 1 || active.getDuration() <= 20) {
                player.addPotionEffect(new PotionEffect(Potion.regeneration.id, 60, level - 1, true));
            }
        }
    }

    @SubscribeEvent
    public void onJump(LivingJumpEvent event) {
        if (!(event.entityLiving instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.entityLiving;
        if (player.worldObj.isRemote) {
            return;
        }
        ItemStack legs = worn(player, StellarModule.JUMP);
        if (legs != null) {
            int level = GearModules.level(legs, StellarModule.JUMP, player);
            if (level > 0) {
                if (StellarGear.use(legs, ModuleInfo.cost(StellarModule.JUMP, level), player)) {
                    player.motionY += 0.1D * level;
                } else {
                    StellarGear.setEnergy(legs, 0);
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onFall(LivingFallEvent event) {
        if (event.isCanceled() || !(event.entityLiving instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.entityLiving;
        if (player.worldObj.isRemote) {
            return;
        }
        int level = wornLevel(player, StellarModule.JUMP);
        if (level > 0) {
            event.distance = Math.max(0.0F, event.distance - 2.0F * level);
        }
    }

    private static ItemStack meleeBlade(LivingHurtEvent event) {
        if (event.source == null) {
            return null;
        }
        Entity entity = event.source.getEntity();
        if (!(entity instanceof EntityPlayer) || entity.worldObj.isRemote) {
            return null;
        }
        EntityPlayer player = (EntityPlayer) entity;
        if (event.source.getSourceOfDamage() != player) {
            return null;
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (held != null && held.getItem() instanceof StellarBladeItem && StellarGear.energy(held) > 0) {
            return held;
        }
        return null;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onHurt(LivingHurtEvent event) {
        ItemStack blade = meleeBlade(event);
        if (blade == null) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.source.getEntity();
        int sharpness = GearModules.level(blade, StellarModule.SHARPNESS, player);
        if (sharpness > 0 && StellarGear.use(blade, ModuleInfo.cost(StellarModule.SHARPNESS, sharpness), player)) {
            event.ammount += sharpness * 2.5F;
        }
        int breaker = GearModules.level(blade, StellarModule.ARMOR_BREAKER, player);
        if (breaker > 0 && StellarGear.use(blade, ModuleInfo.cost(StellarModule.ARMOR_BREAKER, breaker), player)) {
            int armor = event.entityLiving.getTotalArmorValue();
            if (armor > 0 && armor < 25) {
                double keep = Math.max(0.0D, 1.0D - breaker * 0.25D);
                double ratio = (1.0D - (armor / 25.0D) * keep) / (1.0D - armor / 25.0D);
                event.ammount *= (float) Math.max(0.0D, ratio);
            }
        }
        int critical = GearModules.level(blade, StellarModule.CRITICAL, player);
        if (critical > 0 && !isVanillaCrit(player)
            && player.worldObj.rand.nextFloat() < Math.min(1.0F, critical * 0.15F)
            && StellarGear.use(blade, ModuleInfo.cost(StellarModule.CRITICAL, critical), player)) {
            event.ammount *= 1.5F;
            if (event.entityLiving != null) {
                Sparks.burst(
                    player.worldObj,
                    SparkKind.CRIT,
                    event.entityLiving.posX,
                    event.entityLiving.posY + event.entityLiving.height * 0.6D,
                    event.entityLiving.posZ,
                    10,
                    0.3D,
                    0.3D,
                    0.3D,
                    0.2D);
                ServerSounds.playAtEntity(player.worldObj, event.entityLiving, SoundCues.MODULE_CRIT_HIT);
            }
        }
    }

    static void waterWalk(EntityPlayer player) {
        if (player == null || player.worldObj == null) {
            return;
        }
        ItemStack boots = worn(player, StellarModule.WATER_WALK);
        boolean active = boots != null && GearModules.level(boots, StellarModule.WATER_WALK, player) > 0;
        int x = MathHelper.floor_double(player.posX);
        // posY is the height of the eyes in the player's own game, but that of the feet on the server
        double feet = player.boundingBox.minY;
        int belowY = MathHelper.floor_double(feet - 0.05D);
        int aboveY = MathHelper.floor_double(feet + 0.05D);
        int z = MathHelper.floor_double(player.posZ);
        World world = player.worldObj;
        Block below = world.getBlock(x, belowY, z);
        boolean belowWater = below.getMaterial() == Material.water
            && below.getCollisionBoundingBoxFromPool(world, x, belowY, z) == null;
        boolean aboveWater = world.getBlock(x, aboveY, z)
            .getMaterial() == Material.water;
        int eyeY = MathHelper.floor_double(feet + 1.62D);
        boolean eyeInWater = world.getBlock(x, eyeY, z)
            .getMaterial() == Material.water;
        double surfaceTop = (double) belowY + 1.0D;
        WaterWalk.Step step = WaterWalk.step(
            active,
            player.isSneaking(),
            player.capabilities.isFlying,
            player.ridingEntity != null,
            eyeInWater,
            belowWater,
            aboveWater,
            player.motionY,
            feet,
            surfaceTop);
        if (!active) {
            return;
        }
        player.motionY = step.motionY;
        if (step.snap) {
            player.setPosition(player.posX, step.snapY + (player.posY - feet), player.posZ);
        }
        if (step.onGround) {
            player.onGround = true;
        }
        if (step.clearFall) {
            player.fallDistance = 0.0F;
        }
        if (WaterWalk.payTick(step.standing, world.isRemote, player.ticksExisted)) {
            if (!StellarGear.use(boots, ModuleInfo.cost(StellarModule.WATER_WALK, 1), player)) {
                StellarGear.setEnergy(boots, 0);
            }
        }
    }

    static void light(EntityPlayer player) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        ItemStack drill = player.getCurrentEquippedItem();
        if (drill == null || !(drill.getItem() instanceof StellarDrillItem)) {
            return;
        }
        if (GearModules.level(drill, StellarModule.LIGHT, player) <= 0) {
            return;
        }
        final World world = player.worldObj;
        final int x = MathHelper.floor_double(player.posX);
        final int y = MathHelper.floor_double(player.posY);
        final int z = MathHelper.floor_double(player.posZ);
        GearLight.Spot spot = GearLight.find(new GearLight.WorldView() {

            @Override
            public boolean isAir(int bx, int by, int bz) {
                return world.isAirBlock(bx, by, bz);
            }

            @Override
            public int light(int bx, int by, int bz) {
                return world.getBlockLightValue(bx, by, bz);
            }
        }, x, y, z);
        if (spot == null) {
            return;
        }
        if (!player.canPlayerEdit(spot.x, spot.y, spot.z, 1, drill)) {
            return;
        }
        if (StellarGear.use(drill, ModuleInfo.cost(StellarModule.LIGHT, 1), player)) {
            world.setBlock(spot.x, spot.y, spot.z, Gear.STARLIGHT, 0, 3);
            Sparks.burst(
                world,
                SparkKind.END_ROD,
                spot.x + 0.5D,
                spot.y + 0.5D,
                spot.z + 0.5D,
                6,
                0.2D,
                0.2D,
                0.2D,
                0.02D);
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            clearAttributes(event.player);
            attributes(event.player);
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerLoggedOutEvent event) {
        if (event.player != null) {
            clearAttributes(event.player);
        }
        flushLooting();
    }

    @SubscribeEvent
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            clearAttributes(event.player);
            attributes(event.player);
        }
    }

    @SubscribeEvent
    public void onPlayerChangedDimension(PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            clearAttributes(event.player);
            attributes(event.player);
        }
    }

    @SubscribeEvent
    public void onPlayerClone(PlayerEvent.Clone event) {
        if (event.original != null) {
            clearAttributes(event.original);
        }
        if (event.entityPlayer != null) {
            clearAttributes(event.entityPlayer);
            if (event.entityPlayer instanceof EntityPlayerMP) {
                attributes(event.entityPlayer);
            }
        }
    }

    /**
     * Raises vanilla Looting on the killer's held blade or bow before EntityLivingBase.onDeath
     * rolls the drops, exactly where the original item hook would have been asked.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onLivingDeath(LivingDeathEvent event) {
        if (event == null || event.source == null || event.entityLiving == null) {
            return;
        }
        if (event.entityLiving instanceof EntityPlayer) {
            clearAttributes((EntityPlayer) event.entityLiving);
            return;
        }
        Entity entity = event.source.getEntity();
        if (!(entity instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) entity;
        if (player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        ItemStack stack = player.getCurrentEquippedItem();
        if (stack == null) {
            return;
        }
        GearEffect bonus;
        if (stack.getItem() instanceof StellarBladeItem) {
            bonus = GearEffect.RED_HARVEST;
        } else if (stack.getItem() instanceof StellarBowItem) {
            bonus = GearEffect.EMBER_SHOT;
        } else {
            return;
        }
        int desired = GearLooting.desired(stack, bonus);
        GearLooting.Boost old = LOOTING_BOOSTS.remove(event.entityLiving);
        if (old != null) {
            GearLooting.restore(old);
        }
        GearLooting.Boost boost = GearLooting.raise(stack, desired);
        if (boost != null) {
            LOOTING_BOOSTS.put(event.entityLiving, boost);
        }
    }

    /** Restores the held item's original NBT as soon as the vanilla drop roll is done. */
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public void onLivingDrops(LivingDropsEvent event) {
        if (event == null) {
            return;
        }
        GearLooting.Boost boost = LOOTING_BOOSTS.remove(event.entityLiving);
        if (boost != null) {
            GearLooting.restore(boost);
        }
    }

    static void flushLooting() {
        if (LOOTING_BOOSTS.isEmpty()) {
            return;
        }
        for (GearLooting.Boost boost : LOOTING_BOOSTS.values()) {
            GearLooting.restore(boost);
        }
        LOOTING_BOOSTS.clear();
    }

    private static boolean isVanillaCrit(EntityPlayer player) {
        return player.fallDistance > 0.0F && !player.onGround
            && !player.isOnLadder()
            && !player.isInWater()
            && !player.isPotionActive(Potion.blindness)
            && player.ridingEntity == null;
    }
}
