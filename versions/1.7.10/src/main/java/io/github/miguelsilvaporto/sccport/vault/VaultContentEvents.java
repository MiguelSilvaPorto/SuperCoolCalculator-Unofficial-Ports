package io.github.miguelsilvaporto.sccport.vault;

import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.world.ChunkDataEvent;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * The item of a vault just broken names a file that another thread is still writing. Nothing that is saved may refer
 * to it before it is complete: the item lies in the chunk at first, and only by picking it up it gets to a player.
 */
public final class VaultContentEvents {

    /** Fired when the tag of the chunk is complete and before it is queued for the disk. */
    @SubscribeEvent
    public void onChunkSave(ChunkDataEvent.Save event) {
        VaultContentWriter.await();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onPickup(EntityItemPickupEvent event) {
        if (event.item != null && event.item.getEntityItem() != null
            && event.item.getEntityItem()
                .getItem() instanceof ItemVaultStorage) {
            VaultContentWriter.await();
        }
    }
}
