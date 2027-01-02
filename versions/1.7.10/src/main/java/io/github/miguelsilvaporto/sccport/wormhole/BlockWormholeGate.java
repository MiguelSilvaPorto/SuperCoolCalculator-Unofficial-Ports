/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Gate block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholeGateBlock.java and NetworkBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.client.FacadeXray;
import io.github.miguelsilvaporto.sccport.facade.FacadeBlockAccess;
import io.github.miguelsilvaporto.sccport.facade.FacadeHost;
import io.github.miguelsilvaporto.sccport.facade.FacadeItem;
import io.github.miguelsilvaporto.sccport.facade.FacadeLight;
import io.github.miguelsilvaporto.sccport.parts.ItemWrench;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** The Wormhole Gate base block: active metadata, redstone pulse, facade, drops and window. */
public class BlockWormholeGate extends SettingsBlockContainer {

    public static int renderId = 0;

    @SideOnly(Side.CLIENT)
    private IIcon iconSide;
    @SideOnly(Side.CLIENT)
    private IIcon iconSideActive;
    @SideOnly(Side.CLIENT)
    private IIcon iconTop;
    @SideOnly(Side.CLIENT)
    private IIcon iconTopActive;
    @SideOnly(Side.CLIENT)
    private IIcon iconBottom;

    public BlockWormholeGate() {
        super(Material.iron);
        setHardness(2.0F);
        // 1.7.10 multiplies explosion resistance by 0.6; 10.0 gives the original 6.0.
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setBlockName("wormhole_gate");
        setBlockTextureName(WormholeMod.MODID + ":wormhole_gate_side");
    }

    public static boolean active(int metadata) {
        return (metadata & 1) != 0;
    }

    public static int withActive(int metadata, boolean active) {
        return active ? (metadata | 1) : (metadata & ~1);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityWormholeGate();
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        iconSide = register.registerIcon(WormholeMod.MODID + ":wormhole_gate_side");
        iconSideActive = register.registerIcon(WormholeMod.MODID + ":wormhole_gate_side_active");
        iconTop = register.registerIcon(WormholeMod.MODID + ":wormhole_gate_top");
        iconTopActive = register.registerIcon(WormholeMod.MODID + ":wormhole_gate_top_active");
        iconBottom = register.registerIcon(WormholeMod.MODID + ":wormhole_gate_bottom");
        blockIcon = iconSide;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int metadata) {
        return iconFor(side, active(metadata));
    }

    @Override
    public int getRenderType() {
        return renderId;
    }

    @Override
    public int getRenderBlockPass() {
        return 1;
    }

    @Override
    public boolean canRenderInPass(int pass) {
        return pass == 0 || pass == 1;
    }

    @Override
    public int getLightOpacity() {
        return 15;
    }

    @Override
    public int getLightOpacity(IBlockAccess world, int x, int y, int z) {
        TileEntity tile = FacadeBlockAccess.tileAt(world, x, y, z);
        if (tile instanceof FacadeHost) {
            FacadeHost host = (FacadeHost) tile;
            if (host.hasFacade()) {
                return FacadeLight.opacity(world, x, y, z, host.facadeBlock());
            }
        }
        return 15;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        TileEntity tile = FacadeBlockAccess.tileAt(world, x, y, z);
        if (tile instanceof TileEntityWormholeGate) {
            TileEntityWormholeGate gate = (TileEntityWormholeGate) tile;
            if (gate.hasFacade() && !FacadeXray.hidesFacade()) {
                net.minecraft.block.Block facade = gate.facadeBlock();
                if (facade != null) {
                    IIcon icon = facade.getIcon(side, gate.facadeMeta());
                    if (icon == null) {
                        icon = facade.getIcon(world, x, y, z, side);
                    }
                    if (icon != null) {
                        return icon;
                    }
                }
            }
        }
        return iconFor(side, active(world.getBlockMetadata(x, y, z)));
    }

    @SideOnly(Side.CLIENT)
    private IIcon iconFor(int side, boolean active) {
        if (side == 0) {
            return iconBottom;
        }
        if (side == 1) {
            return active ? iconTopActive : iconTop;
        }
        return active ? iconSideActive : iconSide;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        return true;
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return active(world.getBlockMetadata(x, y, z)) ? 7 : 0;
    }

    @Override
    public int getLightValue() {
        return 0;
    }

    @Override
    public boolean canProvidePower() {
        return true;
    }

    @Override
    public boolean isSideSolid(IBlockAccess world, int x, int y, int z, ForgeDirection side) {
        // Full metal block: 1.7.10's default isNormalCube() excludes power sources, which would
        // make the gate top unable to hold the arrival spot on top of itself.
        return true;
    }

    @Override
    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        return pulsing(world, x, y, z) ? 15 : 0;
    }

    @Override
    public int isProvidingStrongPower(IBlockAccess world, int x, int y, int z, int side) {
        return pulsing(world, x, y, z) ? 15 : 0;
    }

    private static boolean pulsing(IBlockAccess world, int x, int y, int z) {
        try {
            TileEntity tile = world.getTileEntity(x, y, z);
            return tile instanceof TileEntityWormholeGate && ((TileEntityWormholeGate) tile).pulsing();
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world == null || player == null || player.isSneaking()) {
            return false;
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (held != null && held.getItem() instanceof ItemWrench) {
            return false;
        }
        if (held != null && held.getItem() instanceof ItemWormholeRemote) {
            return false;
        }
        if (NetworkBlocks.placesPart(player)) {
            return false;
        }
        if (held != null && held.getItem() instanceof net.minecraft.item.ItemBlock
            || NetworkBlocks.isUsedOnBlocks(held)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!(player instanceof EntityPlayerMP)) {
            return false;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityWormholeGate)) {
            return false;
        }
        openMenu((EntityPlayerMP) player, (TileEntityWormholeGate) tile);
        return true;
    }

    /** Refreshes the gate and opens its window; used by the base block and the tunnel click packet. */
    public static void openMenu(EntityPlayerMP player, TileEntityWormholeGate gate) {
        if (player == null || gate == null || gate.getWorldObj() == null || gate.getWorldObj().isRemote) {
            return;
        }
        if (!SccSecurity
            .check(player, gate.getWorldObj(), gate.xCoord, gate.yCoord, gate.zCoord, SccSecurity.Right.BUILD)) {
            return;
        }
        gate.refresh();
        if (!WormholeNetworks.visit(gate.getWorldObj(), gate.xCoord, gate.yCoord, gate.zCoord)
            .online()) {
            WormholeText.warn(player, "scc.msg.wormhole.offline");
        }
        player.openGui(
            WormholeMod.instance,
            WormholeMod.GUI_GATE,
            gate.getWorldObj(),
            gate.xCoord,
            gate.yCoord,
            gate.zCoord);
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, net.minecraft.block.Block neighbour) {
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
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (world == null || world.isRemote || stack == null) {
            return;
        }
        if (stack.hasDisplayName()) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityWormholeGate) {
                ((TileEntityWormholeGate) tile).setLabel(stack.getDisplayName());
            }
        }
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = super.getDrops(world, x, y, z, metadata, fortune);
        TileEntity tile = world == null ? null : world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityWormholeGate) {
            TileEntityWormholeGate gate = (TileEntityWormholeGate) tile;
            if (!gate.label()
                .isEmpty()) {
                for (ItemStack stack : drops) {
                    if (stack != null && stack.getItem() == Item.getItemFromBlock(this)) {
                        stack.setStackDisplayName(gate.label());
                    }
                }
            }
            if (gate.hasFacade()) {
                net.minecraft.block.Block facade = gate.facadeBlock();
                if (facade != null) {
                    drops.add(FacadeItem.of(facade, gate.facadeMeta()));
                }
            }
        }
        return drops;
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        ItemStack stack = new ItemStack(this, 1, 0);
        TileEntity tile = world == null ? null : world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityWormholeGate) {
            String label = ((TileEntityWormholeGate) tile).label();
            if (!label.isEmpty()) {
                stack.setStackDisplayName(label);
            }
        }
        return stack;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, net.minecraft.block.Block block, int metadata) {
        if (world != null && !world.isRemote) {
            int dimension = world.provider == null ? 0 : world.provider.dimensionId;
            WormholeGates gates = WormholeGates.get(world);
            if (gates != null) {
                gates.remove(dimension, x, y, z);
            }
            NetworkCache.invalidate(world);
        }
        super.breakBlock(world, x, y, z, block, metadata);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if (world == null || random == null || !active(world.getBlockMetadata(x, y, z))) {
            return;
        }
        int color = 0;
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityWormholeGate) {
            color = ((TileEntityWormholeGate) tile).portalColor();
        }
        WormholeMod.proxy.gateParticles(world, x, y, z, random, color);
    }
}
