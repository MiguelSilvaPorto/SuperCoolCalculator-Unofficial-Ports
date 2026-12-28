package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.parts.BlockItemCollector;
import io.github.miguelsilvaporto.sccport.parts.TileEntityItemCollector;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/** An item that no storage of the network takes must not stand in the way of the others. */
class CollectorSweepTest {

    @TempDir
    Path temp;

    @Test
    void anItemNobodyTakesDoesNotBlockTheOthers() {
        NetworkCache.clear();
        VaultBlockWorld world = VaultBlockWorld.create(temp.toFile(), 0);
        Item wanted = VaultTestSupport.item(64);
        Item refused = VaultTestSupport.item(64);
        TileEntityItemVault vault = new TileEntityItemVault(StorageTier.SINGULARITY);
        vault.state()
            .filter()
            .set(0, "i:" + Item.itemRegistry.getNameForObject(wanted));
        assertTrue(
            vault.state()
                .filter()
                .accepts(VaultTestSupport.stack(wanted, 1)));
        world.put(1, 64, 0, VaultStorage.block(VaultKind.ITEM, StorageTier.SINGULARITY), vault);
        TileEntityItemCollector collector = new TileEntityItemCollector();
        world.put(0, 64, 0, new BlockItemCollector(), collector);
        world.entities = new ArrayList<Entity>();
        List<EntityItem> good = new ArrayList<EntityItem>();
        for (int i = 0; i < 30; i++) {
            Item item = i % 10 == 0 ? refused : wanted;
            EntityItem entity = new EntityItem(world, 0.5D, 64.0D, 0.5D, VaultTestSupport.stack(item, 2));
            entity.delayBeforeCanPickup = 0;
            world.entities.add(entity);
            if (item == wanted) {
                good.add(entity);
            }
        }
        // one sweep may stop at its time limit; setting the pace again lets the next one start at once
        for (int sweep = 0; sweep < 30; sweep++) {
            collector.updateEntity();
            collector.setEvery(10);
        }
        for (EntityItem entity : good) {
            assertTrue(entity.isDead, "still on the ground");
        }
        assertEquals(54L, vault.stored());
        assertEquals(54L, vault.countOf(ItemKey.of(VaultTestSupport.stack(wanted, 1))));
        assertFalse(((EntityItem) world.entities.get(0)).isDead);
    }
}
