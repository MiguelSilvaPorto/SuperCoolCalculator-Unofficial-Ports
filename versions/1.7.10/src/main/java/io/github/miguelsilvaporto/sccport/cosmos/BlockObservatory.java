/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Observatory block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ObservatoryBlock.java.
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
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.settings.BlockSettings;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;

/** Observatory pedestal with a dome; right-click opens the factory window. */
public class BlockObservatory extends SettingsBlockContainer implements CosmosTooltip {

    private IIcon iconSide;
    private IIcon iconSideActive;
    private IIcon iconTop;
    private IIcon iconBottom;

    public BlockObservatory() {
        super(Material.iron);
        setHardness(3.0F);
        // 1.7.10 scales resistance by 3/5, so 10 gives the original 6.0.
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 15.0F / 16.0F, 1.0F);
        setBlockName("stellar_observatory");
        setBlockTextureName(CosmosMod.MODID + ":observatory_side");
        setHarvestLevel("pickaxe", 0);
        setLightOpacity(0);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityObservatory();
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
        return world.getBlockMetadata(x, y, z) > 0 ? 9 : 3;
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        TileEntity tile = world == null || !world.blockExists(x, y, z) ? null : world.getTileEntity(x, y, z);
        drops.add(BlockSettings.stackFor(this, tile));
        return drops;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player == null || world == null) {
            return false;
        }
        if (!world.isRemote && !SccSecurity.check(player, world, x, y, z, SccSecurity.Right.TAKE)) {
            return true;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityObservatory)) {
            return false;
        }
        if (!world.isRemote && CosmosMod.instance != null) {
            player.openGui(CosmosMod.instance, CosmosMod.GUI_OBSERVATORY, world, x, y, z);
        }
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        iconSide = register.registerIcon(CosmosMod.MODID + ":observatory_side");
        iconSideActive = register.registerIcon(CosmosMod.MODID + ":observatory_side_active");
        iconTop = register.registerIcon(CosmosMod.MODID + ":observatory_top");
        iconBottom = register.registerIcon(CosmosMod.MODID + ":observatory_bottom");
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
        return metadata > 0 ? iconSideActive : iconSide;
    }

    @Override
    public String[] tooltipKeys() {
        return new String[] { "scc.jei.observatory" };
    }
}
