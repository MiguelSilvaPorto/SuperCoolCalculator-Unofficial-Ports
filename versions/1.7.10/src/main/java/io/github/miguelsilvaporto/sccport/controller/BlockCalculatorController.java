package io.github.miguelsilvaporto.sccport.controller;

import java.util.ArrayList;

import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.settings.BlockSettings;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/**
 * Calculator Controller block. The heart of a network: it joins cables and storage connectors
 * like the original's controller and opens its window on right click. Adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), {@code CalculatorControllerBlock.java}.
 */
public class BlockCalculatorController extends SettingsBlockContainer {

    public static final int META_ACTIVE = 1;

    public static IIcon side;
    public static IIcon sideActive;
    public static IIcon top;
    public static IIcon topActive;
    public static IIcon bottom;

    public BlockCalculatorController() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(6.0F);
        setStepSound(soundTypeMetal);
        setBlockName("calculator_controller");
        setBlockTextureName(SccPort.MODID + ":calculator_controller");
    }

    public static boolean isActive(int metadata) {
        return (metadata & META_ACTIVE) != 0;
    }

    /** Metadata with the active bit set or cleared, as the original ACTIVE block state. */
    public static int withActive(int metadata, boolean active) {
        return active ? metadata | META_ACTIVE : metadata & ~META_ACTIVE;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityCalculatorController();
    }

    @Override
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        side = register.registerIcon(SccPort.MODID + ":calculator_controller");
        sideActive = register.registerIcon(SccPort.MODID + ":calculator_controller_active");
        top = register.registerIcon(SccPort.MODID + ":calculator_controller_top");
        topActive = register.registerIcon(SccPort.MODID + ":calculator_controller_top_active");
        bottom = register.registerIcon(SccPort.MODID + ":calculator_controller_bottom");
        blockIcon = side;
    }

    @Override
    public IIcon getIcon(int sideIndex, int metadata) {
        boolean active = isActive(metadata);
        if (sideIndex == 0) {
            return bottom;
        }
        if (sideIndex == 1) {
            return active ? topActive : top;
        }
        return active ? sideActive : side;
    }

    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int sideIndex) {
        return getIcon(sideIndex, world.getBlockMetadata(x, y, z));
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (world == null || world.isRemote || !(placer instanceof EntityPlayer)) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityCalculatorController) {
            EntityPlayer player = (EntityPlayer) placer;
            String name = player.getGameProfile() == null ? player.getCommandSenderName()
                : player.getGameProfile()
                    .getName();
            ((TileEntityCalculatorController) tile).setOwner(player.getUniqueID(), name);
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int sideIndex, float hitX,
        float hitY, float hitZ) {
        if (player == null || world == null || NetworkBlocks.placesPart(player)) {
            return false;
        }
        if (!world.isRemote && !io.github.miguelsilvaporto.sccport.security.SccSecurity
            .check(player, world, x, y, z, io.github.miguelsilvaporto.sccport.security.SccSecurity.Right.BUILD)) {
            return true;
        }
        if (world.isRemote) {
            if (!io.github.miguelsilvaporto.sccport.gear.GearLink
                .attemptsLink(player, player.getCurrentEquippedItem(), world, x, y, z)) {
                // the window is client code; naming it here would stop a dedicated server from starting
                SccPort.proxy.openController(world, x, y, z);
            }
        }
        return true;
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
    public void onNeighborBlockChange(World world, int x, int y, int z, net.minecraft.block.Block neighbour) {
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        TileEntity tile = world == null ? null : world.getTileEntity(x, y, z);
        ItemStack stack = BlockSettings.stackFor(this, tile);
        if (tile instanceof TileEntityCalculatorController) {
            NBTTagCompound extras = ((TileEntityCalculatorController) tile).captureItemExtras();
            if (!extras.hasNoTags()) {
                NBTTagCompound blockTag = BlockSettings.blockEntityTagOf(stack);
                if (blockTag == null) {
                    blockTag = new NBTTagCompound();
                }
                if (extras.hasKey("energy", 99)) {
                    blockTag.setInteger("energy", extras.getInteger("energy"));
                }
                if (extras.hasKey("upgradeRun", 10)) {
                    blockTag.setTag(
                        "upgradeRun",
                        extras.getCompoundTag("upgradeRun")
                            .copy());
                }
                BlockSettings.putBlockEntityTag(stack, blockTag);
            }
        }
        drops.add(stack);
        return drops;
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        return BlockSettings.stackFor(this, world == null ? null : world.getTileEntity(x, y, z));
    }

    @Override
    protected void restoreItemContents(TileEntity tile, ItemStack stack) {
        if (tile instanceof TileEntityCalculatorController) {
            ((TileEntityCalculatorController) tile).applyItemExtras(BlockSettings.blockEntityTagOf(stack));
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, net.minecraft.block.Block block, int metadata) {
        super.breakBlock(world, x, y, z, block, metadata);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }
}
