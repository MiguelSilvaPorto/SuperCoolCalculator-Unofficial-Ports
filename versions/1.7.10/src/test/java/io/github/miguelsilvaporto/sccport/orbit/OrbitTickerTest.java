package io.github.miguelsilvaporto.sccport.orbit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.eventhandler.Event;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

class OrbitTickerTest {

    private OrbitTestWorld world;
    private OrbitTestWorld.TestPlayerMP player;

    @BeforeEach
    void start() {
        OrbitTicker.clear();
        OrbitHide.clear();
        ControllerConfig.setGlobal(new ControllerConfig());
        OrbitProtection.guard = new OrbitProtection.Guard() {

            @Override
            public boolean allowsPlacing(net.minecraft.entity.player.EntityPlayer p, net.minecraft.world.World w, int x,
                int y, int z) {
                return true;
            }

            @Override
            public boolean allowsBreaking(net.minecraft.entity.player.EntityPlayer p, net.minecraft.world.World w,
                int x, int y, int z, Block block, int meta) {
                return true;
            }
        };
        world = OrbitTestWorld.create();
        player = world.playerMP("pilot", 0.0D, 64.0D, 0.0D);
    }

    @AfterEach
    void stop() {
        OrbitTicker.clear();
        OrbitHide.clear();
        ControllerConfig.setGlobal(new ControllerConfig());
        OrbitProtection.guard = OrbitProtection.FORGE;
    }

    private ItemStack holdFormation(OrbitRole... roles) {
        ItemStack stack = new ItemStack(OrbitTestWorld.FORMATION);
        List<Integer> ring = new ArrayList<Integer>();
        for (OrbitRole role : roles) {
            ring.add(Integer.valueOf(role.ordinal()));
        }
        OrbitFormationItem.setRing(stack, ring);
        StellarGear.setEnergy(stack, 250000);
        player.hold(stack);
        return stack;
    }

    private ItemStack holdFormationRoles(int... roles) {
        ItemStack stack = new ItemStack(OrbitTestWorld.FORMATION);
        List<Integer> ring = new ArrayList<Integer>();
        for (int role : roles) {
            ring.add(Integer.valueOf(role));
        }
        OrbitFormationItem.setRing(stack, ring);
        StellarGear.setEnergy(stack, 250000);
        player.hold(stack);
        return stack;
    }

    private EntityItem item(double x, double y, double z, ItemStack stack) {
        EntityItem item = new EntityItem(world, x, y, z, stack);
        item.setPosition(x, y, z);
        item.motionX = 0.0D;
        item.motionY = 0.0D;
        item.motionZ = 0.0D;
        world.entities.add(item);
        return item;
    }

    private EntityXPOrb orb(double x, double y, double z, int value) {
        EntityXPOrb orb = new EntityXPOrb(world, x, y, z, value);
        orb.setPosition(x, y, z);
        orb.motionX = 0.0D;
        orb.motionY = 0.0D;
        orb.motionZ = 0.0D;
        world.entities.add(orb);
        return orb;
    }

    private static LivingHurtEvent hurt(net.minecraft.entity.EntityLivingBase victim, DamageSource source,
        float amount) {
        return new LivingHurtEvent(victim, source, amount) {

            @Override
            public boolean isCancelable() {
                return true;
            }
        };
    }

    private static LivingAttackEvent attack(net.minecraft.entity.EntityLivingBase victim, DamageSource source,
        float amount) {
        return new LivingAttackEvent(victim, source, amount) {

            @Override
            public boolean isCancelable() {
                return true;
            }
        };
    }

    private EntityArrow arrow(OrbitTestWorld.TestZombie shooter) {
        EntityArrow arrow = new EntityArrow(world, 2.0D, 65.0D, 2.0D);
        arrow.shootingEntity = shooter;
        arrow.setPosition(2.0D, 65.0D, 2.0D);
        return arrow;
    }

    @Test
    void collectPullsItemsAndOrbsAndPaysTwoPerEntity() {
        ItemStack formation = holdFormation(OrbitRole.COLLECT);
        player.ticksExisted = 5;
        EntityItem near = item(3.0D, 64.0D, 0.0D, new ItemStack(OrbitTestWorld.STONE_ITEM));
        EntityItem far = item(7.0D, 64.0D, 0.0D, new ItemStack(OrbitTestWorld.STONE_ITEM));
        EntityXPOrb orb = orb(2.0D, 64.0D, 0.0D, 7);
        OrbitTicker.tickPlayer(player);
        assertTrue(near.motionX < 0.0D);
        assertTrue(near.motionY > 0.0D);
        assertTrue(orb.motionX < 0.0D);
        assertEquals(0.0D, far.motionX, 0.0D);
        assertEquals(250000 - 4, StellarGear.energy(formation));
    }

    @Test
    void collectRespectsOwnershipPickupDelayExclusionsAndEnergy() {
        ItemStack formation = holdFormation(OrbitRole.COLLECT);
        player.ticksExisted = 5;
        EntityItem ownYoung = item(2.0D, 64.0D, 0.0D, new ItemStack(OrbitTestWorld.STONE_ITEM));
        ownYoung.func_145799_b(player.getCommandSenderName());
        ownYoung.age = 50;
        EntityItem ownOld = item(2.0D, 64.5D, 0.0D, new ItemStack(OrbitTestWorld.STONE_ITEM));
        ownOld.func_145799_b(player.getCommandSenderName());
        ownOld.age = 150;
        EntityItem blocked = item(2.0D, 64.5D, 1.0D, new ItemStack(OrbitTestWorld.STONE_ITEM));
        blocked.getEntityData()
            .setBoolean("PreventRemoteMovement", true);
        OrbitTicker.tickPlayer(player);
        assertEquals(0.0D, ownYoung.motionX, 0.0D);
        assertTrue(ownOld.motionX < 0.0D);
        assertEquals(0.0D, blocked.motionX, 0.0D);
        assertEquals(250000 - 2, StellarGear.energy(formation));

        world = OrbitTestWorld.create();
        player = world.playerMP("poor", 0.0D, 64.0D, 0.0D);
        formation = holdFormation(OrbitRole.COLLECT);
        StellarGear.setEnergy(formation, 1);
        player.ticksExisted = 5;
        EntityItem item = item(2.0D, 64.0D, 0.0D, new ItemStack(OrbitTestWorld.STONE_ITEM));
        EntityXPOrb orb = orb(2.0D, 64.0D, 1.0D, 3);
        OrbitTicker.tickPlayer(player);
        assertEquals(0.0D, item.motionX, 0.0D);
        assertEquals(0.0D, orb.motionX, 0.0D);
        assertEquals(1, StellarGear.energy(formation));
    }

    @Test
    void collectStopsPayingWhenTheEnergyRunsOut() {
        ItemStack formation = holdFormation(OrbitRole.COLLECT);
        StellarGear.setEnergy(formation, 3);
        player.ticksExisted = 5;
        EntityItem first = item(2.0D, 64.0D, 0.0D, new ItemStack(OrbitTestWorld.STONE_ITEM));
        EntityItem second = item(2.0D, 64.0D, 1.0D, new ItemStack(OrbitTestWorld.STONE_ITEM));
        OrbitTicker.tickPlayer(player);
        int moved = (first.motionX != 0.0D ? 1 : 0) + (second.motionX != 0.0D ? 1 : 0);
        assertEquals(1, moved);
        assertEquals(1, StellarGear.energy(formation));
    }

    @Test
    void gunnerShootsTheNearestFoeAndPaysOneHundredFifty() {
        ItemStack formation = holdFormation(OrbitRole.SHOOT);
        OrbitTestWorld.TestZombie near = world.zombie(3.0D, 64.0D, 0.0D);
        OrbitTestWorld.TestZombie far = world.zombie(8.0D, 64.0D, 0.0D);
        player.ticksExisted = OrbitRole.shootInterval(1.0F);
        OrbitTicker.tickPlayer(player);
        assertEquals(250000 - OrbitTicker.FE_SHOT, StellarGear.energy(formation));
        List<StarBoltEntity> bolts = world.all(StarBoltEntity.class);
        assertEquals(1, bolts.size());
        StarBoltEntity bolt = bolts.get(0);
        for (int i = 0; i < 20 && !bolt.isDead; i++) {
            bolt.onUpdate();
        }
        assertTrue(bolt.isDead);
        assertEquals(1, near.hits);
        assertEquals(4.0F * 1.5F, near.damageTaken, 1.0E-5F);
        assertEquals(0, far.hits);
        assertEquals(
            DamageSource.causeThrownDamage(bolt, player)
                .getDamageType(),
            near.lastSource.getDamageType());
    }

    @Test
    void gunnerDoesNothingWithoutTargetEnergyOrLineOfSight() {
        ItemStack formation = holdFormation(OrbitRole.SHOOT);
        player.ticksExisted = 30;
        OrbitTicker.tickPlayer(player);
        assertEquals(250000, StellarGear.energy(formation));
        assertTrue(
            world.all(StarBoltEntity.class)
                .isEmpty());

        world.zombie(3.0D, 64.0D, 0.0D);
        StellarGear.setEnergy(formation, OrbitTicker.FE_SHOT - 1);
        OrbitTicker.tickPlayer(player);
        assertTrue(
            world.all(StarBoltEntity.class)
                .isEmpty());
        assertEquals(OrbitTicker.FE_SHOT - 1, StellarGear.energy(formation));
    }

    @Test
    void boltPiercesASecondTargetAndGlowComboBoostsGlowingFoes() {
        OrbitTestWorld.TestZombie first = world.zombie(1.0D, 64.0D, 0.0D);
        OrbitTestWorld.TestZombie second = world.zombie(2.5D, 64.0D, 0.0D);
        OrbitGlow.mark(second, 100);
        StarBoltEntity bolt = new StarBoltEntity(
            world,
            player,
            net.minecraft.util.Vec3.createVectorHelper(0.0D, 64.8D, 0.0D),
            net.minecraft.util.Vec3.createVectorHelper(4.0D, 64.8D, 0.0D),
            2,
            true);
        world.entities.add(bolt);
        for (int i = 0; i < 10 && !bolt.isDead; i++) {
            bolt.onUpdate();
        }
        assertTrue(bolt.isDead);
        assertEquals(1, first.hits);
        assertEquals(6.0F, first.damageTaken, 1.0E-5F);
        assertEquals(1, second.hits);
        assertEquals(4.0F * 1.5F * 1.25F, second.damageTaken, 1.0E-5F);
        assertTrue(OrbitGlow.glowing(first));
        assertTrue(OrbitGlow.glowing(second));
    }

    @Test
    void gunnerComboMarksTargetsAndHitsThemHarder() {
        ItemStack formation = holdFormation(OrbitRole.SHOOT, OrbitRole.LIGHT);
        StellarGear.setEnergy(formation, 250000);
        OrbitTestWorld.TestZombie zombie = world.zombie(3.0D, 64.0D, 0.0D);
        player.ticksExisted = 30;
        OrbitTicker.tickPlayer(player);
        assertTrue(
            OrbitTicker.states()
                .get(player.getUniqueID()).shootCombo);
        List<StarBoltEntity> bolts = world.all(StarBoltEntity.class);
        assertEquals(1, bolts.size());
        StarBoltEntity bolt = bolts.get(0);
        for (int i = 0; i < 20 && !bolt.isDead; i++) {
            bolt.onUpdate();
        }
        assertEquals(4.0F * 1.5F, zombie.damageTaken, 1.0E-5F);
        assertTrue(OrbitGlow.glowing(zombie));

        world.entities.remove(zombie);
        OrbitTestWorld.TestZombie glowing = world.zombie(3.0D, 64.0D, 0.0D);
        OrbitGlow.mark(glowing, 100);
        player.ticksExisted = 60;
        OrbitTicker.tickPlayer(player);
        List<StarBoltEntity> next = world.all(StarBoltEntity.class);
        assertEquals(1, next.size());
        bolt = next.get(0);
        for (int i = 0; i < 20 && !bolt.isDead; i++) {
            bolt.onUpdate();
        }
        assertEquals(4.0F * 1.5F * 1.25F, glowing.damageTaken, 1.0E-5F);
    }

    @Test
    void healerHealsOnlyWhenHurtAndOnlyAtItsInterval() {
        ItemStack formation = holdFormation(OrbitRole.HEAL);
        player.setHealth(10.0F);
        player.ticksExisted = 1;
        OrbitTicker.tickPlayer(player);
        assertEquals(10.0F, player.getHealth(), 0.0F);
        assertEquals(250000, StellarGear.energy(formation));

        player.ticksExisted = OrbitRole.healInterval(1.0F);
        OrbitTicker.tickPlayer(player);
        assertEquals(11.0F, player.getHealth(), 0.0F);
        assertEquals(250000 - OrbitTicker.FE_HEAL, StellarGear.energy(formation));

        player.setHealth(20.0F);
        player.ticksExisted = 120;
        OrbitTicker.tickPlayer(player);
        assertEquals(20.0F, player.getHealth(), 0.0F);
        assertEquals(250000 - OrbitTicker.FE_HEAL, StellarGear.energy(formation));
    }

    @Test
    void healerCleansesHarmfulEffectsWithItsCooldownAndNeverHarmlessOnes() {
        ItemStack formation = holdFormationRoles(OrbitRole.HEAL.ordinal(), OrbitRole.HEAL.ordinal(), -1, -1);
        player.setHealth(10.0F);
        player.effects.add(new PotionEffect(Potion.moveSlowdown.id, 200, 0));
        world.time = 1000L;
        player.ticksExisted = 20;
        OrbitTicker.tickPlayer(player);
        assertTrue(player.effects.isEmpty());
        assertEquals(250000 - OrbitTicker.FE_CLEANSE, StellarGear.energy(formation));
        long cleanseReady = OrbitTicker.states()
            .get(player.getUniqueID()).lastCleanse;
        assertEquals(1000L, cleanseReady);

        player.effects.add(new PotionEffect(Potion.moveSlowdown.id, 200, 0));
        OrbitTicker.tickPlayer(player);
        assertEquals(1, player.effects.size());
        assertEquals(250000 - OrbitTicker.FE_CLEANSE, StellarGear.energy(formation));

        world.time = 1600L;
        OrbitTicker.tickPlayer(player);
        assertTrue(player.effects.isEmpty());
        assertEquals(250000 - 2 * OrbitTicker.FE_CLEANSE, StellarGear.energy(formation));

        player.effects.add(new PotionEffect(Potion.regeneration.id, 200, 0));
        world.time = 2300L;
        player.ticksExisted = 40;
        OrbitTicker.tickPlayer(player);
        assertEquals(1, player.effects.size());
        assertEquals(250000 - 2 * OrbitTicker.FE_CLEANSE, StellarGear.energy(formation));
    }

    @Test
    void healerAndShieldAtStrengthGiveTheExpectedAbsorptionCapAndRefill() {
        ItemStack formation = holdFormationRoles(2, 2, 2, 2);
        player.ticksExisted = 20;
        OrbitTicker.tickPlayer(player);
        OrbitTicker.State state = OrbitTicker.states()
            .get(player.getUniqueID());
        assertEquals(4.0F, state.absorbCap, 0.0F);
        assertEquals(1.0F, OrbitTicker.absorb(player), 0.0F);
        assertEquals(250000 - OrbitTicker.FE_ABSORB, StellarGear.energy(formation));

        player.ticksExisted = 30;
        OrbitTicker.tickPlayer(player);
        assertEquals(2.0F, OrbitTicker.absorb(player), 0.0F);
        assertEquals(250000 - 2 * OrbitTicker.FE_ABSORB, StellarGear.energy(formation));

        world = OrbitTestWorld.create();
        player = world.playerMP("both", 0.0D, 64.0D, 0.0D);
        formation = holdFormationRoles(2, 2, 2, 2, 4, 4);
        player.ticksExisted = 20;
        OrbitTicker.tickPlayer(player);
        state = OrbitTicker.states()
            .get(player.getUniqueID());
        assertEquals(8.0F, state.absorbCap, 0.0F);
        assertEquals(1.0F, OrbitTicker.absorb(player), 0.0F);
    }

    @Test
    void wardAbsorbsDamageAndIsBypassedByOutOfWorld() {
        holdFormationRoles(2, 2, 2, 2);
        player.ticksExisted = 20;
        OrbitTicker.tickPlayer(player);
        assertEquals(1.0F, OrbitTicker.absorb(player), 0.0F);

        LivingHurtEvent hurt = hurt(player, DamageSource.generic, 3.5F);
        OrbitTicker.onHurt(hurt);
        assertEquals(2.5F, hurt.ammount, 1.0E-5F);
        assertFalse(hurt.isCanceled());
        assertEquals(0.0F, OrbitTicker.absorb(player), 0.0F);

        player.ticksExisted = 30;
        OrbitTicker.tickPlayer(player);
        assertEquals(1.0F, OrbitTicker.absorb(player), 0.0F);
        LivingHurtEvent small = hurt(player, DamageSource.generic, 0.5F);
        OrbitTicker.onHurt(small);
        assertTrue(small.isCanceled());
        assertEquals(0.5F, OrbitTicker.absorb(player), 0.0F);
        assertTrue(small.ammount <= 0.0F);

        LivingHurtEvent voidHit = hurt(player, DamageSource.outOfWorld, 2.0F);
        OrbitTicker.onHurt(voidHit);
        assertEquals(2.0F, voidHit.ammount, 0.0F);
        assertEquals(0.5F, OrbitTicker.absorb(player), 0.0F);
    }

    @Test
    void shieldCatchesHostileProjectilesWithCooldownAndCombo() {
        ItemStack formation = holdFormation(OrbitRole.SHIELD);
        player.ticksExisted = 1;
        OrbitTicker.tickPlayer(player);
        OrbitTestWorld.TestZombie shooter = world.zombie(4.0D, 64.0D, 0.0D);
        EntityArrow arrow = arrow(shooter);
        LivingAttackEvent attack = attack(player, DamageSource.causeArrowDamage(arrow, shooter), 4.0F);
        OrbitTicker.onAttack(attack);
        assertTrue(attack.isCanceled());
        assertTrue(arrow.isDead);
        assertEquals(250000 - OrbitTicker.FE_SHIELD_BLOCK, StellarGear.energy(formation));
        OrbitTicker.State state = OrbitTicker.states()
            .get(player.getUniqueID());
        assertEquals(world.time + 160L, state.shieldReady);

        EntityArrow second = arrow(shooter);
        LivingAttackEvent blockedByCooldown = attack(player, DamageSource.causeArrowDamage(second, shooter), 4.0F);
        OrbitTicker.onAttack(blockedByCooldown);
        assertFalse(blockedByCooldown.isCanceled());
        assertFalse(second.isDead);
        assertEquals(250000 - OrbitTicker.FE_SHIELD_BLOCK, StellarGear.energy(formation));

        world.time = state.shieldReady;
        EntityArrow third = arrow(shooter);
        LivingAttackEvent afterCooldown = attack(player, DamageSource.causeArrowDamage(third, shooter), 4.0F);
        OrbitTicker.onAttack(afterCooldown);
        assertTrue(afterCooldown.isCanceled());
        assertTrue(third.isDead);
        assertEquals(250000 - 2 * OrbitTicker.FE_SHIELD_BLOCK, StellarGear.energy(formation));
    }

    @Test
    void shieldIgnoresOwnProjectilesAndUsesTheHealerComboCooldown() {
        ItemStack formation = holdFormationRoles(2, 4, -1, -1);
        player.ticksExisted = 1;
        OrbitTicker.tickPlayer(player);
        OrbitTicker.State state = OrbitTicker.states()
            .get(player.getUniqueID());
        assertEquals(1.0F, state.shield, 0.0F);
        assertTrue(state.shieldCombo);

        EntityArrow own = new EntityArrow(world, 2.0D, 65.0D, 2.0D);
        own.shootingEntity = player;
        LivingAttackEvent ownHit = attack(player, DamageSource.causeArrowDamage(own, player), 4.0F);
        OrbitTicker.onAttack(ownHit);
        assertFalse(ownHit.isCanceled());
        assertFalse(own.isDead);
        assertEquals(250000, StellarGear.energy(formation));

        OrbitTestWorld.TestZombie shooter = world.zombie(4.0D, 64.0D, 0.0D);
        EntityArrow arrow = arrow(shooter);
        LivingAttackEvent hit = attack(player, DamageSource.causeArrowDamage(arrow, shooter), 4.0F);
        OrbitTicker.onAttack(hit);
        assertTrue(hit.isCanceled());
        assertEquals(world.time + OrbitRole.shieldCooldown(1.0F, true), state.shieldReady);

        OrbitTicker.State saved = OrbitTicker.states()
            .get(player.getUniqueID());
        StellarGear.setEnergy(formation, OrbitTicker.FE_SHIELD_BLOCK - 1);
        world.time = saved.shieldReady;
        EntityArrow poor = arrow(shooter);
        LivingAttackEvent noEnergy = attack(player, DamageSource.causeArrowDamage(poor, shooter), 4.0F);
        OrbitTicker.onAttack(noEnergy);
        assertFalse(noEnergy.isCanceled());
        assertEquals(OrbitTicker.FE_SHIELD_BLOCK - 1, StellarGear.energy(formation));
    }

    @Test
    void lanternPlacesLightGlowsEnemiesAndStopsSpawns() {
        ItemStack formation = holdFormation(OrbitRole.LIGHT);
        OrbitTestWorld.TestZombie near = world.zombie(3.0D, 64.0D, 0.0D);
        OrbitTestWorld.TestZombie far = world.zombie(20.0D, 64.0D, 0.0D);
        player.ticksExisted = 40;
        OrbitTicker.tickPlayer(player);
        assertEquals(250000 - OrbitTicker.FE_LIGHT - OrbitTicker.FE_GLOW, StellarGear.energy(formation));
        assertTrue(world.getBlock(0, 65, 0) == OrbitTestWorld.ORBIT_LIGHT);
        assertEquals(OrbitRole.lightLevel(1.0F), world.getBlockMetadata(0, 65, 0));
        assertTrue(OrbitGlow.glowing(near));
        assertFalse(OrbitGlow.glowing(far));
        assertTrue(OrbitTicker.lightsHere(world, 0, 65, 0));
        assertFalse(OrbitTicker.lightsHere(world, 2, 65, 0));
        assertEquals(
            1.0F,
            OrbitTicker.states()
                .get(player.getUniqueID()).light,
            0.0F);

        LivingSpawnEvent.CheckSpawn denied = new LivingSpawnEvent.CheckSpawn(
            world.zombie(4.0D, 64.0D, 0.0D),
            world,
            4.0F,
            64.0F,
            0.0F);
        OrbitTicker.onSpawn(denied);
        assertEquals(Event.Result.DENY, denied.getResult());

        LivingSpawnEvent.CheckSpawn farSpawn = new LivingSpawnEvent.CheckSpawn(
            world.zombie(25.0D, 64.0D, 0.0D),
            world,
            25.0F,
            64.0F,
            0.0F);
        OrbitTicker.onSpawn(farSpawn);
        assertTrue(farSpawn.getResult() != Event.Result.DENY);

        OrbitTestWorld.ORBIT_LIGHT.updateTick(world, 0, 65, 0, new Random(1L));
        assertTrue(world.getBlock(0, 65, 0) == OrbitTestWorld.ORBIT_LIGHT);
        OrbitTicker.clear();
        OrbitTestWorld.ORBIT_LIGHT.updateTick(world, 0, 65, 0, new Random(1L));
        assertFalse(world.getBlock(0, 65, 0) == OrbitTestWorld.ORBIT_LIGHT);
    }

    @Test
    void lanternDoesNotSpendLightEnergyWhenTheBlockSpotIsBlockedButStillProtects() {
        ItemStack formation = holdFormation(OrbitRole.LIGHT);
        world.set(0, 65, 0, OrbitTestWorld.STONE);
        player.ticksExisted = 10;
        OrbitTicker.tickPlayer(player);
        assertEquals(250000, StellarGear.energy(formation));
        assertEquals(
            1.0F,
            OrbitTicker.states()
                .get(player.getUniqueID()).light,
            0.0F);
        assertTrue(world.getBlock(0, 65, 0) == OrbitTestWorld.STONE);

        // Updating an existing light block can change its level without placing a new block.
        world.set(0, 65, 0, OrbitTestWorld.ORBIT_LIGHT);
        world.setBlockMetadataWithNotify(0, 65, 0, 12, 3);
        player.ticksExisted = 20;
        OrbitTicker.tickPlayer(player);
        assertEquals(11, world.getBlockMetadata(0, 65, 0));
        assertEquals(250000 - OrbitTicker.FE_LIGHT, StellarGear.energy(formation));
    }

    @Test
    void lanternWithNoEnergyStillKeepsLightingStateForSpawnProtection() {
        ItemStack formation = holdFormation(OrbitRole.LIGHT);
        StellarGear.setEnergy(formation, 0);
        player.ticksExisted = 10;
        OrbitTicker.tickPlayer(player);
        assertEquals(
            0.0F,
            OrbitTicker.states()
                .get(player.getUniqueID()).light,
            0.0F);
        assertFalse(OrbitTicker.lightsHere(world, 0, 65, 0));
    }

    @Test
    void repairRestoresOneDurabilityOfWornAndHeldItemsAtFortyEach() {
        ItemStack formation = holdFormation(OrbitRole.REPAIR);
        ItemStack armor = new ItemStack(OrbitTestWorld.TEST_SWORD);
        armor.setItemDamage(20);
        ItemStack held = new ItemStack(OrbitTestWorld.TEST_SWORD);
        held.setItemDamage(10);
        player.inventory.armorInventory[0] = armor;
        player.inventory.mainInventory[1] = held;
        player.inventory.currentItem = 1;
        player.ticksExisted = 40;
        OrbitTicker.tickPlayer(player);
        assertEquals(19, armor.getItemDamage());
        assertEquals(9, held.getItemDamage());
        assertEquals(250000 - 2 * OrbitTicker.FE_REPAIR, StellarGear.energy(formation));

        StellarGear.setEnergy(formation, OrbitTicker.FE_REPAIR + 1);
        player.ticksExisted = 80;
        OrbitTicker.tickPlayer(player);
        assertEquals(18, armor.getItemDamage());
        assertEquals(9, held.getItemDamage());
        assertEquals(1, StellarGear.energy(formation));
    }

    @Test
    void cometPaysTwentyForSpeedAndStepAndClearsThemWhenSwitchedOff() {
        ItemStack formation = holdFormation(OrbitRole.COMET);
        player.ticksExisted = 20;
        OrbitTicker.tickPlayer(player);
        assertEquals(250000 - OrbitTicker.FE_COMET, StellarGear.energy(formation));
        AttributeModifier speed = modifier();
        assertNotNull(speed);
        assertEquals(0.08D, speed.getAmount(), 1.0E-9);
        assertEquals(1, speed.getOperation());
        assertEquals(1.0F, player.stepHeight, 0.0F);
        assertEquals(0.1D * 1.08D, player.speed.getAttributeValue(), 1.0E-4D);

        OrbitFormationItem.flip(player, formation);
        player.ticksExisted = 21;
        OrbitTicker.tickPlayer(player);
        assertNull(modifier());
        assertEquals(0.5F, player.stepHeight, 0.0F);
        assertEquals(250000 - OrbitTicker.FE_COMET, StellarGear.energy(formation));
    }

    @Test
    void cometUsesTheCapAndDoesNothingWithoutEnergy() {
        ItemStack formation = holdFormationRoles(6, 6, 6, 6);
        player.ticksExisted = 20;
        OrbitTicker.tickPlayer(player);
        assertEquals(0.4D, modifier().getAmount(), 1.0E-9);
        assertEquals(1.0F, player.stepHeight, 0.0F);

        StellarGear.setEnergy(formation, 10);
        player.ticksExisted = 40;
        OrbitTicker.tickPlayer(player);
        assertNull(modifier());
        assertEquals(0.5F, player.stepHeight, 0.0F);
        assertEquals(10, StellarGear.energy(formation));
    }

    private AttributeModifier modifier() {
        for (Object each : player.speed.func_111122_c()) {
            AttributeModifier modifier = (AttributeModifier) each;
            if ("scc_orbit_comet_speed".equals(modifier.getName())) {
                return modifier;
            }
        }
        return null;
    }

    @Test
    void magicWardUsesTheConfiguredResistanceAndPaysSixtyPerHit() {
        ControllerConfig config = new ControllerConfig();
        config.setOrbitMagicResistPerStrength(10);
        config.setOrbitMagicResistCap(50);
        ControllerConfig.setGlobal(config);
        ItemStack formation = holdFormationRoles(
            OrbitRole.MAGIC.ordinal(),
            OrbitRole.MAGIC.ordinal(),
            OrbitRole.MAGIC.ordinal());
        player.ticksExisted = 1;
        OrbitTicker.tickPlayer(player);
        float power = OrbitTicker.states()
            .get(player.getUniqueID()).magic;
        assertEquals(4.4F, power, 1.0E-5F);
        LivingHurtEvent hit = hurt(player, DamageSource.magic, 10.0F);
        OrbitTicker.onHurt(hit);
        assertEquals(10.0F * (1.0F - 44.0F / 100.0F), hit.ammount, 1.0E-4F);
        assertEquals(250000 - OrbitTicker.FE_MAGIC, StellarGear.energy(formation));

        LivingHurtEvent fire = hurt(player, DamageSource.onFire, 10.0F);
        OrbitTicker.onHurt(fire);
        assertEquals(10.0F, fire.ammount, 0.0F);
        assertEquals(250000 - OrbitTicker.FE_MAGIC, StellarGear.energy(formation));

        assertTrue(OrbitTicker.isMagic(DamageSource.magic));
        assertTrue(OrbitTicker.isMagic(DamageSource.wither));
        assertTrue(OrbitTicker.isMagic(DamageSource.causeIndirectMagicDamage(player, player)));
        assertFalse(OrbitTicker.isMagic(DamageSource.onFire));

        StellarGear.setEnergy(formation, 0);
        LivingHurtEvent noPower = hurt(player, DamageSource.magic, 10.0F);
        OrbitTicker.onHurt(noPower);
        assertEquals(10.0F, noPower.ammount, 0.0F);
        assertEquals(0, StellarGear.energy(formation));
    }

    @Test
    void magicWardIsDisabledWhenTheFormationCannotPayTheSixtyAtTickTime() {
        ItemStack formation = holdFormation(OrbitRole.MAGIC);
        StellarGear.setEnergy(formation, 59);
        player.ticksExisted = 1;
        OrbitTicker.tickPlayer(player);
        assertEquals(
            0.0F,
            OrbitTicker.states()
                .get(player.getUniqueID()).magic,
            0.0F);
        LivingHurtEvent hit = hurt(player, DamageSource.magic, 10.0F);
        OrbitTicker.onHurt(hit);
        assertEquals(10.0F, hit.ammount, 0.0F);
        assertEquals(59, StellarGear.energy(formation));
    }

    @Test
    void lanternGlowMakesTheAttackDealFifteenPercentMore() {
        ItemStack formation = holdFormation(OrbitRole.LIGHT);
        player.ticksExisted = 40;
        OrbitTicker.tickPlayer(player);
        assertEquals(
            1.0F,
            OrbitTicker.states()
                .get(player.getUniqueID()).light,
            0.0F);
        OrbitTestWorld.TestZombie victim = world.zombie(3.0D, 64.0D, 0.0D);
        OrbitGlow.mark(victim, 100);
        LivingHurtEvent hit = hurt(victim, DamageSource.causePlayerDamage(player), 10.0F);
        OrbitTicker.onHurt(hit);
        assertEquals(11.5F, hit.ammount, 1.0E-5F);

        OrbitTicker.clear();
        LivingHurtEvent noLight = hurt(victim, DamageSource.causePlayerDamage(player), 10.0F);
        OrbitTicker.onHurt(noLight);
        assertEquals(10.0F, noLight.ammount, 0.0F);
    }

    @Test
    void randomTicksNeverMakeEnergyNegativeOrIncreaseIt() {
        Random random = new Random(1234567L);
        for (int seed = 0; seed < 12; seed++) {
            OrbitTicker.clear();
            world = OrbitTestWorld.create();
            player = world.playerMP("random" + seed, 0.0D, 64.0D, 0.0D);
            int[] roles = new int[4 + random.nextInt(3)];
            for (int i = 0; i < roles.length; i++) {
                roles[i] = random.nextInt(9) - 1;
            }
            ItemStack formation = holdFormationRoles(roles);
            StellarGear.setEnergy(formation, random.nextInt(10000));
            player.setHealth(5.0F + random.nextFloat() * 14.0F);
            if (random.nextBoolean()) {
                player.effects.add(new PotionEffect(Potion.poison.id, 100, 0));
            }
            if (random.nextBoolean()) {
                EntityItem item = item(
                    1.0D + random.nextDouble() * 3.0D,
                    64.0D,
                    0.0D,
                    new ItemStack(OrbitTestWorld.STONE_ITEM));
                item.age = random.nextInt(200);
            }
            if (random.nextBoolean()) {
                orb(1.0D, 64.0D, 1.0D, 3);
            }
            if (random.nextBoolean()) {
                world.zombie(2.0D + random.nextDouble() * 4.0D, 64.0D, 0.0D);
            }
            int previous = StellarGear.energy(formation);
            for (int tick = 1; tick <= 200; tick++) {
                player.ticksExisted = tick * 10;
                world.stepTime();
                OrbitTicker.tickPlayer(player);
                int now = StellarGear.energy(formation);
                assertTrue(now >= 0, "negative energy");
                assertTrue(now <= previous, "energy increased from " + previous + " to " + now);
                previous = now;
                assertNotNull(OrbitTicker.state(player));
            }
        }
    }
}
