package io.github.miguelsilvaporto.sccport.vault;

import java.util.ArrayList;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.GuiHandler;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.ConnectorLookup;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.tier.Upgradable;

/**
 * Item, Fluid and Energy Storage block, one block per kind and tier. Adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), {@code network/SccStorageBlock.java}: full metal block,
 * hardness 2.0, resistance 6.0, fill state 0..4, comparator output, contents kept in the dropped
 * item, right click opens the storage window and tier stones upgrade it keeping contents.
 */
public class BlockVaultStorage extends BlockContainer implements Upgradable {

    public static final int MAX_FILL = 4;

    private final StorageTier storageTier;
    private final VaultKind vaultKind;

    @SideOnly(Side.CLIENT)
    private IIcon iconBase;
    @SideOnly(Side.CLIENT)
    private IIcon[] iconFill;
    @SideOnly(Side.CLIENT)
    private IIcon iconTop;
    @SideOnly(Side.CLIENT)
    private IIcon iconBottom;

    public BlockVaultStorage(StorageTier storageTier, VaultKind vaultKind) {
        super(Material.iron);
        if (storageTier == null || vaultKind == null) {
            throw new IllegalArgumentException("tier and kind are required");
        }
        this.storageTier = storageTier;
        this.vaultKind = vaultKind;
        String name = storageTier.blockName(vaultKind.family());
        setHardness(2.0F);
        setResistance(6.0F);
        setStepSound(soundTypeMetal);
        setBlockName(name);
        setBlockTextureName(VaultStorage.ASSET_DOMAIN + ":" + name);
        setLightOpacity(0);
    }

    public StorageTier storageTier() {
        return storageTier;
    }

    public VaultKind vaultKind() {
        return vaultKind;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        switch (vaultKind) {
            case ITEM:
                return new TileEntityItemVault(storageTier);
            case FLUID:
                return new TileEntityFluidVault(storageTier);
            default:
                return VaultStorage.newEnergyTile(storageTier);
        }
    }

    @Override
    public boolean renderAsNormalBlock() {
        return true;
    }

    @Override
    public boolean isOpaqueCube() {
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        // Every resource reload creates a new texture sheet; assign fresh icons each time.
        String base = storageTier.blockName(vaultKind.family());
        String domain = VaultStorage.ASSET_DOMAIN + ":";
        iconBase = register.registerIcon(domain + base);
        iconFill = new IIcon[MAX_FILL + 1];
        iconFill[0] = iconBase;
        for (int i = 1; i <= MAX_FILL; i++) {
            iconFill[i] = register.registerIcon(domain + base + "_fill" + i);
        }
        iconTop = register.registerIcon(domain + base + "_top");
        iconBottom = register.registerIcon(domain + base + "_bottom");
        blockIcon = iconBase;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        if (side == 0) {
            return iconBottom;
        }
        if (side == 1) {
            return iconTop;
        }
        int level = metadata < 0 || metadata > MAX_FILL ? 0 : metadata;
        return iconFill == null ? iconBase : iconFill[level];
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        return getIcon(side, world.getBlockMetadata(x, y, z));
    }

    /** Original {@code SccStorageBlock.fillLevel(used, total)}: 0 empty, 1 unlimited/very low, 1..4. */
    public static int fillLevel(long used, long total) {
        if (used <= 0L) {
            return 0;
        }
        if (total <= 0L) {
            return 1;
        }
        if (used >= total) {
            return MAX_FILL;
        }
        long scaled = (used * MAX_FILL + total - 1L) / total;
        return (int) Math.max(1L, Math.min((long) MAX_FILL, scaled));
    }

    @Override
    public int damageDropped(int metadata) {
        return 0;
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        TileEntity tile = world == null ? null : world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityVaultStorage) {
            return ((TileEntityVaultStorage) tile).comparatorOutput();
        }
        return 0;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        // Empty hand opens the window; any held item keeps its normal use (upgrade stones, blocks,
        // connectors), matching the original's useWithoutItem behaviour.
        if (player == null || world == null || NetworkBlocks.placesPart(player)) {
            return false;
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (held != null) {
            return false;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityVaultStorage)) {
            return false;
        }
        if (!world.isRemote) {
            player.openGui(SccPort.instance, GuiHandler.BASE + ConnectorLookup.STANDALONE, world, x, y, z);
        }
        return true;
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        TileEntity tile = world == null ? null : world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityVaultStorage) {
            drops.addAll(VaultStorage.dropStacks(this, (TileEntityVaultStorage) tile));
        } else {
            drops.add(new ItemStack(this, 1, 0));
        }
        return drops;
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        TileEntity tile = world == null ? null : world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityVaultStorage && !((TileEntityVaultStorage) tile).emptyStore()) {
            java.util.List<ItemStack> drops = VaultStorage.dropStacks(this, (TileEntityVaultStorage) tile);
            if (!drops.isEmpty() && drops.get(0) != null) {
                return drops.get(0);
            }
        }
        return new ItemStack(this, 1, 0);
    }

    /**
     * Takes the drops while the tile entity still exists. Forge 1.7.10 removes the block and its
     * tile entity before calling harvestBlock/getDrops, so waiting until then would drop an empty
     * block and lose everything stored inside.
     */
    @Override
    public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z, boolean willHarvest) {
        if (world != null && !world.isRemote) {
            TileEntity tile = world.getTileEntity(x, y, z);
            boolean creative = player != null && player.capabilities != null && player.capabilities.isCreativeMode;
            if (!creative || tile instanceof TileEntityVaultStorage && !((TileEntityVaultStorage) tile).emptyStore()) {
                dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            }
        }
        return super.removedByPlayer(world, player, x, y, z, willHarvest);
    }

    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {
        // removedByPlayer already dropped everything while the block entity was present.
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
            world.markBlockForUpdate(x, y, z);
        }
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbour) {
        if (world == null) {
            return;
        }
        if (world.isRemote) {
            world.markBlockRangeForRenderUpdate(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
        } else {
            NetworkCache.neighborChanged(world, x, y, z, neighbour);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        super.breakBlock(world, x, y, z, block, metadata);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    // Upgradable -----------------------------------------------------------------------------.

    @Override
    public SccTier tier() {
        return storageTier.tier();
    }

    @Override
    public Block upgradedBlock(SccTier target) {
        StorageTier matching = StorageTier.matching(target);
        return matching == null ? null : VaultStorage.block(vaultKind, matching);
    }
}
