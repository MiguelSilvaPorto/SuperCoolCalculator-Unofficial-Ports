/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Cradle core block adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files star/{StellarCradleBlock,GreatCradleBlock}.java and blockstates/{stellar_cradle,
 * big_stellar_cradle,huge_stellar_cradle}.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.facade.FacadeLight;
import io.github.miguelsilvaporto.sccport.parts.WrenchDrops;
import io.github.miguelsilvaporto.sccport.settings.BlockSettings;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;

/**
 * Core of the Stellar Cradle. The single block (size 3) and the great cradles (size 5 and 7)
 * share the same class; metadata bit 0 is formed and bit 1 is lit while a stage is live.
 */
public class BlockStellarCradle extends SettingsBlockContainer {

    public static final int META_FORMED = 1;
    public static final int META_LIT = 2;

    private final int size;

    public BlockStellarCradle() {
        this(3, "stellar_cradle");
    }

    protected BlockStellarCradle(int size, String name) {
        super(Material.iron);
        this.size = CradleCore.normalizeSize(size);
        setHardness(3.5F);
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setLightLevel(8.0F / 15.0F);
        setBlockName(name);
        setBlockTextureName(SccPort.MODID + ":cradle/altar_side");
    }

    public int size() {
        return size;
    }

    public static boolean isFormed(int metadata) {
        return (metadata & META_FORMED) != 0;
    }

    public static boolean isLit(int metadata) {
        return (metadata & META_LIT) != 0;
    }

    public static void setFormed(World world, int x, int y, int z, boolean formed) {
        setBit(world, x, y, z, META_FORMED, formed);
    }

    public static void setLit(World world, int x, int y, int z, boolean lit) {
        setBit(world, x, y, z, META_LIT, lit);
    }

    private static void setBit(World world, int x, int y, int z, int bit, boolean value) {
        if (world == null || !world.blockExists(x, y, z)) {
            return;
        }
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockStellarCradle)) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int next = value ? meta | bit : meta & ~bit;
        if (next != meta) {
            world.setBlockMetadataWithNotify(x, y, z, next, 2);
            FacadeLight.refresh(world, x, y, z);
        }
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityStellarCradle(size);
    }

    @Override
    public int getRenderType() {
        return CradleRendererIds.RENDER;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    private boolean formedAt(IBlockAccess world, int x, int y, int z) {
        return world != null && world.getBlockMetadata(x, y, z) >= 0 && isFormed(world.getBlockMetadata(x, y, z));
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        if (size > 3) {
            if (formedAt(world, x, y, z)) {
                setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 10.0F / 16.0F, 1.0F);
            } else {
                setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
            }
            return;
        }
        if (formedAt(world, x, y, z)) {
            setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 9.0F / 16.0F, 1.0F);
        } else {
            setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 11.0F / 16.0F, 1.0F);
        }
    }

    private static void addBox(List list, AxisAlignedBB mask, double minX, double minY, double minZ, double maxX,
        double maxY, double maxZ) {
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
        if (mask == null || mask.intersectsWith(box)) {
            list.add(box);
        }
    }

    @SuppressWarnings("unchecked")
    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list,
        Entity entity) {
        boolean formed = world != null && world.blockExists(x, y, z) && isFormed(world.getBlockMetadata(x, y, z));
        if (size > 3) {
            if (!formed) {
                addBox(list, mask, x, y, z, x + 1.0D, y + 1.0D, z + 1.0D);
                return;
            }
            addBox(list, mask, x, y, z, x + 1.0D, y + 6.0D / 16.0D, z + 1.0D);
            addBox(
                list,
                mask,
                x + 2.0D / 16.0D,
                y + 6.0D / 16.0D,
                z + 2.0D / 16.0D,
                x + 14.0D / 16.0D,
                y + 10.0D / 16.0D,
                z + 14.0D / 16.0D);
            return;
        }
        if (formed) {
            addBox(list, mask, x, y, z, x + 1.0D, y + 9.0D / 16.0D, z + 1.0D);
            return;
        }
        addBox(list, mask, x, y, z, x + 1.0D, y + 4.0D / 16.0D, z + 1.0D);
        addBox(
            list,
            mask,
            x + 1.0D / 16.0D,
            y + 4.0D / 16.0D,
            z + 1.0D / 16.0D,
            x + 15.0D / 16.0D,
            y + 11.0D / 16.0D,
            z + 15.0D / 16.0D);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        boolean formed = world != null && world.blockExists(x, y, z) && isFormed(world.getBlockMetadata(x, y, z));
        if (size > 3) {
            if (!formed) {
                return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D);
            }
            return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 10.0D / 16.0D, z + 1.0D);
        }
        double height = formed ? 9.0D : 11.0D;
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + height / 16.0D, z + 1.0D);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return isLit(world.getBlockMetadata(x, y, z)) ? 15 : 8;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player == null || world == null || NetworkBlocks.placesPart(player)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityStellarCradle)) {
            return false;
        }
        return open(world, x, y, z, player);
    }

    public static boolean open(World world, int x, int y, int z, EntityPlayer player) {
        if (world == null || player == null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (SccPort.instance != null) {
            player.openGui(SccPort.instance, SccPort.GUI_STELLAR_CRADLE, world, x, y, z);
        }
        return true;
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world != null && !world.isRemote) {
            io.github.miguelsilvaporto.sccport.storage.NetworkCache.invalidate(world);
        }
        notifyTile(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (world != null && !world.isRemote) {
            notifyTile(world, x, y, z);
        }
    }

    public static void notifyTile(World world, int x, int y, int z) {
        if (world == null || world.isRemote || !world.blockExists(x, y, z)) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityStellarCradle) {
            ((TileEntityStellarCradle) tile).nudgeSurvey();
        }
    }

    @Override
    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        if (world instanceof World && ((World) world).blockExists(x, y, z)) {
            TileEntity tile = ((World) world).getTileEntity(x, y, z);
            if (tile instanceof TileEntityStellarCradle) {
                return ((TileEntityStellarCradle) tile).core()
                    .dying() ? 15 : 0;
            }
        }
        return 0;
    }

    @Override
    public int isProvidingStrongPower(IBlockAccess world, int x, int y, int z, int side) {
        return isProvidingWeakPower(world, x, y, z, side);
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>(1);
        drops.add(BlockSettings.stackFor(this, world == null ? null : world.getTileEntity(x, y, z)));
        return drops;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        if (world != null && !world.isRemote) {
            CradleMultiblock.unformParts(world, x, y, z, size);
            io.github.miguelsilvaporto.sccport.storage.NetworkCache.invalidate(world);
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityStellarCradle) {
                TileEntityStellarCradle cradle = (TileEntityStellarCradle) tile;
                for (ItemStack stack : cradle.drain()) {
                    if (stack == null || stack.stackSize <= 0) {
                        continue;
                    }
                    if (WrenchDrops.record(stack)) {
                        continue;
                    }
                    EntityItem entity = new EntityItem(world, x + 0.5D, y + 0.5D, z + 0.5D, stack);
                    world.spawnEntityInWorld(entity);
                }
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        CradleBlockIcons.register(register);
        blockIcon = CradleBlockIcons.get("cradle/altar_side");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        IIcon icon = CradleBlockIcons.get("cradle/altar_side");
        return icon != null ? icon : blockIcon;
    }
}
