package io.github.miguelsilvaporto.sccport.gravity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.AnimalChest;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.ContainerHorseInventory;
import net.minecraft.inventory.ContainerMerchant;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.gear.GearWirelessCharging;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;

class LassoAndStarTest {

    private GravityTestWorld world;
    private GravityTestWorld.Player player;
    private ItemStack lasso;

    @BeforeEach
    void start() {
        Gauntlet.clear();
        Gadgets.clear();
        world = GravityTestWorld.create();
        world.floor(63, 14);
        player = world.player("Ana", 0.5D, 64.0D, 0.5D);
        lasso = GravityTestWorld.full(GravityTestWorld.LASSO);
        player.hold(lasso);
    }

    @AfterEach
    void stop() {
        Gauntlet.clear();
        Gadgets.clear();
        GravityProtection.guard = GravityProtection.FORGE;
    }

    private GravityTestWorld.Cow cow() {
        GravityTestWorld.Cow cow = new GravityTestWorld.Cow(world);
        cow.setPosition(2.5D, 64.0D, 2.5D);
        cow.riches = "saddle";
        world.entities.add(cow);
        return cow;
    }

    private GravityTestWorld.Zombie zombie(float max, float now) {
        GravityTestWorld.Zombie zombie = new GravityTestWorld.Zombie(world);
        zombie.setPosition(2.5D, 64.0D, 2.5D);
        zombie.health(max, now);
        world.entities.add(zombie);
        return zombie;
    }

    private void bubbles(int slot, int count) {
        player.inventory.mainInventory[slot] = new ItemStack(GravityTestWorld.BUBBLE, count);
    }

    private int count(boolean filled) {
        int count = 0;
        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack != null && stack.getItem() == GravityTestWorld.BUBBLE && StarBubbleItem.filled(stack) == filled) {
                count += stack.stackSize;
            }
        }
        for (EntityItem item : world.all(EntityItem.class)) {
            ItemStack stack = item.getEntityItem();
            if (stack.getItem() == GravityTestWorld.BUBBLE && StarBubbleItem.filled(stack) == filled) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    private int cows() {
        return world.all(GravityTestWorld.Cow.class)
            .size();
    }

    @Test
    void aCreatureGoesInAndComesOutWithEverything() {
        bubbles(5, 1);
        GravityTestWorld.Cow cow = cow();
        cow.setCustomNameTag("Mimosa");
        cow.setHealth(7.0F);
        UUID old = cow.getUniqueID();
        assertTrue(StarLassoItem.tryCatch(player, lasso, cow));
        assertEquals(249000, StellarGear.energy(lasso));
        assertTrue(cow.isDead);
        assertEquals(0, cows());
        ItemStack bubble = player.inventory.mainInventory[5];
        assertTrue(StarBubbleItem.filled(bubble));
        assertEquals(StarBubbleItem.PASSIVE, StarBubbleItem.kind(bubble));
        assertEquals(1, bubble.getMaxStackSize());

        assertTrue(StarBubbleItem.release(bubble, player, world, 4, 63, 4, 1));
        assertFalse(StarBubbleItem.filled(bubble));
        assertEquals(16, bubble.getMaxStackSize());
        assertEquals(1, cows());
        GravityTestWorld.Cow back = world.all(GravityTestWorld.Cow.class)
            .get(0);
        assertEquals("saddle", back.riches);
        assertEquals("Mimosa", back.getCustomNameTag());
        assertEquals(7.0F, back.getHealth());
        assertEquals(64.0D, back.posY);
        assertEquals(4.5D, back.posX);
        assertNotEquals(old, back.getUniqueID());
    }

    @Test
    void aBubbleReleasedInAnotherDimensionGivesTheNewOne() {
        bubbles(5, 1);
        GravityTestWorld.Cow cow = cow();
        assertTrue(StarLassoItem.tryCatch(player, lasso, cow));
        ItemStack bubble = player.inventory.mainInventory[5];
        world.provider.dimensionId = -1;
        assertTrue(StarBubbleItem.release(bubble, player, world, 4, 63, 4, 1));
        GravityTestWorld.Cow back = world.all(GravityTestWorld.Cow.class)
            .get(0);
        assertEquals(-1, back.dimension);
    }

    @Test
    void hostileCreaturesMustBeSmallAndWeakAndCostMore() {
        bubbles(5, 2);
        assertEquals("scc.lasso.no.big", StarLassoItem.refusal(player, zombie(41.0F, 1.0F)));
        assertEquals("scc.lasso.no.healthy", StarLassoItem.refusal(player, zombie(20.0F, 10.5F)));
        assertNull(StarLassoItem.refusal(player, zombie(20.0F, 10.0F)));
        assertEquals("scc.lasso.no.big", StarLassoItem.refusal(player, cow().health(101.0F, 1.0F)));
        assertEquals("scc.lasso.no.kind", StarLassoItem.refusal(player, world.player("Rui", 1, 64, 1)));
        assertTrue(StarLassoItem.tryCatch(player, lasso, zombie(20.0F, 9.0F)));
        assertEquals(245000, StellarGear.energy(lasso));
    }

    @Test
    void withoutBubblePowerOrPermissionNothingHappens() {
        GravityTestWorld.Cow cow = cow();
        assertFalse(StarLassoItem.tryCatch(player, lasso, cow));
        bubbles(5, 1);
        StellarGear.setEnergy(lasso, 999);
        assertFalse(StarLassoItem.tryCatch(player, lasso, cow));
        assertEquals(999, StellarGear.energy(lasso));
        StellarGear.setEnergy(lasso, 5000);
        forbid();
        assertFalse(StarLassoItem.tryCatch(player, lasso, cow));
        GravityProtection.guard = GravityProtection.FORGE;
        assertEquals(1, cows());
        assertEquals(1, count(false));
        assertEquals(5000, StellarGear.energy(lasso));
        assertTrue(StarLassoItem.tryCatch(player, lasso, cow));
        assertFalse(StarLassoItem.tryCatch(player, lasso, cow()), "twenty ticks pause");
    }

    private static void forbid() {
        GravityProtection.guard = new GravityProtection.Guard() {

            @Override
            public boolean allowsPlacing(EntityPlayer who, World where, int x, int y, int z) {
                return false;
            }

            @Override
            public boolean allowsBreaking(EntityPlayer who, World where, int x, int y, int z, Block block, int meta) {
                return false;
            }
        };
    }

    @Test
    void aFullInventoryPutsTheBubbleOnTheGround() {
        for (int i = 1; i < 36; i++) {
            player.inventory.mainInventory[i] = new ItemStack(GravityTestWorld.LOOT, 64);
        }
        bubbles(5, 3);
        world.refuseSpawn = true;
        assertFalse(StarLassoItem.tryCatch(player, lasso, cow()));
        assertEquals(1, cows(), "no place for the bubble, so it stays free");
        assertEquals(3, count(false));
        assertEquals(250000, StellarGear.energy(lasso));
        world.refuseSpawn = false;
        assertTrue(
            StarLassoItem.tryCatch(
                player,
                lasso,
                world.all(GravityTestWorld.Cow.class)
                    .get(0)));
        assertEquals(0, cows());
        assertEquals(2, count(false));
        assertEquals(1, count(true));
    }

    private Container ownInventory(GravityTestWorld.Player owner) {
        Container inventory = new Container() {

            @Override
            public boolean canInteractWith(EntityPlayer player) {
                return true;
            }
        };
        owner.inventoryContainer = inventory;
        return inventory;
    }

    private EntityVillager villager(double x, double z) {
        EntityVillager villager = new EntityVillager(world);
        villager.setPosition(x, 64.0D, z);
        world.entities.add(villager);
        return villager;
    }

    @Test
    void catchingAVillagerClosesItsTradeWindow() {
        bubbles(5, 1);
        EntityVillager villager = villager(2.5D, 2.5D);
        GravityTestWorld.Player trader = world.player("Rui", 1.5D, 64.0D, 0.5D);
        Container inventory = ownInventory(trader);
        villager.setCustomer(trader);
        trader.openContainer = new ContainerMerchant(trader.inventory, villager, world);
        assertTrue(StarLassoItem.tryCatch(player, lasso, villager));
        assertSame(inventory, trader.openContainer, "the trade window of the caught villager closes");
    }

    @Test
    void catchingAHorseClosesItsChest() {
        bubbles(5, 1);
        EntityHorse horse = new EntityHorse(world);
        horse.setPosition(2.5D, 64.0D, 2.5D);
        horse.setChested(true);
        world.entities.add(horse);
        GravityTestWorld.Player rider = world.player("Rui", 1.5D, 64.0D, 0.5D);
        Container inventory = ownInventory(rider);
        rider.openContainer = new ContainerHorseInventory(rider.inventory, new AnimalChest("HorseChest", 17), horse);
        assertTrue(StarLassoItem.tryCatch(player, lasso, horse));
        assertSame(inventory, rider.openContainer, "the chest window of the caught horse closes");
    }

    @Test
    void aForeignContainerWithTheCreatureInAPrivateFieldCloses() {
        bubbles(5, 1);
        GravityTestWorld.Cow cow = cow();
        GravityTestWorld.Player other = world.player("Rui", 1.5D, 64.0D, 0.5D);
        Container inventory = ownInventory(other);
        other.openContainer = new HoldsCreature(cow);
        GravityTestWorld.Player nested = world.player("Sol", 1.5D, 64.0D, 1.5D);
        Container nestedInventory = ownInventory(nested);
        nested.openContainer = new HoldsCreatureIndirectly(cow);
        assertTrue(StarLassoItem.tryCatch(player, lasso, cow));
        assertSame(inventory, other.openContainer, "a foreign container holding the creature closes");
        assertSame(nestedInventory, nested.openContainer, "and one that holds it one field deeper");
    }

    @Test
    void catchingACreatureLeavesAChestOpen() {
        bubbles(5, 1);
        GravityTestWorld.Cow cow = cow();
        GravityTestWorld.Player other = world.player("Rui", 1.5D, 64.0D, 0.5D);
        ownInventory(other);
        Container chest = new ContainerChest(other.inventory, new InventoryBasic("Chest", false, 27));
        other.openContainer = chest;
        assertTrue(StarLassoItem.tryCatch(player, lasso, cow));
        assertSame(chest, other.openContainer, "a chest has nothing of the creature");
    }

    @Test
    void catchingACreatureLeavesOurTerminalOpen() {
        bubbles(5, 1);
        GravityTestWorld.Cow cow = cow();
        GravityTestWorld.Player other = world.player("Rui", 1.5D, 64.0D, 0.5D);
        ownInventory(other);
        ContainerTerminal terminal = new ContainerTerminal(other, world, 0, 63, 0, false);
        other.openContainer = terminal;
        assertTrue(StarLassoItem.tryCatch(player, lasso, cow));
        assertSame(terminal, other.openContainer, "the terminal belongs to no creature");
    }

    @Test
    void catchingAVillagerLeavesAnotherVillagersWindowOpen() {
        bubbles(5, 1);
        EntityVillager caught = villager(2.5D, 2.5D);
        EntityVillager otherVillager = villager(5.5D, 5.5D);
        GravityTestWorld.Player other = world.player("Rui", 1.5D, 64.0D, 0.5D);
        ownInventory(other);
        otherVillager.setCustomer(other);
        Container trade = new ContainerMerchant(other.inventory, otherVillager, world);
        other.openContainer = trade;
        assertTrue(StarLassoItem.tryCatch(player, lasso, caught));
        assertSame(trade, other.openContainer, "a second villager's trade window stays open");
    }

    private static final class HoldsCreature extends Container {

        @SuppressWarnings("unused")
        private final Entity creature;

        HoldsCreature(Entity creature) {
            this.creature = creature;
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }

    private static final class HoldsCreatureIndirectly extends Container {

        @SuppressWarnings("unused")
        private final CreatureHolder holder;

        HoldsCreatureIndirectly(Entity creature) {
            this.holder = new CreatureHolder(creature);
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }

    private static final class CreatureHolder {

        @SuppressWarnings("unused")
        private final Entity creature;

        CreatureHolder(Entity creature) {
            this.creature = creature;
        }
    }

    @Test
    void aCreatureThatCannotComeBackIsNotCaught() {
        bubbles(5, 1);
        GravityTestWorld.Cow unknown = new GravityTestWorld.Cow(world) {};
        GravityTestWorld.Cow[] both = { unknown, new GravityTestWorld.Homeless(world, 1) };
        for (GravityTestWorld.Cow each : both) {
            each.setPosition(2.5D, 64.0D, 2.5D);
            world.entities.add(each);
            assertFalse(StarLassoItem.tryCatch(player, lasso, each));
            assertFalse(each.isDead);
            assertEquals(1, count(false));
            assertEquals(250000, StellarGear.energy(lasso));
        }
    }

    @Test
    void theBubbleStaysFullWhenTheCreatureCannotStay() {
        bubbles(5, 1);
        assertTrue(StarLassoItem.tryCatch(player, lasso, zombie(20.0F, 5.0F)));
        ItemStack bubble = player.inventory.mainInventory[5];
        world.difficultySetting = EnumDifficulty.PEACEFUL;
        assertFalse(StarBubbleItem.release(bubble, player, world, 4, 63, 4, 1), "it would vanish at once");
        world.difficultySetting = EnumDifficulty.NORMAL;
        world.refuseSpawn = true;
        assertFalse(StarBubbleItem.release(bubble, player, world, 4, 63, 4, 1));
        world.refuseSpawn = false;
        forbid();
        assertFalse(StarBubbleItem.release(bubble, player, world, 4, 63, 4, 1));
        GravityProtection.guard = GravityProtection.FORGE;
        world.set(4, 65, 4, GravityTestWorld.STONE);
        assertFalse(StarBubbleItem.release(bubble, player, world, 4, 63, 4, 1), "head in a wall");
        assertTrue(StarBubbleItem.filled(bubble));
        assertEquals(0, cows());
        world.setBlockToAir(4, 65, 4);
        assertTrue(StarBubbleItem.release(bubble, player, world, 4, 63, 4, 1));
        assertEquals(1, cows());
    }

    @Test
    void randomCatchingNeverLosesOrDoublesACreature() {
        Random random = new Random(99L);
        bubbles(5, 6);
        for (int i = 0; i < 5; i++) {
            cow();
        }
        int caught = 0;
        for (int step = 0; step < 3000; step++) {
            world.time += random.nextInt(30);
            world.refuseSpawn = random.nextInt(4) == 0;
            StellarGear.setEnergy(lasso, random.nextInt(5) == 0 ? 10 : 250000);
            if (random.nextBoolean() && cows() > 0) {
                caught += StarLassoItem.tryCatch(
                    player,
                    lasso,
                    world.all(GravityTestWorld.Cow.class)
                        .get(0)) ? 1 : 0;
            } else {
                int slot = random.nextInt(36);
                ItemStack stack = player.inventory.mainInventory[slot];
                if (stack != null && stack.getItem() == GravityTestWorld.BUBBLE && StarBubbleItem.filled(stack)) {
                    StarBubbleItem.release(stack, player, world, 4, 63, 4, 1);
                }
            }
            assertEquals(5, cows() + count(true), "creatures at step " + step);
            assertEquals(6, count(true) + count(false), "bubbles at step " + step);
        }
        assertTrue(caught > 50, "only " + caught);
    }

    private LittleStarEntity star() {
        LittleStarEntity star = new LittleStarEntity(world);
        star.setOwner(player.id.toString());
        star.setPosition(1.5D, 65.0D, 1.5D);
        world.entities.add(star);
        return star;
    }

    @Test
    void theStarGivesWhatFitsAndLeavesTheRest() {
        LittleStarEntity star = star();
        for (int i = 1; i < 36; i++) {
            player.inventory.mainInventory[i] = new ItemStack(GravityTestWorld.STONE_ITEM, 64);
        }
        player.inventory.mainInventory[7] = new ItemStack(GravityTestWorld.LOOT, 60);
        EntityItem item = new EntityItem(world, 1.5D, 65.0D, 1.5D, new ItemStack(GravityTestWorld.LOOT, 10));
        world.entities.add(item);
        assertEquals(4, star.give(item, player));
        assertEquals(64, player.inventory.mainInventory[7].stackSize);
        assertEquals(6, item.getEntityItem().stackSize);
        assertEquals(0, star.give(item, player));
        player.capabilities.isCreativeMode = true;
        assertEquals(0, star.give(item, player), "creative mode would swallow it");
        assertEquals(6, item.getEntityItem().stackSize);
        player.inventory.mainInventory[8] = null;
        assertEquals(6, star.give(item, player));
        assertTrue(item.isDead);
        assertEquals(6, player.inventory.mainInventory[8].stackSize);
    }

    @Test
    void theStarLeavesForeignFreshAndHeldItemsAlone() {
        EntityItem item = new EntityItem(world, 1.5D, 65.0D, 1.5D, new ItemStack(GravityTestWorld.LOOT, 1));
        assertTrue(LittleStarEntity.wants(item, player));
        item.func_145799_b("Ana");
        assertFalse(LittleStarEntity.wants(item, player), "just thrown away by its owner");
        item.age = 100;
        assertTrue(LittleStarEntity.wants(item, player));
        item.func_145797_a("Rui");
        assertFalse(LittleStarEntity.wants(item, player), "meant for somebody else");
        item.func_145797_a("Ana");
        assertTrue(LittleStarEntity.wants(item, player));
        item.delayBeforeCanPickup = 3;
        assertFalse(LittleStarEntity.wants(item, player));
    }

    @Test
    void theStarCannotBeHurtAndAlwaysComesBackAsOneItem() {
        LittleStarEntity star = star();
        assertFalse(star.attackEntityFrom(DamageSource.lava, 50.0F));
        assertEquals(20.0F, star.getHealth());
        player.hold(null);
        star.interact(player);
        assertTrue(star.sitting());
        GravityTestWorld.Player other = world.player("Rui", 1.5D, 64.0D, 0.5D);
        other.sneaking = true;
        star.interact(other);
        assertFalse(star.isDead, "only its owner takes it");
        star.setCustomNameTag("Sol");
        player.sneaking = true;
        star.interact(player);
        assertTrue(star.isDead);
        ItemStack item = player.inventory.getCurrentItem();
        assertEquals(GravityTestWorld.STAR, item.getItem());
        assertEquals("Sol", item.getDisplayName());
        player.hold(null);
        star.interact(player);
        assertNull(player.inventory.getCurrentItem(), "a second click in the same moment");
    }

    @Test
    void theStarIsSavedWithOwnerAndSeat() {
        star().setSitting(true);
        world.reload();
        LittleStarEntity read = world.all(LittleStarEntity.class)
            .get(0);
        assertTrue(read.sitting());
        assertEquals(player, read.ownerPlayer());
        assertTrue(Gadgets.ownedByOther(world.player("Rui", 1, 64, 1), read));
        assertFalse(Gadgets.ownedByOther(player, read));
    }

    private static MovingObjectPosition blockHit(int x, int y, int z, double hitX, double hitY, double hitZ) {
        return new MovingObjectPosition(x, y, z, 1, Vec3.createVectorHelper(hitX, hitY, hitZ));
    }

    private static void allowPlacing() {
        GravityProtection.guard = new GravityProtection.Guard() {

            @Override
            public boolean allowsPlacing(EntityPlayer who, World where, int x, int y, int z) {
                return true;
            }

            @Override
            public boolean allowsBreaking(EntityPlayer who, World where, int x, int y, int z, Block block, int meta) {
                return true;
            }
        };
    }

    @Test
    void aGrenadeWithoutAThrowerNeverOpensInAClaim() {
        forbid();
        GravityGrenadeEntity grenade = new GravityGrenadeEntity(world);
        grenade.setPosition(0.5D, 65.0D, 5.5D);
        world.entities.add(grenade);
        grenade.onImpact(blockHit(0, 64, 5, 0.5D, 65.0D, 5.5D));
        assertTrue(grenade.isDead, "an unknown thrower is refused, not trusted");
        assertEquals(0, grenade.well());
    }

    @Test
    void aGrenadeRemembersItsThrowerWhenHeIsGone() {
        GravityTestWorld.Player owner = world.player("Owner", 0.5D, 64.0D, 0.5D);
        GravityGrenadeEntity thrown = new GravityGrenadeEntity(world, owner);
        NBTTagCompound tag = new NBTTagCompound();
        thrown.writeEntityToNBT(tag);
        world.entities.remove(owner);
        world.playerEntities.remove(owner);
        forbid();
        GravityGrenadeEntity denied = new GravityGrenadeEntity(world);
        denied.readEntityFromNBT(tag);
        denied.setPosition(0.5D, 65.0D, 5.5D);
        denied.onImpact(blockHit(0, 64, 5, 0.5D, 65.0D, 5.5D));
        assertTrue(denied.isDead, "the owner saved in the item still asks for protection");
        assertEquals(0, denied.well());
        allowPlacing();
        GravityGrenadeEntity allowed = new GravityGrenadeEntity(world);
        allowed.readEntityFromNBT(tag);
        allowed.setPosition(0.5D, 65.0D, 5.5D);
        allowed.onImpact(blockHit(0, 64, 5, 0.5D, 65.0D, 5.5D));
        assertFalse(allowed.isDead);
        assertEquals(1, allowed.well());
    }

    @Test
    void theGrenadeLeavesCreaturesInsideAnotherClaimAlone() {
        GravityProtection.guard = new GravityProtection.Guard() {

            @Override
            public boolean allowsPlacing(EntityPlayer who, World where, int x, int y, int z) {
                return x < 4;
            }

            @Override
            public boolean allowsBreaking(EntityPlayer who, World where, int x, int y, int z, Block block, int meta) {
                return true;
            }
        };
        GravityGrenadeEntity grenade = new GravityGrenadeEntity(world, player);
        grenade.setPosition(2.5D, 65.0D, 2.5D);
        world.entities.add(grenade);
        GravityTestWorld.Cow inside = cow();
        inside.setPosition(5.5D, 64.0D, 2.5D);
        GravityTestWorld.Cow outside = new GravityTestWorld.Cow(world);
        outside.setPosition(0.5D, 64.0D, 2.5D);
        world.entities.add(outside);
        grenade.onImpact(blockHit(2, 64, 2, 2.5D, 65.0D, 2.5D));
        assertEquals(1, grenade.well());
        grenade.onUpdate();
        assertEquals(0.0D, inside.motionX, 0.001D, "the cow stays in the claim");
        assertTrue(outside.motionX > 0.1D, "the cow outside is pulled");
    }

    @Test
    void theStarLeavesItemsInsideAnotherClaimAlone() {
        star();
        EntityItem inside = new EntityItem(world, 2.5D, 65.0D, 2.5D, new ItemStack(GravityTestWorld.LOOT, 1));
        world.entities.add(inside);
        GravityProtection.guard = new GravityProtection.Guard() {

            @Override
            public boolean allowsPlacing(EntityPlayer who, World where, int x, int y, int z) {
                return x < 2;
            }

            @Override
            public boolean allowsBreaking(EntityPlayer who, World where, int x, int y, int z, Block block, int meta) {
                return true;
            }
        };
        assertFalse(LittleStarEntity.wants(inside, player), "inside a claim");
        EntityItem outside = new EntityItem(world, 1.5D, 65.0D, 0.5D, new ItemStack(GravityTestWorld.LOOT, 1));
        world.entities.add(outside);
        assertTrue(LittleStarEntity.wants(outside, player));
    }

    @Test
    void theGrenadePullsForThreeSecondsAndHurtsNobody() {
        GravityGrenadeEntity grenade = new GravityGrenadeEntity(world, player);
        grenade.setPosition(0.5D, 65.0D, 5.5D);
        world.entities.add(grenade);
        GravityTestWorld.Cow cow = cow();
        cow.setPosition(0.5D, 64.0D, 9.0D);
        cow.fallDistance = 9.0F;
        LittleStarEntity star = star();
        star.setPosition(1.5D, 65.0D, 5.5D);
        star.motionX = 0.0D;
        grenade.onImpact(new MovingObjectPosition(cow));
        assertEquals(1, grenade.well());
        grenade.onUpdate();
        assertTrue(cow.motionZ < -0.2D && cow.motionZ >= -0.42D, "pull " + cow.motionZ);
        assertEquals(0.0F, cow.fallDistance);
        assertEquals(20.0F, cow.getHealth());
        assertEquals(0.0D, star.motionX, "pets are left alone");
        int ticks = 1;
        while (!grenade.isDead && ticks < 100) {
            grenade.onUpdate();
            ticks++;
        }
        assertEquals(Gadgets.GRENADE_TICKS + 1, ticks);
    }

    @Test
    void theCooldownNeverTakesAGrenadeAway() {
        player.hold(new ItemStack(GravityTestWorld.GRENADE, 3));
        ItemStack stack = player.inventory.getCurrentItem();
        player.setPosition(0.5D, 64.0D, 0.5D);
        GravityTestWorld.GRENADE.onItemRightClick(stack, world, player);
        GravityTestWorld.GRENADE.onItemRightClick(stack, world, player);
        assertEquals(2, stack.stackSize);
        assertEquals(
            1,
            world.all(GravityGrenadeEntity.class)
                .size());
        world.time += 10;
        world.refuseSpawn = true;
        GravityTestWorld.GRENADE.onItemRightClick(stack, world, player);
        assertEquals(2, stack.stackSize);
    }

    @Test
    void gadgetsChargeLikeGearButAreNoGear() {
        ItemStack stack = new ItemStack(GravityTestWorld.LASSO);
        assertFalse(StellarGear.isGear(stack), "no tiers, no Star Anvil");
        assertEquals(20000, GravityTestWorld.LASSO.receiveEnergy(stack, 999999, false));
        assertEquals(20000, StellarGear.energy(stack));
        assertEquals(0, GravityTestWorld.LASSO.extractEnergy(stack, 100, false));
        int charged = GearWirelessCharging
            .chargePass(java.util.Arrays.asList(stack), new GearWirelessCharging.EnergyDraw() {

                @Override
                public long draw(long amount, boolean simulate) {
                    return amount;
                }
            });
        assertEquals(2500, charged);
        assertEquals(22500, StellarGear.energy(stack));
    }
}
