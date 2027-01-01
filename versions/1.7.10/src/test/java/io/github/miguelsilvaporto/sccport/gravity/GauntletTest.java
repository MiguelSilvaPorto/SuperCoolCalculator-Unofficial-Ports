package io.github.miguelsilvaporto.sccport.gravity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.gear.StellarGear;

class GauntletTest {

    private GravityTestWorld world;
    private GravityTestWorld.Player player;
    private ItemStack glove;

    @BeforeEach
    void start() {
        Gauntlet.clear();
        Gadgets.clear();
        world = GravityTestWorld.create();
        world.floor(63, 14);
        player = world.player("Ana", 0.5D, 64.0D, 0.5D);
        glove = GravityTestWorld.full(GravityTestWorld.GAUNTLET);
        player.hold(glove);
    }

    @AfterEach
    void stop() {
        Gauntlet.clear();
        Gadgets.clear();
        GravityProtection.guard = GravityProtection.FORGE;
    }

    private GravityTestWorld.Cow cow() {
        GravityTestWorld.Cow cow = new GravityTestWorld.Cow(world);
        cow.setPosition(0.5D, 64.0D, 3.5D);
        cow.riches = "gold";
        world.entities.add(cow);
        return cow;
    }

    private EntityItem loot(int count) {
        EntityItem item = new EntityItem(world, 0.5D, 64.5D, 3.5D, new ItemStack(GravityTestWorld.LOOT, count));
        world.entities.add(item);
        return item;
    }

    /** Every form a block can have: placed, carried or lying as an item. */
    private int dirt() {
        return world.placed(GravityTestWorld.DIRT) + world.all(LiftedBlockEntity.class)
            .size() + world.lying(GravityTestWorld.DIRT_ITEM);
    }

    private boolean liftDirt() {
        world.set(0, 64, 3, GravityTestWorld.DIRT);
        return Gauntlet.liftBlock(player, glove, 0, 64, 3);
    }

    private void run(int ticks) {
        for (int i = 0; i < ticks; i++) {
            world.step();
        }
    }

    private static void guard(final boolean place, final boolean dig) {
        GravityProtection.guard = new GravityProtection.Guard() {

            @Override
            public boolean allowsPlacing(EntityPlayer who, World where, int x, int y, int z) {
                return place;
            }

            @Override
            public boolean allowsBreaking(EntityPlayer who, World where, int x, int y, int z, Block block, int meta) {
                return dig;
            }
        };
    }

    @Test
    void aBlockIsLiftedHeldThrownAndPlacedOnce() {
        world.setBlock(0, 64, 3, GravityTestWorld.DIRT, 5, 3);
        assertTrue(Gauntlet.liftBlock(player, glove, 0, 64, 3));
        assertEquals(249500, StellarGear.energy(glove));
        assertSame(GravityTestWorld.AIR, world.getBlock(0, 64, 3));
        LiftedBlockEntity block = world.all(LiftedBlockEntity.class)
            .get(0);
        run(20);
        assertEquals(1, dirt());
        assertEquals(64.0D + 1.62D - 0.49D, block.posY, 0.001D, "in front of the eyes");
        assertEquals(0.5D + 2.6D + 0.49D, block.posZ, 0.001D);
        assertEquals(249500 - 100, StellarGear.energy(glove), "5 FE per tick");
        Gauntlet.use(player, glove);
        assertFalse(Gauntlet.holding(player));
        run(200);
        assertEquals(1, world.placed(GravityTestWorld.DIRT));
        assertEquals(1, dirt());
        int metas = 0;
        for (int z = -14; z <= 14; z++) {
            metas += world.getBlock(0, 64, z) == GravityTestWorld.DIRT ? world.getBlockMetadata(0, 64, z) : 0;
        }
        assertEquals(5, metas, "the kind of the block is kept");
    }

    @Test
    void onlyLooseBlocksWithoutContents() {
        assertTrue(Gauntlet.loose(world, 0, 64, 3, GravityTestWorld.DIRT, 0));
        assertTrue(Gauntlet.loose(world, 0, 64, 3, GravityTestWorld.SAND, 0), "falls, however hard it is");
        assertFalse(Gauntlet.loose(world, 0, 64, 3, GravityTestWorld.STONE, 0));
        assertFalse(Gauntlet.loose(world, 0, 64, 3, GravityTestWorld.BEDROCK, 0));
        assertFalse(Gauntlet.loose(world, 0, 64, 3, GravityTestWorld.CHEST, 0));
        world.lift(0, 64, 3);
        assertFalse(Gauntlet.loose(world, 0, 64, 3, GravityTestWorld.DIRT, 0), "a tile entity nobody announced");
        world.set(0, 64, 3, GravityTestWorld.NOTHING_LEFT);
        assertFalse(Gauntlet.liftBlock(player, glove, 0, 64, 3), "it would vanish when it cannot be placed");
        assertEquals(1, world.placed(GravityTestWorld.NOTHING_LEFT));
        assertEquals(250000, StellarGear.energy(glove));
    }

    @Test
    void aRefusedSpawnOrAProtectedPlaceChangesNothing() {
        world.refuseSpawn = true;
        assertFalse(liftDirt());
        assertEquals(1, world.placed(GravityTestWorld.DIRT));
        world.refuseSpawn = false;
        guard(true, false);
        assertFalse(liftDirt());
        guard(false, true);
        GravityTestWorld.Cow cow = cow();
        assertFalse(Gauntlet.lift(player, glove, cow));
        assertFalse(Gauntlet.holding(player));
        assertEquals(1, dirt());
        assertEquals(250000, StellarGear.energy(glove));
    }

    @Test
    void aThrownBlockDropsAtTheBorderOfAClaim() {
        assertTrue(liftDirt());
        run(5);
        guard(false, true);
        Gauntlet.use(player, glove);
        run(100);
        assertEquals(0, world.placed(GravityTestWorld.DIRT));
        assertEquals(1, world.lying(GravityTestWorld.DIRT_ITEM));
        assertEquals(1, dirt());
    }

    @Test
    void aLiftedBlockDropsAsWhenBrokenByHand() {
        world.setBlock(0, 64, 3, GravityTestWorld.THREE, 2, 3);
        assertTrue(Gauntlet.liftBlock(player, glove, 0, 64, 3));
        run(5);
        guard(false, true);
        Gauntlet.use(player, glove);
        run(100);
        assertEquals(0, world.placed(GravityTestWorld.THREE));
        assertEquals(3, world.lying(GravityTestWorld.LOOT), "all three drops appear, not one other item");
    }

    @Test
    void aFullPlaceGivesTheItem() {
        LiftedBlockEntity block = new LiftedBlockEntity(
            world,
            3,
            64,
            3,
            GravityTestWorld.DIRT,
            0,
            java.util.Arrays.asList(new ItemStack(GravityTestWorld.DIRT_ITEM)),
            player);
        world.entities.add(block);
        // Lands on something lower than a whole block, whose place is taken.
        world.set(3, 64, 3, GravityTestWorld.STONE);
        GravityTestWorld.STONE.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.5F, 1.0F);
        try {
            block.setPosition(3.5D, 65.0D, 3.5D);
            run(60);
        } finally {
            GravityTestWorld.STONE.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }
        assertEquals(1, world.lying(GravityTestWorld.DIRT_ITEM));
        assertEquals(1, dirt());
    }

    private LiftedBlockEntity falling(double x, double y, double z) {
        LiftedBlockEntity block = new LiftedBlockEntity(
            world,
            0,
            64,
            0,
            GravityTestWorld.DIRT,
            0,
            java.util.Arrays.asList(new ItemStack(GravityTestWorld.DIRT_ITEM)),
            player);
        block.setPosition(x, y, z);
        world.entities.add(block);
        return block;
    }

    @Test
    void aBlockThatMeetsAWholeBlockWithItsEdgeSettlesOnIt() {
        world.set(3, 64, 3, GravityTestWorld.STONE);
        falling(4.2D, 67.0D, 3.5D);
        run(60);
        assertSame(GravityTestWorld.DIRT, world.getBlock(3, 65, 3));
        assertEquals(1, dirt());
    }

    @Test
    void withoutRoomOnTopItSlipsDownBeside() {
        GravityTestWorld.BEDROCK.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.5F, 1.0F);
        try {
            world.set(3, 64, 3, GravityTestWorld.STONE);
            world.set(3, 65, 3, GravityTestWorld.BEDROCK);
            falling(4.2D, 68.0D, 3.5D);
            run(80);
        } finally {
            GravityTestWorld.BEDROCK.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }
        assertSame(GravityTestWorld.DIRT, world.getBlock(4, 64, 3));
        assertEquals(1, dirt());
    }

    @Test
    void aProtectedPlaceUnderItsEdgeGivesTheItem() {
        world.set(3, 64, 3, GravityTestWorld.STONE);
        falling(4.2D, 67.0D, 3.5D);
        guard(false, true);
        run(60);
        assertEquals(0, world.placed(GravityTestWorld.DIRT));
        assertEquals(1, dirt());
    }

    @Test
    void thrownAlmostStraightUpItRisesStraight() {
        player.rotationPitch = -80.0F;
        assertTrue(liftDirt());
        run(3);
        LiftedBlockEntity block = world.all(LiftedBlockEntity.class)
            .get(0);
        double x = block.posX;
        double z = block.posZ;
        Gauntlet.use(player, glove);
        run(25);
        assertTrue(block.posY > 74.0D);
        assertEquals(x, block.posX, 1.0E-6D);
        assertEquals(z, block.posZ, 1.0E-6D);
        assertEquals(1, dirt());
    }

    @Test
    void aBlockInFlightIsCaughtAgainAndThrownAgain() {
        player.rotationPitch = -90.0F;
        assertTrue(liftDirt());
        run(3);
        LiftedBlockEntity block = world.all(LiftedBlockEntity.class)
            .get(0);
        Gauntlet.use(player, glove);
        run(40);
        assertTrue(block.posY > 70.0D, "high above the player: " + block.posY);
        Gauntlet.use(player, glove);
        assertSame(block, Gauntlet.heldBy(player));
        run(10);
        assertTrue(Gauntlet.holding(player), "it is not let go because it was far away");
        assertTrue(block.posY < 70.0D);
        assertEquals(1, dirt());
        Gauntlet.use(player, glove);
        assertFalse(Gauntlet.holding(player));
        run(200);
        assertEquals(1, dirt());
    }

    @Test
    void nobodyTakesABlockOutOfAnothersHand() {
        assertTrue(liftDirt());
        GravityTestWorld.Player other = world.player("Bia", 0.5D, 64.0D, 1.5D);
        ItemStack second = GravityTestWorld.full(GravityTestWorld.GAUNTLET);
        other.hold(second);
        LiftedBlockEntity block = world.all(LiftedBlockEntity.class)
            .get(0);
        assertFalse(Gauntlet.lift(other, second, block));
        assertSame(block, Gauntlet.heldBy(player));
        assertEquals(1, dirt());
    }

    @Test
    void aRestartWhileHoldingLeavesOneFallingBlockAndOneFreeCreature() {
        assertTrue(liftDirt());
        run(10);
        Gauntlet.clear();
        world.reload();
        assertEquals(1, dirt());
        run(100);
        assertEquals(1, world.placed(GravityTestWorld.DIRT));
        assertEquals(1, dirt());

        assertTrue(Gauntlet.lift(player, glove, cow()));
        run(10);
        // A crash: nobody lets go before the chunk is written.
        world.reload();
        run(1);
        assertFalse(Gauntlet.holding(player), "the old creature is gone from the world");
        assertEquals(
            1,
            world.all(GravityTestWorld.Cow.class)
                .size());
        assertEquals(
            "gold",
            world.all(GravityTestWorld.Cow.class)
                .get(0).riches);
        assertFalse(
            Gauntlet.heldByAnyone(
                world.all(GravityTestWorld.Cow.class)
                    .get(0)));
    }

    @Test
    void aCrashWithABlockInTheHandKeepsTheBlock() {
        assertTrue(liftDirt());
        run(10);
        world.reload();
        run(100);
        assertFalse(Gauntlet.holding(player));
        assertEquals(1, world.placed(GravityTestWorld.DIRT));
        assertEquals(1, dirt());
    }

    @Test
    void deathLogoutOtherItemOtherWorldAndTimeLetGo() {
        for (int way = 0; way < 6; way++) {
            start();
            assertTrue(liftDirt());
            run(3);
            assertTrue(Gauntlet.holding(player));
            switch (way) {
                case 0:
                    player.alive = false;
                    break;
                case 1:
                    Gauntlet.forget(player);
                    break;
                case 2:
                    player.hold(null);
                    break;
                case 3:
                    player.worldObj = GravityTestWorld.create();
                    break;
                case 4:
                    player.setPosition(0.5D, 64.0D, -9.0D);
                    break;
                default:
                    run(Gadgets.HOLD_MAX);
            }
            run(100);
            assertFalse(Gauntlet.holding(player), "way " + way);
            assertEquals(1, dirt(), "way " + way);
            assertEquals(1, world.placed(GravityTestWorld.DIRT), "way " + way);
        }
    }

    @Test
    void withoutChargeItFallsDown() {
        StellarGear.setEnergy(glove, 499);
        assertFalse(liftDirt());
        StellarGear.setEnergy(glove, 540);
        assertTrue(liftDirt());
        run(11);
        assertTrue(Gauntlet.holding(player));
        run(1);
        assertFalse(Gauntlet.holding(player));
        assertEquals(0, StellarGear.energy(glove));
    }

    @Test
    void nothingIsCarriedIntoAWallOrAnUnloadedChunk() {
        assertTrue(liftDirt());
        run(3);
        LiftedBlockEntity block = world.all(LiftedBlockEntity.class)
            .get(0);
        double before = block.posZ;
        world.set(0, 65, 3, GravityTestWorld.STONE);
        world.set(0, 65, 4, GravityTestWorld.STONE);
        player.setPosition(0.5D, 64.0D, 1.5D);
        run(3);
        double z = block.posZ;
        assertTrue(z + 0.49D <= 3.0D && z > 2.3D, "in front of the wall: " + z);
        world.setBlockToAir(0, 65, 3);
        world.setBlockToAir(0, 65, 4);
        world.unloaded.add("0/0");
        run(3);
        assertEquals(z, block.posZ, 0.001D);
        world.unloaded.clear();
        run(1);
        assertEquals(before + 1.0D, block.posZ, 0.001D);
    }

    @Test
    void lookingDownTheBlockRestsOnTheGroundAndNeverFallsThroughIt() {
        for (int pitch = 0; pitch <= 90; pitch += 3) {
            world = GravityTestWorld.create();
            world.floor(63, 14);
            player = world.player("Ana", 0.5D, 64.0D, 0.5D);
            player.hold(GravityTestWorld.full(GravityTestWorld.GAUNTLET));
            glove = player.getCurrentEquippedItem();
            assertTrue(liftDirt());
            LiftedBlockEntity block = world.all(LiftedBlockEntity.class)
                .get(0);
            player.rotationPitch = pitch;
            run(3);
            assertTrue(block.boundingBox.minY >= 64.0D, "pitch " + pitch + ": " + block.boundingBox.minY);
            // The player walks on, looking at the ground all the time.
            for (int step = 0; step < 40; step++) {
                player.setPosition(0.5D, 64.0D, 0.5D - step * 0.25D);
                run(1);
            }
            assertTrue(Gauntlet.holding(player), "pitch " + pitch + ": left behind");
            Gauntlet.release(player, 0.0D, 0.0D, 0.0D);
            run(100);
            assertEquals(1, world.placed(GravityTestWorld.DIRT), "pitch " + pitch + ": placed on the ground");
            Gauntlet.clear();
            Gadgets.clear();
        }
    }

    @Test
    void aQuickTurnTakesTheBlockAlong() {
        assertTrue(liftDirt());
        LiftedBlockEntity block = world.all(LiftedBlockEntity.class)
            .get(0);
        for (int turn = 0; turn < 40; turn++) {
            player.rotationYaw = turn % 2 == 0 ? 180.0F : 0.0F;
            run(1);
            assertEquals(turn % 2 == 0 ? 0.5D - 3.09D : 0.5D + 3.09D, block.posZ, 0.001D);
        }
        assertTrue(Gauntlet.holding(player));
    }

    @Test
    void creaturesAreRefusedForGoodReasons() {
        assertNull(Gauntlet.refusal(player, cow()));
        assertEquals("scc.gauntlet.no.kind", Gauntlet.refusal(player, world.player("Rui", 1, 64, 1)));
        assertEquals("scc.gauntlet.no.heavy", Gauntlet.refusal(player, cow().health(101.0F, 101.0F)));
        assertNull(Gauntlet.refusal(player, cow().health(100.0F, 100.0F)));
        LittleStarEntity star = new LittleStarEntity(world);
        star.setOwner("somebody");
        assertEquals("scc.gauntlet.no.owned", Gauntlet.refusal(player, star));
        star.setOwner(player.id.toString());
        assertNull(Gauntlet.refusal(player, star));
        EntityItem gone = loot(1);
        gone.setDead();
        assertEquals("scc.gauntlet.no.kind", Gauntlet.refusal(player, gone));
    }

    @Test
    void twoPlayersNeverHoldTheSameCreature() {
        GravityTestWorld.Cow cow = cow();
        assertTrue(Gauntlet.lift(player, glove, cow));
        GravityTestWorld.Player other = world.player("Rui", 1.5D, 64.0D, 0.5D);
        ItemStack second = GravityTestWorld.full(GravityTestWorld.GAUNTLET);
        other.hold(second);
        assertFalse(Gauntlet.lift(other, second, cow));
        assertEquals(250000, StellarGear.energy(second));
        assertFalse(GravityGrenadeEntity.pulls(cow));
        ItemStack lasso = GravityTestWorld.full(GravityTestWorld.LASSO);
        other.hold(lasso);
        other.inventory.mainInventory[5] = new ItemStack(GravityTestWorld.BUBBLE, 1);
        assertFalse(StarLassoItem.tryCatch(other, lasso, cow), "a lasso cannot take a cow a gauntlet holds");
        assertFalse(cow.isDead);
        assertEquals(250000, StellarGear.energy(lasso));
        assertTrue(Gauntlet.heldByAnyone(cow));
        other.hold(second);
        Gauntlet.release(player, 0.0D, 0.0D, 0.0D);
        assertTrue(GravityGrenadeEntity.pulls(cow));
        assertTrue(Gauntlet.lift(other, second, cow));
    }

    @Test
    void oneClickOnACreatureLiftsAndDoesNotThrowAtOnce() {
        GravityTestWorld.Cow cow = cow();
        Gauntlet.click(player, cow);
        assertFalse(Gauntlet.holding(player), "the click alone does nothing");
        Gauntlet.use(player, glove);
        assertTrue(Gauntlet.holding(player));
        run(5);
        Gauntlet.click(player, cow);
        Gauntlet.use(player, glove);
        assertFalse(Gauntlet.holding(player));
        assertEquals(1.5D, cow.motionZ, 0.001D);
        Gauntlet.use(player, glove);
        assertFalse(Gauntlet.holding(player), "twenty ticks pause");
        Gauntlet.click(player, cow);
        world.time += 3;
        assertNull(Gauntlet.takeClick(player), "an old click is forgotten");
    }

    @Test
    void aHeldItemStaysTheSameAndDoesNotGrowOld() {
        EntityItem item = loot(17);
        item.age = 5990;
        assertTrue(Gauntlet.lift(player, glove, item));
        run(60);
        assertEquals(17, world.lying(GravityTestWorld.LOOT));
        assertTrue(item.delayBeforeCanPickup > 0);
        assertTrue(item.age <= 5991, "age " + item.age);
    }

    @Test
    void pullingBringsEverythingWithinTenBlocks() {
        player.sneaking = true;
        assertFalse(Gauntlet.pull(player, glove));
        assertEquals(250000, StellarGear.energy(glove), "nothing there, nothing to pay");
        EntityItem near = loot(5);
        EntityItem far = loot(3);
        far.setPosition(0.5D, 64.5D, 12.5D);
        EntityItem belt = loot(2);
        belt.getEntityData()
            .setBoolean("PreventRemoteMovement", true);
        assertTrue(Gauntlet.pull(player, glove));
        assertEquals(249000, StellarGear.energy(glove));
        assertEquals(0.5D, near.posZ, 0.001D);
        assertEquals(0, near.delayBeforeCanPickup);
        assertEquals(12.5D, far.posZ, 0.001D);
        assertEquals(3.5D, belt.posZ, 0.001D);
        assertEquals(10, world.lying(GravityTestWorld.LOOT));
        assertTrue(Gadgets.cooling(player, GravityTestWorld.GAUNTLET));
        world.time += 40;
        assertFalse(Gadgets.cooling(player, GravityTestWorld.GAUNTLET));
    }

    @Test
    void pullingLeavesWhatIsInsideAnotherClaimAlone() {
        player.sneaking = true;
        EntityItem inside = loot(5);
        inside.setPosition(3.5D, 64.5D, 0.5D);
        EntityXPOrb orb = new EntityXPOrb(world, 3.5D, 64.5D, 0.5D, 7);
        world.entities.add(orb);
        EntityItem allowed = loot(3);
        GravityProtection.guard = new GravityProtection.Guard() {

            @Override
            public boolean allowsPlacing(EntityPlayer who, World where, int x, int y, int z) {
                return x < 3;
            }

            @Override
            public boolean allowsBreaking(EntityPlayer who, World where, int x, int y, int z, Block block, int meta) {
                return true;
            }
        };
        assertTrue(Gauntlet.pull(player, glove));
        assertEquals(3.5D, inside.posX, 0.001D, "the item stays in the claim");
        assertEquals(0.5D, inside.posZ, 0.001D);
        assertEquals(3.5D, orb.posX, 0.001D, "the orb stays in the claim");
        assertEquals(0.5D, allowed.posZ, 0.001D, "what is outside still comes");
        assertEquals(249000, StellarGear.energy(glove));
    }

    @Test
    void pullingOnlyProtectedItemsPaysNothing() {
        player.sneaking = true;
        EntityItem inside = loot(5);
        inside.setPosition(3.5D, 64.5D, 0.5D);
        GravityProtection.guard = new GravityProtection.Guard() {

            @Override
            public boolean allowsPlacing(EntityPlayer who, World where, int x, int y, int z) {
                return x < 3;
            }

            @Override
            public boolean allowsBreaking(EntityPlayer who, World where, int x, int y, int z, Block block, int meta) {
                return true;
            }
        };
        assertFalse(Gauntlet.pull(player, glove));
        assertEquals(3.5D, inside.posX, 0.001D);
        assertEquals(250000, StellarGear.energy(glove));
    }

    @Test
    void randomUseNeverLosesOrDoublesAnything() {
        Random random = new Random(20261227L);
        world.endless = true;
        for (int i = 0; i < 12; i++) {
            world.set(random.nextInt(9) - 4, 64, 2 + random.nextInt(4), GravityTestWorld.DIRT);
        }
        int blocks = world.placed(GravityTestWorld.DIRT);
        int cows = 4;
        for (int i = 0; i < cows; i++) {
            GravityTestWorld.Cow cow = cow();
            cow.setPosition(random.nextInt(9) - 4 + 0.5D, 64.0D, -2.5D - i);
        }
        loot(40);
        int lifted = 0;
        for (int step = 0; step < 4000; step++) {
            // Growing old in the grass is the game's own rule and not the gauntlet's fault.
            world.all(EntityItem.class)
                .forEach(each -> each.age = 0);
            int what = random.nextInt(100);
            StellarGear.setEnergy(glove, what == 0 ? 510 : 250000);
            if (what < 30) {
                player.rotationYaw = random.nextFloat() * 360.0F;
                player.rotationPitch = random.nextFloat() * 120.0F - 60.0F;
            } else if (what < 45) {
                int x = random.nextInt(13) - 6;
                int z = random.nextInt(13) - 6;
                if (!Gauntlet.holding(player) && world.getBlock(x, 64, z) == GravityTestWorld.DIRT) {
                    lifted += Gauntlet.liftBlock(player, glove, x, 64, z) ? 1 : 0;
                }
            } else if (what < 55 && !Gauntlet.holding(player)) {
                Entity target = random.nextBoolean() ? world.all(EntityItem.class)
                    .get(0)
                    : world.all(GravityTestWorld.Cow.class)
                        .get(random.nextInt(cows));
                lifted += Gauntlet.lift(player, glove, target) ? 1 : 0;
            } else if (what < 65) {
                Gadgets.clear();
                Gauntlet.use(player, glove);
            } else if (what < 68) {
                Gauntlet.forget(player);
            } else if (what < 70) {
                world.reload();
            } else if (what < 72) {
                guard(random.nextBoolean(), true);
            } else {
                player.setPosition(random.nextInt(9) - 4 + 0.5D, 64.0D, random.nextInt(9) - 4 + 0.5D);
                run(random.nextInt(8));
            }
            assertEquals(blocks, dirt(), "blocks at step " + step);
            assertEquals(
                cows,
                world.all(GravityTestWorld.Cow.class)
                    .size(),
                "creatures at step " + step);
            assertEquals(40, world.lying(GravityTestWorld.LOOT), "items at step " + step);
        }
        assertTrue(lifted > 100, "only " + lifted + " lifted");
    }
}
