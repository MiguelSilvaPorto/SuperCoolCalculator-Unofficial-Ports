/*
 * Part of Super Cool Calculator (Unofficial Port).
 */
package io.github.miguelsilvaporto.sccport.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.forge.AnvilLogic;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.tools.ToolsTestSupport.TestPlayer;
import io.github.miguelsilvaporto.sccport.tools.ToolsTestSupport.TestWorld;

class PocketTest {

    private static final int PLAYER_ROWS = 27;

    private static ItemStack named(Item item, int count, String name) {
        ItemStack stack = new ItemStack(item, count, 0);
        stack.setTagCompound(new NBTTagCompound());
        stack.getTagCompound()
            .setString("who", name);
        return stack;
    }

    private static TestPlayer playerWith(ItemStack pocket, int slot) {
        TestPlayer player = ToolsTestSupport.player(ToolsTestSupport.world());
        player.inventory.mainInventory[slot] = pocket;
        return player;
    }

    /** What the game does to the held item after every right click. */
    private static void vanillaCopiesHeldItem(TestPlayer player) {
        int at = player.inventory.currentItem;
        player.inventory.mainInventory[at] = ItemStack.copyItemStack(player.inventory.mainInventory[at]);
    }

    private static int hotbar(ContainerPocket container, int column) {
        return container.size() + PLAYER_ROWS + column;
    }

    private static void add(Map<String, Integer> all, ItemStack stack) {
        if (stack == null) {
            return;
        }
        if (StellarPocket.isPocket(stack)) {
            all.merge("pocket", 1, Integer::sum);
            for (ItemStack inner : StellarPocket.contents(stack)) {
                add(all, inner);
            }
            return;
        }
        String key = Item.getIdFromItem(stack.getItem()) + "/" + stack.getTagCompound();
        all.merge(key, stack.stackSize, Integer::sum);
    }

    /** Everything the player owns, the content of pockets included. */
    private static Map<String, Integer> owned(TestPlayer player) {
        Map<String, Integer> all = new TreeMap<String, Integer>();
        for (ItemStack stack : player.inventory.mainInventory) {
            add(all, stack);
        }
        add(all, player.inventory.getItemStack());
        for (ItemStack stack : player.dropped) {
            add(all, stack);
        }
        return all;
    }

    @Test
    void sizesAndContentSurviveSavingAndLoading() {
        ItemStack pocket = new ItemStack(ToolsTestSupport.POCKET);
        assertEquals(9, StellarPocket.size(pocket));
        StellarPocket.setSlots(pocket, 27);
        ItemStack[] content = new ItemStack[27];
        content[26] = named(ToolsTestSupport.PICK, 1, "last");
        content[3] = named(ToolsTestSupport.DIRT, 64, "full");
        StellarPocket.setContents(pocket, content);
        ItemStack loaded = ItemStack.loadItemStackFromNBT(pocket.writeToNBT(new NBTTagCompound()));
        assertEquals(27, StellarPocket.size(loaded));
        assertEquals(2, StellarPocket.used(loaded));
        assertEquals(64, StellarPocket.contents(loaded)[3].stackSize);
        assertTrue(ItemStack.areItemStacksEqual(content[26], StellarPocket.contents(loaded)[26]));
        assertFalse(StellarPocket.setSlots(loaded, 9), "shrinking would drop the last tool");
        assertEquals(27, StellarPocket.size(loaded));
    }

    @Test
    void pocketsAndFilledContainersDoNotFit() {
        assertFalse(StellarPocket.fits(null));
        assertFalse(StellarPocket.fits(ToolsTestSupport.pocket(9)));
        assertTrue(StellarPocket.fits(new ItemStack(ToolsTestSupport.DIRT)));
        ItemStack bag = new ItemStack(ToolsTestSupport.SWORD);
        NBTTagCompound tag = new NBTTagCompound();
        net.minecraft.nbt.NBTTagList list = new net.minecraft.nbt.NBTTagList();
        tag.setTag("Items", list);
        bag.setTagCompound(tag);
        assertTrue(StellarPocket.fits(bag), "an empty container fits");
        list.appendTag(new NBTTagCompound());
        assertFalse(StellarPocket.fits(bag));
    }

    @Test
    void takeSwapsWithTheHandAndNeverDoubles() {
        ItemStack pocket = ToolsTestSupport.pocket(9);
        StellarPocket.setContents(pocket, new ItemStack[] { named(ToolsTestSupport.PICK, 1, "a") });
        TestPlayer player = playerWith(pocket, 5);
        player.inventory.mainInventory[0] = named(ToolsTestSupport.SWORD, 1, "b");
        Map<String, Integer> before = owned(player);
        assertTrue(StellarPocket.take(player, pocket, 0));
        assertSame(ToolsTestSupport.PICK, player.inventory.mainInventory[0].getItem());
        assertSame(ToolsTestSupport.SWORD, StellarPocket.contents(pocket)[0].getItem());
        assertEquals(before, owned(player));
        assertFalse(StellarPocket.take(player, pocket, 1), "empty slot");
        assertFalse(StellarPocket.take(player, pocket, 99));
        assertFalse(StellarPocket.take(player, pocket, -1));
        assertEquals(before, owned(player));
    }

    @Test
    void takeMovesAHandThatDoesNotFitIntoTheInventory() {
        ItemStack pocket = ToolsTestSupport.pocket(9);
        StellarPocket.setContents(pocket, new ItemStack[] { named(ToolsTestSupport.PICK, 1, "a") });
        // The pocket itself is held: it moves away and the tool comes to the hand, once.
        TestPlayer player = playerWith(pocket, 0);
        Map<String, Integer> before = owned(player);
        assertTrue(StellarPocket.take(player, pocket, 0));
        assertSame(ToolsTestSupport.PICK, player.inventory.mainInventory[0].getItem());
        assertSame(pocket, player.inventory.mainInventory[1]);
        assertEquals(0, StellarPocket.used(pocket));
        assertEquals(before, owned(player));
    }

    @Test
    void takeWithoutRoomChangesNothing() {
        ItemStack pocket = ToolsTestSupport.pocket(9);
        StellarPocket.setContents(pocket, new ItemStack[] { named(ToolsTestSupport.PICK, 1, "a") });
        TestPlayer player = playerWith(pocket, 0);
        for (int i = 1; i < 36; i++) {
            player.inventory.mainInventory[i] = new ItemStack(ToolsTestSupport.DIRT, 64, 0);
        }
        // Backhand keeps its off hand in one more slot behind the inventory; it is no free slot.
        player.inventory.mainInventory = Arrays.copyOf(player.inventory.mainInventory, 37);
        Map<String, Integer> before = owned(player);
        assertFalse(StellarPocket.take(player, pocket, 0));
        assertEquals(Arrays.asList("scc.pocket.invfull"), player.actionBars);
        assertTrue(player.messages.isEmpty());
        assertEquals(before, owned(player));
        assertNull(player.inventory.mainInventory[36]);
    }

    @Test
    void putAwayFillsTheFirstFreeSlotAndRefusesTheRest() {
        ItemStack pocket = ToolsTestSupport.pocket(9);
        TestPlayer player = playerWith(pocket, 8);
        for (int i = 0; i < 9; i++) {
            player.inventory.mainInventory[0] = named(ToolsTestSupport.PICK, 1, "p" + i);
            assertTrue(StellarPocket.putAway(player, pocket));
            assertNull(player.inventory.mainInventory[0]);
        }
        player.inventory.mainInventory[0] = named(ToolsTestSupport.PICK, 1, "too many");
        assertFalse(StellarPocket.putAway(player, pocket));
        assertNotNull(player.inventory.mainInventory[0]);
        player.inventory.mainInventory[0] = ToolsTestSupport.pocket(9);
        assertFalse(StellarPocket.putAway(player, pocket));
        assertEquals(Arrays.asList("scc.pocket.full", "scc.pocket.nofit"), player.actionBars);
        assertTrue(player.messages.isEmpty());
        player.inventory.currentItem = 8;
        assertFalse(StellarPocket.putAway(player, pocket), "a pocket does not go into itself");
    }

    @Test
    void findPrefersOtherSlotsAndActionsNeedALivingPlayerWithoutTheWindow() {
        ItemStack held = ToolsTestSupport.pocket(9);
        ItemStack other = ToolsTestSupport.pocket(9);
        TestPlayer player = playerWith(held, 0);
        assertSame(held, StellarPocket.find(player));
        player.inventory.mainInventory[20] = other;
        assertSame(other, StellarPocket.find(player));

        player.inventory.mainInventory[0] = named(ToolsTestSupport.PICK, 1, "x");
        player.alive = false;
        StellarPocket.handle(player, StellarPocket.PUT_AWAY, 0);
        assertEquals(0, StellarPocket.used(other), "the dead put nothing away");
        player.alive = true;
        player.openContainer = new ContainerPocket(player.inventory, other, 20);
        StellarPocket.handle(player, StellarPocket.PUT_AWAY, 0);
        assertEquals(0, StellarPocket.used(other), "the open window owns the content");
        player.openContainer = null;
        StellarPocket.handle(player, StellarPocket.PUT_AWAY, 0);
        assertEquals(1, StellarPocket.used(other));
        player.inventory.mainInventory[20] = null;
        StellarPocket.handle(player, StellarPocket.PUT_AWAY, 0);
        assertEquals(Arrays.asList("scc.pocket.none"), player.actionBars);
        assertTrue(player.messages.isEmpty());
    }

    @Test
    void windowStaysOpenWhenTheGameCopiesTheHeldPocket() {
        ItemStack pocket = ToolsTestSupport.pocket(9);
        TestPlayer player = playerWith(pocket, 0);
        ContainerPocket container = new ContainerPocket(player.inventory, pocket, 0);
        vanillaCopiesHeldItem(player);
        assertTrue(container.canInteractWith(player), "a right click would close the window at once");
        player.inventory.setItemStack(named(ToolsTestSupport.PICK, 1, "a"));
        container.slotClick(0, 0, 0, player);
        vanillaCopiesHeldItem(player);
        player.inventory.setItemStack(named(ToolsTestSupport.SWORD, 1, "b"));
        container.slotClick(1, 0, 0, player);
        assertEquals(2, StellarPocket.used(player.inventory.mainInventory[0]), "written to the real pocket");
    }

    @Test
    void aStackInThePocketCanGrowByClicks() {
        ItemStack pocket = ToolsTestSupport.pocket(9);
        StellarPocket.setContents(pocket, new ItemStack[] { new ItemStack(ToolsTestSupport.DIRT, 10, 0) });
        TestPlayer player = playerWith(pocket, 4);
        ContainerPocket container = new ContainerPocket(player.inventory, pocket, 4);
        player.inventory.setItemStack(new ItemStack(ToolsTestSupport.DIRT, 60, 0));
        Map<String, Integer> before = owned(player);
        container.slotClick(0, 0, 0, player);
        assertEquals(64, StellarPocket.contents(pocket)[0].stackSize);
        assertEquals(6, player.inventory.getItemStack().stackSize);
        assertEquals(before, owned(player));
    }

    @Test
    void shiftClickWithAFullTargetKeepsTheRest() {
        ItemStack pocket = ToolsTestSupport.pocket(9);
        ItemStack[] content = new ItemStack[9];
        for (int i = 0; i < 9; i++) {
            content[i] = new ItemStack(ToolsTestSupport.SNOWBALL, 15, 0);
        }
        StellarPocket.setContents(pocket, content);
        TestPlayer player = playerWith(pocket, 4);
        player.inventory.mainInventory[0] = new ItemStack(ToolsTestSupport.SNOWBALL, 16, 0);
        ContainerPocket container = new ContainerPocket(player.inventory, pocket, 4);
        Map<String, Integer> before = owned(player);
        container.slotClick(hotbar(container, 0), 0, 1, player);
        assertEquals(7, player.inventory.mainInventory[0].stackSize);
        assertEquals(16, StellarPocket.contents(pocket)[8].stackSize, "never above the limit of the item");
        assertEquals(before, owned(player));

        // And back, into an inventory with room for two only.
        for (int i = 0; i < 36; i++) {
            if (player.inventory.mainInventory[i] == null) {
                player.inventory.mainInventory[i] = new ItemStack(ToolsTestSupport.DIRT, 64, 0);
            }
        }
        player.inventory.mainInventory[0].stackSize = 14;
        before = owned(player);
        container.slotClick(0, 0, 1, player);
        assertEquals(16, player.inventory.mainInventory[0].stackSize);
        assertEquals(14, StellarPocket.contents(pocket)[0].stackSize);
        assertEquals(before, owned(player));
    }

    @Test
    void theOpenPocketIsLockedAgainstClicksKeysAndDropping() {
        ItemStack pocket = ToolsTestSupport.pocket(9);
        StellarPocket.setContents(pocket, new ItemStack[] { named(ToolsTestSupport.PICK, 1, "a") });
        TestPlayer player = playerWith(pocket, 4);
        ContainerPocket container = new ContainerPocket(player.inventory, pocket, 4);
        int locked = hotbar(container, 4);
        Map<String, Integer> before = owned(player);
        for (int mode = 0; mode <= 6; mode++) {
            for (int button = 0; button <= 1; button++) {
                if (mode != 5) {
                    container.slotClick(locked, button, mode, player);
                }
            }
        }
        // Number key 5 over a pocket slot and over an inventory slot.
        container.slotClick(0, 4, 2, player);
        container.slotClick(hotbar(container, 0), 4, 2, player);
        assertSame(pocket, player.inventory.mainInventory[4]);
        assertEquals(before, owned(player));
    }

    @Test
    void aSecondPocketNeverGoesIn() {
        ItemStack pocket = ToolsTestSupport.pocket(9);
        TestPlayer player = playerWith(pocket, 4);
        player.inventory.mainInventory[0] = ToolsTestSupport.pocket(9);
        ContainerPocket container = new ContainerPocket(player.inventory, pocket, 4);
        container.slotClick(hotbar(container, 0), 0, 1, player);
        container.slotClick(0, 0, 2, player);
        container.slotClick(hotbar(container, 0), 0, 0, player);
        container.slotClick(0, 0, 0, player);
        assertEquals(0, StellarPocket.used(pocket));
        assertTrue(StellarPocket.isPocket(player.inventory.getItemStack()));
    }

    @Test
    void aPocketThatLeftItsSlotIsNoLongerTouched() {
        ItemStack pocket = ToolsTestSupport.pocket(9);
        StellarPocket.setContents(pocket, new ItemStack[] { named(ToolsTestSupport.PICK, 1, "a") });
        TestPlayer player = playerWith(pocket, 4);
        ContainerPocket container = new ContainerPocket(player.inventory, pocket, 4);
        // Dropped with Q before the client knew about the window.
        player.inventory.mainInventory[4] = null;
        player.dropped.add(pocket);
        Map<String, Integer> before = owned(player);
        assertFalse(container.canInteractWith(player));
        container.slotClick(0, 0, 0, player);
        container.slotClick(0, 0, 1, player);
        assertEquals(before, owned(player));
        assertNull(player.inventory.getItemStack(), "nothing comes out of a pocket on the ground");
        assertEquals(1, StellarPocket.used(pocket));
        // Another pocket in the same slot is not the opened one.
        player.inventory.mainInventory[4] = ToolsTestSupport.pocket(9);
        assertFalse(container.canInteractWith(player));

        player.inventory.mainInventory[4] = pocket;
        assertTrue(container.canInteractWith(player));
        player.alive = false;
        assertFalse(container.canInteractWith(player), "death closes the window");
        container.slotClick(0, 0, 0, player);
        assertNull(player.inventory.getItemStack());
    }

    @Test
    void closingTheWindowKeepsTheContentInThePocketOnly() {
        ItemStack pocket = ToolsTestSupport.pocket(9);
        TestPlayer player = playerWith(pocket, 4);
        ContainerPocket container = new ContainerPocket(player.inventory, pocket, 4);
        player.inventory.mainInventory[0] = named(ToolsTestSupport.PICK, 1, "a");
        container.slotClick(hotbar(container, 0), 0, 1, player);
        player.inventory.setItemStack(named(ToolsTestSupport.SWORD, 1, "cursor"));
        Map<String, Integer> before = owned(player);
        // Logout saves the player first and closes the window afterwards.
        ItemStack saved = ItemStack.loadItemStackFromNBT(pocket.writeToNBT(new NBTTagCompound()));
        container.onContainerClosed(player);
        assertEquals(before, owned(player));
        assertEquals(1, player.dropped.size(), "only what hung on the mouse");
        assertTrue(ItemStack.areItemStacksEqual(saved, pocket));
        ContainerPocket again = new ContainerPocket(player.inventory, pocket, 4);
        assertSame(
            ToolsTestSupport.PICK,
            again.getSlot(0)
                .getStack()
                .getItem());
    }

    @Test
    void copiesOfAPocketDoNotShareTheirContent() {
        ItemStack pocket = ToolsTestSupport.pocket(9);
        StellarPocket.setContents(pocket, new ItemStack[] { new ItemStack(ToolsTestSupport.DIRT, 5, 0) });
        ItemStack copy = pocket.copy();
        TestPlayer player = playerWith(pocket, 4);
        player.inventory.mainInventory[5] = copy;
        ContainerPocket container = new ContainerPocket(player.inventory, pocket, 4);
        container.slotClick(0, 0, 0, player);
        assertEquals(0, StellarPocket.used(pocket));
        assertEquals(5, StellarPocket.contents(copy)[0].stackSize);
    }

    @Test
    void randomClicksAndKeysLoseAndDoubleNothing() {
        for (int seed = 0; seed < 60; seed++) {
            Random random = new Random(seed);
            ItemStack pocket = ToolsTestSupport.pocket(seed % 3 * 9 + 9);
            int at = random.nextInt(36);
            TestPlayer player = playerWith(pocket, at);
            Item[] items = { ToolsTestSupport.DIRT, ToolsTestSupport.SNOWBALL, ToolsTestSupport.PICK };
            for (int i = 0; i < 36; i++) {
                if (i != at && random.nextInt(4) != 0) {
                    Item item = items[random.nextInt(3)];
                    int most = new ItemStack(item).getMaxStackSize();
                    player.inventory.mainInventory[i] = new ItemStack(item, 1 + random.nextInt(most), 0);
                }
            }
            player.inventory.mainInventory[(at + 1) % 36] = ToolsTestSupport.pocket(9);
            Map<String, Integer> before = owned(player);
            ContainerPocket container = null;
            for (int step = 0; step < 400; step++) {
                String where = "seed " + seed + " step " + step;
                if (random.nextInt(25) == 0) {
                    if (container != null) {
                        container.onContainerClosed(player);
                        container = null;
                        ItemStack found = StellarPocket.find(player);
                        player.inventory.currentItem = random.nextInt(9);
                        StellarPocket.take(player, found, random.nextInt(27));
                        StellarPocket.putAway(player, StellarPocket.find(player));
                    }
                } else if (container == null) {
                    ItemStack found = StellarPocket.find(player);
                    container = new ContainerPocket(player.inventory, found, StellarPocket.slotOf(player, found));
                    if (container.lockedInv() == player.inventory.currentItem) {
                        vanillaCopiesHeldItem(player);
                    }
                } else {
                    int slot = random.nextInt(20) == 0 ? -999 : random.nextInt(container.inventorySlots.size());
                    int mode = new int[] { 0, 0, 0, 1, 1, 2, 4, 6 }[random.nextInt(8)];
                    if (slot >= 0 || mode == 0) {
                        container.slotClick(slot, mode == 2 ? random.nextInt(9) : random.nextInt(2), mode, player);
                    }
                }
                assertEquals(before, owned(player), where);
                for (ItemStack stack : player.inventory.mainInventory) {
                    for (ItemStack inner : StellarPocket.contents(stack)) {
                        assertFalse(StellarPocket.isPocket(inner), where);
                        assertTrue(inner == null || inner.stackSize <= inner.getMaxStackSize(), where);
                    }
                }
            }
        }
    }

    @Test
    void anvilTakesOneShardAndOneIngotForEachStepAndKeepsTheContent() {
        ItemStack pocket = ToolsTestSupport.pocket(9);
        StellarPocket.setContents(pocket, new ItemStack[] { named(ToolsTestSupport.PICK, 1, "a") });
        ItemStack[] main = new ItemStack[36];
        ItemStack shards = new ItemStack(ForgeMaterials.STAR_SHARD, 2, 0);
        assertEquals(AnvilLogic.UpgradeKind.NONE, AnvilLogic.applyUpgrade(pocket, shards, main));
        assertEquals(9, StellarPocket.size(pocket));
        assertEquals(2, shards.stackSize);
        main[7] = new ItemStack(ForgeMaterials.STELLAR_STEEL_INGOT, 1, 0);
        assertEquals(AnvilLogic.UpgradeKind.POCKET, AnvilLogic.applyUpgrade(pocket, shards, main));
        assertEquals(18, StellarPocket.size(pocket));
        assertEquals(1, shards.stackSize);
        assertNull(main[7]);
        // The other way round: ingot in the anvil, shard in the inventory.
        main[2] = shards;
        ItemStack ingot = new ItemStack(ForgeMaterials.STELLAR_STEEL_INGOT, 3, 0);
        assertEquals(AnvilLogic.UpgradeKind.POCKET, AnvilLogic.applyUpgrade(pocket, ingot, main));
        assertEquals(27, StellarPocket.size(pocket));
        assertEquals(2, ingot.stackSize);
        assertNull(main[2]);
        assertEquals(1, StellarPocket.used(pocket));
        main[2] = new ItemStack(ForgeMaterials.STAR_SHARD, 1, 0);
        assertEquals(AnvilLogic.UpgradeKind.NONE, AnvilLogic.applyUpgrade(pocket, ingot, main));
        assertEquals(1, main[2].stackSize);
    }

    @Test
    void droppedPocketResistsFireAndSpillsWhenDestroyed() {
        TestWorld world = ToolsTestSupport.world();
        ItemStack pocket = ToolsTestSupport.pocket(9);
        StellarPocket.setContents(
            pocket,
            new ItemStack[] { named(ToolsTestSupport.PICK, 1, "a"), new ItemStack(ToolsTestSupport.DIRT, 30, 0) });
        EntityItem plain = new EntityItem(world, 1.0D, 2.0D, 3.0D, pocket);
        plain.delayBeforeCanPickup = 40;
        assertTrue(ToolsTestSupport.POCKET.hasCustomEntity(pocket));
        EntityItem entity = (EntityItem) ToolsTestSupport.POCKET.createEntity(world, plain, pocket);
        assertEquals(40, entity.delayBeforeCanPickup);
        assertSame(pocket, entity.getEntityItem());
        entity.attackEntityFrom(DamageSource.lava, 100.0F);
        assertFalse(entity.isDead);
        entity.attackEntityFrom(DamageSource.cactus, 100.0F);
        assertTrue(entity.isDead);
        entity.attackEntityFrom(DamageSource.cactus, 100.0F);
        assertEquals(2, world.spawned.size(), "once, not again for a dead entity");
        int dirt = 0;
        for (Entity spilled : world.spawned) {
            ItemStack stack = ((EntityItem) spilled).getEntityItem();
            dirt += stack.getItem() == ToolsTestSupport.DIRT ? stack.stackSize : 0;
        }
        assertEquals(30, dirt);
    }

    @Test
    void scoresFollowTheOriginalFormula() {
        assertEquals(1000001.0D, StellarPocket.score(false, true, false, 0, false, 8.0F, 0), 1.0E-6D);
        assertEquals(1000000.0D + 30000.0D + 8.0D + 26.0D, StellarPocket.score(true, true, true, 3, false, 8.0F, 5));
        assertEquals(900008.0D, StellarPocket.score(true, true, true, 0, true, 8.0F, 0));
        assertEquals(1.0D, StellarPocket.score(true, false, false, 3, false, 1.0F, 5), "no bonus on speed 1");
        assertTrue(StellarPocket.isOreName("oreIron"));
        assertFalse(StellarPocket.isOreName("blockCore"));
        assertFalse(StellarPocket.isOreName("oreganoLeaf"));
    }

    @Test
    void bestToolComesToTheHandOrTheHandGoesAway() {
        final Item fast = ToolsTestSupport.register(new Item() {

            @Override
            public float getDigSpeed(ItemStack stack, Block block, int meta) {
                return 9.0F;
            }
        }.setMaxStackSize(1)
            .setUnlocalizedName("fast"), "scc_tools_test:fast");
        TestWorld world = ToolsTestSupport.world();
        Block wood = new Block(Material.wood) {

            @Override
            public java.util.ArrayList<ItemStack> getDrops(net.minecraft.world.World w, int x, int y, int z, int meta,
                int fortune) {
                return new java.util.ArrayList<ItemStack>(Arrays.asList(new ItemStack(ToolsTestSupport.DIRT)));
            }
        }.setHardness(1.0F)
            .setBlockName("wood");
        world.put(0, 0, 0, wood, null);
        TestPlayer player = ToolsTestSupport.player(world);
        ItemStack pocket = ToolsTestSupport.pocket(9);
        player.inventory.mainInventory[5] = pocket;
        player.inventory.mainInventory[0] = named(ToolsTestSupport.SWORD, 1, "hand");
        StellarPocket
            .setContents(pocket, new ItemStack[] { new ItemStack(ToolsTestSupport.PICK), new ItemStack(fast) });
        assertEquals(1, StellarPocket.bestToolFor(player, pocket, 0, 0, 0));
        assertSame(fast, player.inventory.mainInventory[0].getItem());
        StellarPocket.setContents(pocket, new ItemStack[] { new ItemStack(fast) });
        assertEquals(-1, StellarPocket.bestToolFor(player, pocket, 0, 0, 0), "an equal tool is no better one");
        assertNull(player.inventory.mainInventory[0], "then the tap puts it away");
        player.inventory.currentItem = 5;
        StellarPocket.setContents(pocket, new ItemStack[0]);
        assertEquals(-1, StellarPocket.bestToolFor(player, pocket, 0, 0, 0));
        assertEquals(Arrays.asList("scc.pocket.best", "scc.pocket.nobetter"), player.actionBars);
        assertTrue(player.messages.isEmpty());
    }

    @Test
    void windowHasTheSizesOfTheOriginal() {
        assertEquals(50, ContainerPocket.invY(9));
        assertEquals(134, ContainerPocket.height(9));
        assertEquals(152, ContainerPocket.height(18));
        assertEquals(170, ContainerPocket.height(27));
        TestPlayer player = ToolsTestSupport.player(ToolsTestSupport.world());
        ContainerPocket client = new ContainerPocket(player.inventory, 18, 4);
        assertEquals(18 + 36, client.inventorySlots.size());
        assertEquals(152, client.getSlot(17).xDisplayPosition);
        assertEquals(36, client.getSlot(17).yDisplayPosition);
        assertEquals(126, client.getSlot(hotbar(client, 0)).yDisplayPosition);
        assertTrue(client.canInteractWith(player));
    }
}
