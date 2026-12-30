/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Orbit Formation satellite effects adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/OrbitTicker.java. Server side, inventory only (no Curios in 1.7.10).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.gear.BladeAbilities;
import io.github.miguelsilvaporto.sccport.gear.GearLink;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

final class OrbitTicker {

    private static final UUID COMET_UUID = UUID.nameUUIDFromBytes("scc:orbit_comet".getBytes());
    private static final int FORMATION_COST_SHOOT = 150;
    private static final int FORMATION_COST_HEAL = 400;
    private static final int FORMATION_COST_CLEANSE = 1000;
    private static final int FORMATION_COST_SHIELD = 300;
    private static final int FORMATION_COST_REPAIR = 40;
    private static final int FORMATION_COST_COMET = 20;
    private static final int FORMATION_COST_MAGIC = 60;
    private static final int FORMATION_COST_LIGHT = 10;

    private static final class State {

        long shieldReady;
        long lastCleanse;
        long cometUntil;
        boolean cometApplied;
        float absorbCap;
    }

    private static final Map<UUID, State> STATES = new HashMap<UUID, State>();
    private static final Map<UUID, Integer> LAST_PACKED = new HashMap<UUID, Integer>();
    private static final Map<Integer, Long> GLOWING = new HashMap<Integer, Long>();

    private OrbitTicker() {}

    static void clear() {
        STATES.clear();
        LAST_PACKED.clear();
        GLOWING.clear();
    }

    private static State state(EntityPlayer player) {
        UUID id = player.getUniqueID();
        State state = STATES.get(id);
        if (state == null) {
            state = new State();
            STATES.put(id, state);
        }
        return state;
    }

    static ItemStack findFormation(EntityPlayer player) {
        if (player == null || player.inventory == null) {
            return null;
        }
        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack != null && stack.getItem() instanceof ItemOrbitFormation
                && ItemOrbitFormation.isOn(stack)
                && ItemOrbitFormation.count(stack) > 0) {
                return stack;
            }
        }
        return null;
    }

    /** Finds the active formation stack and its ring, or null when no satellite works. */
    private static int[] activeRing(EntityPlayer player, ItemStack[] holder) {
        ItemStack stack = findFormation(player);
        if (stack == null) {
            return null;
        }
        if (holder != null) {
            holder[0] = stack;
        }
        return ItemOrbitFormation.ring(stack);
    }

    private static double rolePower(EntityPlayer player, OrbitRole role) {
        int[] ring = activeRing(player, null);
        return ring == null ? 0.0D : OrbitRole.power(ring, role);
    }

    private static boolean pay(EntityPlayer player, ItemStack formation, int cost) {
        if (cost <= 0) {
            return true;
        }
        if (formation != null && ItemOrbitFormation.pay(formation, cost)) {
            return true;
        }
        if (player != null && player.inventory != null && player.inventory.armorInventory.length > 2) {
            ItemStack chest = player.inventory.armorInventory[2];
            if (chest != null && StellarGear.isGear(chest)) {
                int stored = StellarGear.energy(chest);
                if (stored >= cost) {
                    StellarGear.setEnergy(chest, stored - cost);
                    return true;
                }
            }
        }
        return false;
    }

    private static void broadcast(EntityPlayerMP owner, int packed) {
        if (owner == null || owner.worldObj == null) {
            return;
        }
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || server.getConfigurationManager() == null) {
            return;
        }
        for (Object object : server.getConfigurationManager().playerEntityList) {
            if (!(object instanceof EntityPlayerMP)) {
                continue;
            }
            EntityPlayerMP viewer = (EntityPlayerMP) object;
            if (viewer.worldObj == owner.worldObj) {
                CosmosNetwork.sendOrbit(viewer, owner.getEntityId(), packed);
            }
        }
    }

    static void tickServer(MinecraftServer server) {
        if (server == null || server.getConfigurationManager() == null) {
            return;
        }
        long serverTime = server.worldServers != null && server.worldServers.length > 0
            && server.worldServers[0] != null ? server.worldServers[0].getTotalWorldTime() : 0L;
        if (serverTime % 40L == 0L) {
            Iterator<Map.Entry<Integer, Long>> iterator = GLOWING.entrySet()
                .iterator();
            long now = serverTime;
            while (iterator.hasNext()) {
                Map.Entry<Integer, Long> entry = iterator.next();
                if (entry.getValue() == null || entry.getValue()
                    .longValue() <= now) {
                    iterator.remove();
                }
            }
        }
    }

    static void tickPlayer(EntityPlayerMP player) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        ItemStack[] holder = new ItemStack[1];
        int[] ring = activeRing(player, holder);
        ItemStack formation = holder[0];
        UUID id = player.getUniqueID();
        if (ring == null || formation == null) {
            clearEffects(player);
            Integer previous = LAST_PACKED.remove(id);
            if (previous != null && previous.intValue() != 0) {
                broadcast(player, 0);
            }
            return;
        }
        int visible = io.github.miguelsilvaporto.sccport.controller.ControllerConfig.get()
            .orbitVisualsEnabled() ? 0x80000000 : 0;
        int packed = CosmosNetwork.packRing(ring) | visible;
        Integer previous = LAST_PACKED.get(id);
        if (previous == null || previous.intValue() != packed) {
            LAST_PACKED.put(id, Integer.valueOf(packed));
            broadcast(player, packed);
        }
        long now = player.worldObj.getTotalWorldTime();
        int ticks = player.ticksExisted;
        if (ticks % 5 == 0) {
            collect(player, formation, ring);
        }
        double shootPower = OrbitRole.power(ring, OrbitRole.SHOOT);
        if (shootPower > 0.0D && ticks % OrbitRole.shootInterval(shootPower) == 0) {
            shoot(player, formation, ring, shootPower, now);
        }
        double healPower = OrbitRole.power(ring, OrbitRole.HEAL);
        if (healPower > 0.0D && ticks % OrbitRole.healInterval(healPower) == 0) {
            heal(player, formation, ring, healPower, now);
        }
        double lightPower = OrbitRole.power(ring, OrbitRole.LIGHT);
        if (lightPower > 0.0D) {
            if (ticks % 10 == 0) {
                light(player, formation, ring, lightPower, now);
            }
            if (ticks % 40 == 0) {
                glowEnemies(player, formation, ring, lightPower, now);
            }
        }
        double repairPower = OrbitRole.power(ring, OrbitRole.REPAIR);
        if (repairPower > 0.0D && ticks % OrbitRole.repairInterval(repairPower) == 0) {
            repair(player, formation, repairPower);
        }
        comet(player, formation, ring, now);
        absorption(player, formation, ring, healPower, now, ticks);
    }

    private static void clearEffects(EntityPlayer player) {
        State state = STATES.remove(player.getUniqueID());
        if (state != null) {
            if (state.cometApplied) {
                player.getEntityAttribute(SharedMonsterAttributes.movementSpeed)
                    .removeModifier(new AttributeModifier(COMET_UUID, "scc_orbit_comet", 0.0D, 1));
                player.stepHeight = 0.5F;
            }
            if (state.absorbCap > 0.0F && player.getAbsorptionAmount() <= state.absorbCap) {
                player.setAbsorptionAmount(0.0F);
            }
        }
    }

    private static void collect(EntityPlayer player, ItemStack formation, int[] ring) {
        double power = OrbitRole.power(ring, OrbitRole.COLLECT);
        if (power <= 0.0D) {
            return;
        }
        double radius = OrbitRole.collectRadius(power);
        AxisAlignedBB box = player.boundingBox.expand(radius, radius * 0.5D, radius);
        NetworkView view = GearLink.view(player, formation);
        if (view != null) {
            view.keepFresh(player);
        }
        for (Object object : player.worldObj.getEntitiesWithinAABB(EntityItem.class, box)) {
            if (!(object instanceof EntityItem)) {
                continue;
            }
            EntityItem item = (EntityItem) object;
            if (item.isDead || item.getEntityItem() == null) {
                continue;
            }
            String thrower = item.func_145800_j();
            if (thrower != null && thrower.equals(player.getCommandSenderName()) && item.age < 100) {
                continue;
            }
            if (view != null && item.age >= 10) {
                ItemStack original = item.getEntityItem();
                if (!pay(player, formation, 20)) {
                    continue;
                }
                ItemStack rest = view.insert(original.copy(), false);
                if (rest == null || rest.stackSize <= 0) {
                    item.setDead();
                } else {
                    item.setEntityItemStack(rest);
                }
                continue;
            }
            if (!pay(player, formation, 2)) {
                continue;
            }
            double dx = player.posX - item.posX;
            double dy = player.posY + 0.6D - item.posY;
            double dz = player.posZ - item.posZ;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance < 1.5D) {
                item.onCollideWithPlayer(player);
            } else {
                item.motionX += dx / distance * 0.14D;
                item.motionY += dy / distance * 0.14D;
                item.motionZ += dz / distance * 0.14D;
                item.velocityChanged = true;
            }
        }
        for (Object object : player.worldObj.getEntitiesWithinAABB(EntityXPOrb.class, box)) {
            if (!(object instanceof EntityXPOrb)) {
                continue;
            }
            EntityXPOrb orb = (EntityXPOrb) object;
            if (orb.isDead || !orb.isEntityAlive()) {
                continue;
            }
            if (!pay(player, formation, 2)) {
                continue;
            }
            double dx = player.posX - orb.posX;
            double dy = player.posY + 0.6D - orb.posY;
            double dz = player.posZ - orb.posZ;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance < 1.5D) {
                orb.onCollideWithPlayer(player);
            } else if (distance > 0.001D) {
                orb.motionX += dx / distance * 0.14D;
                orb.motionY += dy / distance * 0.14D;
                orb.motionZ += dz / distance * 0.14D;
                orb.velocityChanged = true;
            }
        }
    }

    private static void shoot(EntityPlayer player, ItemStack formation, int[] ring, double power, long now) {
        double range = OrbitRole.shootRange(power);
        AxisAlignedBB box = player.boundingBox.expand(range, range * 0.6D, range);
        List<EntityLivingBase> targets = new ArrayList<EntityLivingBase>();
        for (Object object : player.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, box)) {
            if (!(object instanceof EntityLivingBase)) {
                continue;
            }
            EntityLivingBase living = (EntityLivingBase) object;
            if (!living.isEntityAlive() || !BladeAbilities.isFoe(player, living)) {
                continue;
            }
            double dx = living.posX - player.posX;
            double dy = living.posY - player.posY;
            double dz = living.posZ - player.posZ;
            if (dx * dx + dy * dy + dz * dz > range * range) {
                continue;
            }
            if (player.canEntityBeSeen(living)) {
                targets.add(living);
            }
        }
        if (targets.isEmpty()) {
            return;
        }
        Collections.sort(targets, new Comparator<EntityLivingBase>() {

            @Override
            public int compare(EntityLivingBase a, EntityLivingBase b) {
                double da = a.getDistanceSqToEntity(player);
                double db = b.getDistanceSqToEntity(player);
                return Double.compare(da, db);
            }
        });
        if (!pay(player, formation, FORMATION_COST_SHOOT)) {
            return;
        }
        boolean comboLight = OrbitRole.combo(ring, OrbitRole.SHOOT, OrbitRole.LIGHT);
        int limit = Math.min(targets.size(), OrbitRole.shootTargets(power));
        for (int i = 0; i < limit; i++) {
            EntityLivingBase target = targets.get(i);
            boolean undead = target.isEntityUndead();
            boolean glowing = isGlowing(target) || comboLight;
            float damage = 4.0F;
            if (undead) {
                damage *= 1.5F;
            }
            if (glowing && isGlowing(target)) {
                damage *= 1.25F;
            }
            target.attackEntityFrom(DamageSource.causePlayerDamage(player), damage);
            if (comboLight) {
                GLOWING.put(Integer.valueOf(target.getEntityId()), Long.valueOf(now + 60L));
            }
            Sparks.burst(
                player.worldObj,
                SparkKind.END_ROD,
                target.posX,
                target.posY + target.height * 0.6D,
                target.posZ,
                6,
                0.15D,
                0.15D,
                0.15D,
                0.03D);
        }
        player.worldObj.playSoundEffect(player.posX, player.posY + 1.0D, player.posZ, "random.orb", 0.6F, 1.8F);
    }

    private static void heal(EntityPlayer player, ItemStack formation, int[] ring, double power, long now) {
        if (player.getHealth() < player.getMaxHealth() && pay(player, formation, FORMATION_COST_HEAL)) {
            player.heal(1.0F);
            Sparks.burst(
                player.worldObj,
                SparkKind.CRIT,
                player.posX,
                player.posY + 1.0D,
                player.posZ,
                5,
                0.3D,
                0.3D,
                0.3D,
                0.02D);
        }
        if (power >= 2.0D && now - state(player).lastCleanse >= 600L) {
            PotionEffect found = null;
            Collection<PotionEffect> effects = player.getActivePotionEffects();
            if (effects != null) {
                for (PotionEffect effect : effects) {
                    if (effect != null) {
                        int id = effect.getPotionID();
                        Potion potion = id >= 0 && id < Potion.potionTypes.length ? Potion.potionTypes[id] : null;
                        if (potion != null && potion.isBadEffect()) {
                            found = effect;
                            break;
                        }
                    }
                }
            }
            if (found != null) {
                if (pay(player, formation, FORMATION_COST_CLEANSE)) {
                    player.removePotionEffect(found.getPotionID());
                    state(player).lastCleanse = now;
                    Sparks.burst(
                        player.worldObj,
                        SparkKind.END_ROD,
                        player.posX,
                        player.posY + 1.0D,
                        player.posZ,
                        8,
                        0.3D,
                        0.4D,
                        0.3D,
                        0.04D);
                }
            } else {
                state(player).lastCleanse = now;
            }
        }
    }

    private static void absorption(EntityPlayer player, ItemStack formation, int[] ring, double healPower, long now,
        int ticks) {
        int cap = 0;
        if (healPower >= 3.0D) {
            cap += 4;
        }
        if (OrbitRole.power(ring, OrbitRole.SHIELD) >= 2.0D) {
            cap += 4;
        }
        State state = state(player);
        if (cap <= 0) {
            return;
        }
        state.absorbCap = Math.max(state.absorbCap, cap);
        boolean combo = OrbitRole.combo(ring, OrbitRole.HEAL, OrbitRole.SHIELD);
        int interval = combo ? 12 : 20;
        if (ticks % interval != 0 || player.getAbsorptionAmount() >= cap) {
            return;
        }
        if (pay(player, formation, 150)) {
            player.setAbsorptionAmount(Math.min(cap, player.getAbsorptionAmount() + 1.0F));
        }
    }

    private static void light(EntityPlayer player, ItemStack formation, int[] ring, double power, long now) {
        int level = OrbitRole.lightLevel(power);
        int bx = MathHelper.floor_double(player.posX);
        int by = MathHelper.floor_double(player.posY + player.getEyeHeight());
        int bz = MathHelper.floor_double(player.posZ);
        Block current = player.worldObj.getBlock(bx, by, bz);
        if (current == Blocks.air && player.worldObj.getBlockLightValue(bx, by, bz) < level) {
            if (pay(player, formation, FORMATION_COST_LIGHT)) {
                player.worldObj.setBlock(bx, by, bz, CosmosContent.ORBIT_LIGHT, level, 2);
                OrbitLights.mark(player.worldObj, bx, by, bz);
            }
        } else if (current == CosmosContent.ORBIT_LIGHT) {
            int meta = player.worldObj.getBlockMetadata(bx, by, bz);
            if (meta < level && pay(player, formation, FORMATION_COST_LIGHT)) {
                player.worldObj.setBlockMetadataWithNotify(bx, by, bz, level, 2);
                OrbitLights.mark(player.worldObj, bx, by, bz);
            } else {
                OrbitLights.mark(player.worldObj, bx, by, bz);
            }
        }
    }

    private static void glowEnemies(EntityPlayer player, ItemStack formation, int[] ring, double power, long now) {
        double radius = OrbitRole.glowRadius(power);
        AxisAlignedBB box = player.boundingBox.expand(radius, radius * 0.5D, radius);
        for (Object object : player.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, box)) {
            if (!(object instanceof EntityLivingBase)) {
                continue;
            }
            EntityLivingBase living = (EntityLivingBase) object;
            if (!living.isEntityAlive() || !BladeAbilities.isFoe(player, living)) {
                continue;
            }
            if (living.getDistanceSqToEntity(player) > radius * radius) {
                continue;
            }
            if (pay(player, formation, 5)) {
                GLOWING.put(Integer.valueOf(living.getEntityId()), Long.valueOf(now + 60L));
                Sparks.burst(
                    player.worldObj,
                    SparkKind.END_ROD,
                    living.posX,
                    living.posY + living.height * 0.6D,
                    living.posZ,
                    3,
                    0.2D,
                    0.2D,
                    0.2D,
                    0.01D);
            }
        }
    }

    private static void repair(EntityPlayer player, ItemStack formation, double power) {
        List<ItemStack> items = new ArrayList<ItemStack>();
        if (player.inventory != null) {
            for (ItemStack armor : player.inventory.armorInventory) {
                if (armor != null) {
                    items.add(armor);
                }
            }
        }
        if (player.getCurrentEquippedItem() != null) {
            items.add(player.getCurrentEquippedItem());
        }
        int repaired = 0;
        for (ItemStack stack : items) {
            if (stack == formation || stack == null || stack.getItem() == null || !stack.isItemStackDamageable()) {
                continue;
            }
            if (stack.getItemDamage() <= 0) {
                continue;
            }
            if (!pay(player, formation, FORMATION_COST_REPAIR)) {
                break;
            }
            stack.setItemDamage(stack.getItemDamage() - 1);
            repaired++;
        }
        if (repaired > 0) {
            if (player.inventory != null) {
                player.inventory.markDirty();
            }
            Sparks.burst(
                player.worldObj,
                SparkKind.END_ROD,
                player.posX,
                player.posY + 0.8D,
                player.posZ,
                2,
                0.25D,
                0.25D,
                0.25D,
                0.01D);
        }
    }

    private static void comet(EntityPlayer player, ItemStack formation, int[] ring, long now) {
        double power = OrbitRole.power(ring, OrbitRole.COMET);
        State state = state(player);
        if (power <= 0.0D) {
            clearComet(player, state);
            return;
        }
        if (player.ticksExisted % 20 == 0 && pay(player, formation, FORMATION_COST_COMET)) {
            state.cometUntil = now + 25L;
        }
        if (state.cometUntil >= now) {
            double speed = OrbitRole.cometSpeed(power);
            net.minecraft.entity.ai.attributes.IAttributeInstance attribute = player
                .getEntityAttribute(SharedMonsterAttributes.movementSpeed);
            if (!state.cometApplied) {
                attribute.removeModifier(new AttributeModifier(COMET_UUID, "scc_orbit_comet", 0.0D, 1));
                attribute.applyModifier(new AttributeModifier(COMET_UUID, "scc_orbit_comet", speed, 1));
                state.cometApplied = true;
            }
            player.stepHeight = 0.5F + (float) OrbitRole.cometStep(power);
        } else {
            clearComet(player, state);
        }
    }

    private static void clearComet(EntityPlayer player, State state) {
        if (state.cometApplied) {
            player.getEntityAttribute(SharedMonsterAttributes.movementSpeed)
                .removeModifier(new AttributeModifier(COMET_UUID, "scc_orbit_comet", 0.0D, 1));
            state.cometApplied = false;
        }
        player.stepHeight = 0.5F;
    }

    static boolean isGlowing(Entity entity) {
        if (entity == null) {
            return false;
        }
        Long expiry = GLOWING.get(Integer.valueOf(entity.getEntityId()));
        return expiry != null && expiry.longValue() > 0L;
    }

    /** LivingAttackEvent shield interception for projectiles coming from a hostile source. */
    static boolean tryShield(EntityPlayer player, Entity sourceEntity) {
        if (player == null || sourceEntity == null || sourceEntity instanceof EntityPlayer) {
            return false;
        }
        ItemStack[] holder = new ItemStack[1];
        int[] ring = activeRing(player, holder);
        if (ring == null) {
            return false;
        }
        double power = OrbitRole.power(ring, OrbitRole.SHIELD);
        if (power <= 0.0D) {
            return false;
        }
        State state = state(player);
        long now = player.worldObj.getTotalWorldTime();
        if (state.shieldReady > now) {
            return false;
        }
        boolean combo = OrbitRole.combo(ring, OrbitRole.HEAL, OrbitRole.SHIELD);
        if (!pay(player, holder[0], FORMATION_COST_SHIELD)) {
            return false;
        }
        state.shieldReady = now + OrbitRole.shieldCooldown(power, combo);
        Sparks.burst(
            player.worldObj,
            SparkKind.ELECTRIC_SPARK,
            player.posX,
            player.posY + 1.0D,
            player.posZ,
            12,
            0.3D,
            0.4D,
            0.3D,
            0.08D);
        player.worldObj.playSoundEffect(player.posX, player.posY + 1.0D, player.posZ, "random.orb", 0.6F, 1.2F);
        return true;
    }

    /** Fraction (0..1) of magic damage prevented; pays 60 FE when > 0. */
    static double tryMagicResist(EntityPlayer player) {
        if (player == null) {
            return 0.0D;
        }
        ItemStack[] holder = new ItemStack[1];
        int[] ring = activeRing(player, holder);
        if (ring == null) {
            return 0.0D;
        }
        double power = OrbitRole.power(ring, OrbitRole.MAGIC);
        if (power <= 0.0D) {
            return 0.0D;
        }
        if (!pay(player, holder[0], FORMATION_COST_MAGIC)) {
            return 0.0D;
        }
        return OrbitRole.magicResist(power) / 100.0D;
    }

    /** Light role bonus: glowing hostile targets take +15% from the owner. */
    static float lightDamageBonus(EntityPlayer player, EntityLivingBase target) {
        if (player == null || target == null || !BladeAbilities.isFoe(player, target)) {
            return 0.0F;
        }
        if (rolePower(player, OrbitRole.LIGHT) <= 0.0D) {
            return 0.0F;
        }
        return isGlowing(target) ? 0.15F : 0.0F;
    }

    /** True when a light-role player stops this spawn. */
    static boolean blocksSpawn(World world, double x, double y, double z) {
        if (world == null || world.isRemote || world.playerEntities == null) {
            return false;
        }
        for (Object object : world.playerEntities) {
            if (!(object instanceof EntityPlayer)) {
                continue;
            }
            EntityPlayer player = (EntityPlayer) object;
            double power = rolePower(player, OrbitRole.LIGHT);
            if (power <= 0.0D) {
                continue;
            }
            double radius = OrbitRole.spawnRadius(power);
            double dx = player.posX - x;
            double dy = player.posY - y;
            double dz = player.posZ - z;
            if (dx * dx + dy * dy + dz * dz <= radius * radius) {
                return true;
            }
        }
        return false;
    }

    static boolean isMagic(DamageSource source) {
        if (source == null) {
            return false;
        }
        if (source == DamageSource.magic) {
            return true;
        }
        String type = source.damageType == null ? "" : source.damageType.toLowerCase(java.util.Locale.ROOT);
        return type.contains("magic") || type.contains("wither") || type.contains("spell");
    }

    static void onLogin(EntityPlayerMP player) {
        if (player == null || player.worldObj == null) {
            return;
        }
        for (Map.Entry<UUID, Integer> entry : new ArrayList<Map.Entry<UUID, Integer>>(LAST_PACKED.entrySet())) {
            for (Object object : player.worldObj.playerEntities) {
                if (object instanceof EntityPlayerMP && ((EntityPlayerMP) object).getUniqueID()
                    .equals(entry.getKey())) {
                    CosmosNetwork.sendOrbit(player, ((EntityPlayerMP) object).getEntityId(), entry.getValue());
                    break;
                }
            }
        }
    }

    static void onLogout(EntityPlayerMP player) {
        if (player == null) {
            return;
        }
        LAST_PACKED.remove(player.getUniqueID());
        STATES.remove(player.getUniqueID());
    }

    static void onRespawn(EntityPlayerMP player) {
        if (player == null) {
            return;
        }
        LAST_PACKED.remove(player.getUniqueID());
        STATES.remove(player.getUniqueID());
    }

    static void onChangedDimension(EntityPlayerMP player) {
        onRespawn(player);
    }

    /** Re-sends every roster after /scc orbitvisuals changes the visibility bit. */
    static void broadcastAll(MinecraftServer server) {
        if (server == null || server.getConfigurationManager() == null) {
            return;
        }
        for (Object object : server.getConfigurationManager().playerEntityList) {
            if (object instanceof EntityPlayerMP) {
                LAST_PACKED.remove(((EntityPlayerMP) object).getUniqueID());
            }
        }
    }
}
