/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Energizing Socket block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * compat/powah/EnergizingSocketBlock.java and PowahSocket.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.parts.WrenchDrops;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** Compact SCC base for RF receivers; 8 RF rod slots, internal buffer and beam renderer. */
public class BlockEnergizingSocket extends SettingsBlockContainer {

    public static int renderId = -1;

    @SideOnly(Side.CLIENT)
    private static IIcon sideIcon;
    @SideOnly(Side.CLIENT)
    private static IIcon topIcon;
    @SideOnly(Side.CLIENT)
    private static IIcon bottomIcon;
    @SideOnly(Side.CLIENT)
    private static IIcon pillarIcon;
    @SideOnly(Side.CLIENT)
    private static IIcon floorIcon;

    public BlockEnergizingSocket() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(10.0F); // 1.7.10 explosion resistance 6.0
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setLightLevel(4.0F / 15.0F);
        setBlockName("energizing_socket");
        setBlockTextureName(ToolsMod.MODID + ":energizing_socket_side");
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return SocketCompat.createTile();
    }

    @Override
    public int getRenderType() {
        return renderId;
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
    public int getRenderBlockPass() {
        return 0;
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world == null || player == null) {
            return false;
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (held != null && SocketRods.isRod(held)) {
            if (world.isRemote) {
                return true;
            }
            TileEntity tile = world.getTileEntity(x, y, z);
            if (!(tile instanceof TileEntityEnergizingSocket)) {
                return false;
            }
            TileEntityEnergizingSocket socket = (TileEntityEnergizingSocket) tile;
            if (socket.insertRod(held)) {
                if (player.capabilities == null || !player.capabilities.isCreativeMode) {
                    held.stackSize--;
                    if (held.stackSize <= 0) {
                        player.inventory.mainInventory[player.inventory.currentItem] = null;
                    }
                    PlayerItems.changed(player);
                }
                world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, stepSound.func_150496_b(), 0.7F, 1.4F);
                return true;
            }
            StellarPocket.message(player, EnumChatFormatting.GRAY, "scc.socket.full");
            return true;
        }
        if (held != null && (held.getItem() instanceof ItemBlock || NetworkBlocks.placesPart(player))) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (ToolsMod.instance != null) {
            player.openGui(ToolsMod.instance, ToolsGuiHandler.GUI_SOCKET, world, x, y, z);
        }
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityEnergizingSocket && !world.isRemote) {
            TileEntityEnergizingSocket socket = (TileEntityEnergizingSocket) tile;
            List<ItemStack> drops = socket.drainRods();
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
            socket.releaseEnergyToNetwork();
        }
        super.breakBlock(world, x, y, z, block, metadata);
        if (!world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (!world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbour) {
        if (world.isRemote) {
            world.markBlockRangeForRenderUpdate(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
        } else {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        sideIcon = register.registerIcon(ToolsMod.MODID + ":energizing_socket_side");
        topIcon = register.registerIcon(ToolsMod.MODID + ":energizing_socket_top");
        bottomIcon = register.registerIcon(ToolsMod.MODID + ":energizing_socket_bottom");
        pillarIcon = register.registerIcon(ToolsMod.MODID + ":energizing_socket_pillar");
        floorIcon = register.registerIcon(ToolsMod.MODID + ":energizing_socket_floor");
        blockIcon = sideIcon;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        if (side == 1) {
            return topIcon;
        }
        if (side == 0) {
            return bottomIcon;
        }
        return sideIcon;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        return getIcon(side, world.getBlockMetadata(x, y, z));
    }

    @SideOnly(Side.CLIENT)
    public static IIcon sideIcon() {
        return sideIcon;
    }

    @SideOnly(Side.CLIENT)
    public static IIcon topIcon() {
        return topIcon;
    }

    @SideOnly(Side.CLIENT)
    public static IIcon bottomIcon() {
        return bottomIcon;
    }

    @SideOnly(Side.CLIENT)
    public static IIcon pillarIcon() {
        return pillarIcon;
    }

    @SideOnly(Side.CLIENT)
    public static IIcon floorIcon() {
        return floorIcon;
    }
}
