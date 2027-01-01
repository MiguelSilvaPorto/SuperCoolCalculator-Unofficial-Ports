package io.github.miguelsilvaporto.sccport.block;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fluids.IFluidHandler;

import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** With a connector or cable in the hand a click on a chest or tank places it, also without sneaking. */
public final class ConnectorClick {

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void clicked(PlayerInteractEvent event) {
        if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK || event.world == null
            || event.world.isRemote
            || event.entityPlayer == null
            || event.useItem == Event.Result.DENY) {
            return;
        }
        if ((holds(event.entityPlayer, ItemStorageConnector.class) || holds(event.entityPlayer, ItemCable.class))
            && attachesTo(
                Block.blockRegistry.getNameForObject(event.world.getBlock(event.x, event.y, event.z)),
                event.world.getTileEntity(event.x, event.y, event.z))) {
            event.useBlock = Event.Result.DENY;
        }
    }

    /** Containers of the game and of other mods; our own blocks keep their window. */
    static boolean attachesTo(String blockName, TileEntity tile) {
        return (tile instanceof IInventory || tile instanceof IFluidHandler)
            && (blockName == null || !blockName.startsWith("scc"));
    }

    static boolean holds(EntityPlayer player, Class<? extends Item> kind) {
        ItemStack held = player == null ? null : player.getCurrentEquippedItem();
        return held != null && kind.isInstance(held.getItem());
    }
}
