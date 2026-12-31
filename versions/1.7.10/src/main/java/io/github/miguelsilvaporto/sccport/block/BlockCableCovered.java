/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Covered cable block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/FacadeShell.java and the COVERED block state of CableBlock/CableBusBlock.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.block;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.facade.FacadeBlockAccess;
import io.github.miguelsilvaporto.sccport.facade.FacadeLight;

/**
 * The same cable block while a facade covers it: one full cube for light, hit boxes and
 * collision, while the tile entity, parts and panels stay untouched underneath. An opaque
 * facade uses the opaque instance and a transparent one (glass, leaves) uses the clear
 * instance so real neighbours keep their faces and ambient occlusion behaves like the
 * original facade block. Registered without an item; the item is always the plain cable.
 */
public class BlockCableCovered extends BlockCable {

    private final boolean opaque;
    private final int renderPass;

    public BlockCableCovered() {
        this(true, 0);
    }

    public BlockCableCovered(boolean opaque, int renderPass) {
        super();
        this.opaque = opaque;
        this.renderPass = renderPass;
        setLightOpacity(opaque ? 15 : 0);
    }

    @Override
    public boolean isOpaqueCube() {
        return opaque;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return opaque;
    }

    @Override
    public boolean isNormalCube() {
        return opaque;
    }

    @Override
    public boolean isNormalCube(IBlockAccess world, int x, int y, int z) {
        return opaque;
    }

    @Override
    public boolean isSideSolid(IBlockAccess world, int x, int y, int z, ForgeDirection side) {
        return true;
    }

    @Override
    public float getAmbientOcclusionLightValue() {
        return opaque ? 0.2F : 1.0F;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public int getRenderBlockPass() {
        return renderPass;
    }

    @Override
    public boolean canRenderInPass(int pass) {
        if (opaque) {
            return pass == 0;
        }
        return pass == 0 || pass == 1;
    }

    @Override
    public int getLightOpacity() {
        return opaque ? 15 : 0;
    }

    @Override
    public int getLightOpacity(IBlockAccess world, int x, int y, int z) {
        if (opaque) {
            return 15;
        }
        TileEntityCable cable = FacadeBlockAccess.cableAt(world, x, y, z);
        if (cable == null || !cable.hasFacade()) {
            return 0;
        }
        return FacadeLight.opacity(world, x, y, z, cable.facadeBlock());
    }

    @Override
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        ForgeDirection direction = ForgeDirection.getOrientation(side);
        TileEntityCable cable = FacadeBlockAccess
            .cableAt(world, x - direction.offsetX, y - direction.offsetY, z - direction.offsetZ);
        if (cable != null && cable.hasFacade()) {
            try {
                return cable.facadeBlock()
                    .shouldSideBeRendered(FacadeBlockAccess.of(world), x, y, z, side);
            } catch (RuntimeException | LinkageError ignored) {
                return true;
            }
        }
        return true;
    }

    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List<AxisAlignedBB> list,
        Entity collider) {
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D);
        if (mask.intersectsWith(box)) {
            list.add(box);
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        BlockIcons.register(register);
        blockIcon = BlockIcons.cable;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int meta) {
        return BlockIcons.cable;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        TileEntityCable cable = FacadeBlockAccess.cableAt(world, x, y, z);
        if (cable != null && cable.hasFacade()) {
            Block facade = cable.facadeBlock();
            int meta = cable.facadeMeta();
            try {
                IIcon icon = facade.getIcon(FacadeBlockAccess.of(world), x, y, z, side);
                if (icon != null) {
                    return icon;
                }
            } catch (RuntimeException | LinkageError ignored) {
                // Fall through to the metadata-only icon and then the cable texture.
            }
            try {
                IIcon icon = facade.getIcon(side, meta);
                if (icon != null) {
                    return icon;
                }
            } catch (RuntimeException | LinkageError ignored) {
                // Fall through to the cable texture.
            }
        }
        return BlockIcons.cable;
    }
}
