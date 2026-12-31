package io.github.miguelsilvaporto.sccport.gravity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The bubble goes into another slot than the held lasso; that slot must be sent to the player during the use. */
class StarLassoSyncTest {

    private static final class Watched extends Container {

        private final EntityPlayer owner;
        private final List<ItemStack> changes = new ArrayList<ItemStack>();

        private Watched(EntityPlayer owner) {
            this.owner = owner;
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }

        @Override
        public void detectAndSendChanges() {
            changes.add(ItemStack.copyItemStack(owner.inventory.mainInventory[1]));
        }
    }

    private GravityTestWorld world;
    private GravityTestWorld.PlayerMP player;

    @BeforeEach
    void start() {
        Gauntlet.clear();
        Gadgets.clear();
        world = GravityTestWorld.create();
        world.floor(63, 14);
        player = world.playerMP("Ana", 0.5D, 64.0D, 0.5D);
    }

    @AfterEach
    void stop() {
        Gauntlet.clear();
        Gadgets.clear();
        GravityProtection.guard = GravityProtection.FORGE;
    }

    @Test
    void theFilledBubbleIsSentToThePlayerDuringTheUse() {
        ItemStack lasso = GravityTestWorld.full(GravityTestWorld.LASSO);
        player.inventory.currentItem = 0;
        player.inventory.mainInventory[0] = lasso;
        player.inventory.mainInventory[1] = new ItemStack(GravityTestWorld.BUBBLE, 1);
        GravityTestWorld.Cow cow = new GravityTestWorld.Cow(world);
        cow.setPosition(2.5D, 64.0D, 2.5D);
        world.entities.add(cow);
        Watched window = new Watched(player);
        player.inventoryContainer = window;
        player.openContainer = window;
        Gauntlet.click(player, cow);

        lasso.getItem()
            .onItemRightClick(lasso, world, player);

        assertTrue(StarBubbleItem.filled(player.inventory.mainInventory[1]));
        boolean seen = false;
        for (ItemStack change : window.changes) {
            if (change != null && change.getItem() == GravityTestWorld.BUBBLE && StarBubbleItem.filled(change)) {
                seen = true;
            }
        }
        assertFalse(window.changes.isEmpty(), "the container was never asked to send changes");
        assertTrue(seen, "the filled bubble was not sent during the use");
    }
}
