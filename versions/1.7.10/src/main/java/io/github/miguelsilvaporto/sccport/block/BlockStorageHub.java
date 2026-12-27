package io.github.miguelsilvaporto.sccport.block;

import java.util.List;

import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;
import io.github.miguelsilvaporto.sccport.storage.StorageNetworkFinder;
import io.github.miguelsilvaporto.sccport.storage.StorageSummary;

/** Storage Hub: connects adjacent inventories into one storage network. */
public class BlockStorageHub extends BlockContainer {

    public BlockStorageHub() {
        super(Material.wood);
        setStepSound(soundTypeWood);
        setHardness(2.5F);
        setResistance(5.0F);
        setBlockName("storage_hub");
        setBlockTextureName(SccPort.MODID + ":storage_hub");
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityStorageHub();
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        ItemStack held = player.getHeldItem();
        if (held != null && held.stackSize > 0) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        List<IInventory> inventories = StorageNetworkFinder.find(world, x, y, z);
        StorageSummary summary = StorageLogic.summarize(inventories);
        // Not addChatMessage: that one crashes for the fake players other mods use to click blocks.
        player.addChatComponentMessage(
            new ChatComponentTranslation(
                "chat.scc_unofficial.storage_hub.summary",
                summary.getInventoryCount(),
                summary.getSlotsUsed(),
                summary.getSlotsTotal(),
                summary.getItemCount()));
        return true;
    }
}
