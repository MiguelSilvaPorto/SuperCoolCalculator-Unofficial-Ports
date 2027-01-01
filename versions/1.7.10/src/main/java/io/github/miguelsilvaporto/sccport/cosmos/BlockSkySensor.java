/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Sky Sensor block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * cosmos/SkySensorBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.ArrayList;

import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.settings.BlockSettings;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;

/** Half-slab sky sensor: gives redstone and comparator output from the sky calculation. */
public class BlockSkySensor extends SettingsBlockContainer implements CosmosTooltip {

    private IIcon iconSide;
    private IIcon iconSideOn;
    private IIcon iconTop;
    private IIcon iconTopOn;

    public BlockSkySensor() {
        super(Material.iron);
        setHardness(1.5F);
        // 1.7.10 resistance 10 -> 6.0, the original 1.5/6.0.
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.5F, 1.0F);
        setBlockName("sky_sensor");
        setBlockTextureName(CosmosMod.MODID + ":sky_sensor_side");
        setHarvestLevel("pickaxe", 0);
        setLightOpacity(0);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntitySkySensor();
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return world.getBlockMetadata(x, y, z) > 0 ? 7 : 0;
    }

    @Override
    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        return world.getBlockMetadata(x, y, z);
    }

    @Override
    public int isProvidingStrongPower(IBlockAccess world, int x, int y, int z, int side) {
        return world.getBlockMetadata(x, y, z);
    }

    @Override
    public boolean canProvidePower() {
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
        return tile instanceof TileEntitySkySensor ? ((TileEntitySkySensor) tile).analog() : 0;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player == null || world == null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntitySkySensor)) {
            return false;
        }
        if (CosmosMod.instance != null) {
            player.openGui(CosmosMod.instance, CosmosMod.GUI_SKY_SENSOR, world, x, y, z);
        }
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        iconSide = register.registerIcon(CosmosMod.MODID + ":sky_sensor_side");
        iconSideOn = register.registerIcon(CosmosMod.MODID + ":sky_sensor_side_on");
        iconTop = register.registerIcon(CosmosMod.MODID + ":sky_sensor_top");
        iconTopOn = register.registerIcon(CosmosMod.MODID + ":sky_sensor_top_on");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        boolean on = metadata > 0;
        if (side == 0 || side == 1) {
            return on ? iconTopOn : iconTop;
        }
        return on ? iconSideOn : iconSide;
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        TileEntity tile = world == null || !world.blockExists(x, y, z) ? null : world.getTileEntity(x, y, z);
        drops.add(BlockSettings.stackFor(this, tile));
        return drops;
    }

    @Override
    public String[] tooltipKeys() {
        return new String[] { "scc.sky_sensor.tip.1", "scc.sky_sensor.tip.2" };
    }
}
