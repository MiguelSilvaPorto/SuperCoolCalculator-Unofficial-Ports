/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Star Quarry block adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/network/StarQuarryBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.parts.WrenchDrops;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Six-tier Star Quarry core: front faces the player, area lies behind it. */
public class BlockStarQuarry extends SettingsBlockContainer {

    public static final int FACING_MASK = 3;
    public static final int META_ACTIVE = 4;

    private final SccTier tier;
    @SideOnly(Side.CLIENT)
    private IIcon iconFront;
    @SideOnly(Side.CLIENT)
    private IIcon iconSide;
    @SideOnly(Side.CLIENT)
    private IIcon iconTop;
    @SideOnly(Side.CLIENT)
    private IIcon iconBottom;

    public BlockStarQuarry(SccTier tier) {
        super(Material.iron);
        this.tier = tier == null ? SccTier.BASIC : tier;
        setHardness(2.0F);
        // Original strength(2.0, 6.0); 1.7.10 divides resistance by 5 and multiplies by 3.
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName(tier == null || this.tier == SccTier.BASIC ? "star_quarry" : "star_quarry_" + this.tier.id());
        setBlockTextureName(SccPort.MODID + ":star_quarry_" + this.tier.id() + "_front");
    }

    public SccTier tier() {
        return tier;
    }

    public static QuarryEngine.Stats statsFor(SccTier tier) {
        return QuarryEngine.statsFor(tier);
    }

    public static int surveySide(int maxSide) {
        return QuarryEngine.surveySide(maxSide);
    }

    public static int facingOf(int metadata) {
        return metadata & FACING_MASK;
    }

    public static boolean isActive(int metadata) {
        return (metadata & META_ACTIVE) != 0;
    }

    /** 0 north, 1 east, 2 south, 3 west: the front faces the player placing the core. */
    public static int facingFromYaw(float yaw) {
        return MathHelper.floor_double(yaw * 4.0F / 360.0F + 0.5D) & 3;
    }

    public static int facingSide(int facing) {
        switch (facing & 3) {
            case 0:
                return 2; // north
            case 1:
                return 5; // east
            case 2:
                return 3; // south
            default:
                return 4; // west
        }
    }

    public static void setActive(World world, int x, int y, int z, boolean active) {
        if (world == null || !world.blockExists(x, y, z)) {
            return;
        }
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockStarQuarry)) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int next = active ? meta | META_ACTIVE : meta & ~META_ACTIVE;
        if (next != meta) {
            world.setBlockMetadataWithNotify(x, y, z, next, 2);
        }
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityStarQuarry(tier);
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return world != null && isActive(world.getBlockMetadata(x, y, z)) ? 9 : 4;
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        int facing = 0;
        if (placer != null) {
            facing = facingFromYaw(placer.rotationYaw);
        }
        if (world != null) {
            int meta = world.getBlockMetadata(x, y, z);
            int next = (meta & ~FACING_MASK) | facing;
            if (next != meta) {
                world.setBlockMetadataWithNotify(x, y, z, next, 2);
            }
        }
        if (world != null && !world.isRemote
            && world.blockExists(x, y, z)
            && world.getTileEntity(x, y, z) instanceof TileEntityStarQuarry) {
            TileEntityStarQuarry tile = (TileEntityStarQuarry) world.getTileEntity(x, y, z);
            tile.core()
                .setFacing(facing);
            if (placer instanceof EntityPlayer && tile.core()
                .owner() == null) {
                tile.core()
                    .setOwner((EntityPlayer) placer);
            }
            tile.syncNow();
        }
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
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityStarQuarry)) {
            return false;
        }
        TileEntityStarQuarry quarry = (TileEntityStarQuarry) tile;
        if (quarry.core()
            .owner() == null) {
            quarry.core()
                .setOwner(player);
        }
        if (SccPort.instance != null) {
            player.openGui(SccPort.instance, Sky.GUI_STAR_QUARRY, world, x, y, z);
        }
        return true;
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        if (world == null || !world.blockExists(x, y, z)) {
            return 0;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        return tile instanceof TileEntityStarQuarry ? ((TileEntityStarQuarry) tile).comparatorLevel() : 0;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        if (world != null && !world.isRemote) {
            TileEntity tile = null;
            if (world.blockExists(x, y, z)) {
                tile = world.getTileEntity(x, y, z);
            }
            if (tile instanceof TileEntityStarQuarry) {
                List<ItemStack> drops = ((TileEntityStarQuarry) tile).drain();
                for (ItemStack stack : drops) {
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
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>(1);
        net.minecraft.item.Item item = Sky.blockItem(this);
        if (item != null) {
            ItemStack stack = new ItemStack(item, 1, facingOf(metadata));
            TileEntity tile = world == null ? null : world.getTileEntity(x, y, z);
            io.github.miguelsilvaporto.sccport.settings.BlockSettings.attach(tile, stack);
            if (tile instanceof TileEntityStarQuarry) {
                NBTTagCompound extras = ((TileEntityStarQuarry) tile).captureItemExtras();
                if (!extras.hasNoTags()) {
                    NBTTagCompound blockTag = io.github.miguelsilvaporto.sccport.settings.BlockSettings
                        .blockEntityTagOf(stack);
                    if (blockTag == null) {
                        blockTag = new NBTTagCompound();
                    }
                    if (extras.hasKey("energy", 99)) {
                        blockTag.setInteger("energy", extras.getInteger("energy"));
                    }
                    io.github.miguelsilvaporto.sccport.settings.BlockSettings.putBlockEntityTag(stack, blockTag);
                }
            }
            drops.add(stack);
        }
        return drops;
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        net.minecraft.item.Item item = Sky.blockItem(this);
        if (item == null) {
            return null;
        }
        int facing = world == null ? 0 : facingOf(world.getBlockMetadata(x, y, z));
        ItemStack stack = new ItemStack(item, 1, facing);
        return io.github.miguelsilvaporto.sccport.settings.BlockSettings
            .attach(world == null ? null : world.getTileEntity(x, y, z), stack);
    }

    @Override
    protected void restoreItemContents(TileEntity tile, ItemStack stack) {
        if (tile instanceof TileEntityStarQuarry) {
            ((TileEntityStarQuarry) tile)
                .applyItemExtras(io.github.miguelsilvaporto.sccport.settings.BlockSettings.blockEntityTagOf(stack));
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        String path = SccPort.MODID + ":star_quarry_" + tier.id() + "_";
        iconFront = register.registerIcon(path + "front");
        iconSide = register.registerIcon(path + "side");
        iconTop = register.registerIcon(path + "top");
        iconBottom = register.registerIcon(path + "bottom");
        blockIcon = iconFront;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        if (side == 0) {
            return iconBottom != null ? iconBottom : blockIcon;
        }
        if (side == 1) {
            return iconTop != null ? iconTop : blockIcon;
        }
        if (iconFront == null) {
            return blockIcon;
        }
        int facing = metadata == 0 && side == 2 && iconFront != null ? 0 : facingOf(metadata);
        return side == facingSide(facing) ? iconFront : iconSide;
    }
}
