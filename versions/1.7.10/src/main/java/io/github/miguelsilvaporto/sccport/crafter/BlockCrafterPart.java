package io.github.miguelsilvaporto.sccport.crafter;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;

/** Shared base of the crafter_lattice and crafter_spire multiblock parts. */
public abstract class BlockCrafterPart extends Block {

    private final String textureName;

    protected BlockCrafterPart(String name, String texture) {
        super(Material.rock);
        this.textureName = texture;
        setBlockName(name);
        setBlockTextureName("scc_unofficial:" + texture);
        setCreativeTab(io.github.miguelsilvaporto.sccport.SccPort.tabStorage);
        setHardness(3.0F);
        setResistance(3.0F);
        setStepSound(soundTypeMetal);
    }

    @Override
    public int getRenderType() {
        return CrafterRendererIds.RENDER;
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
    public int damageDropped(int metadata) {
        return 0;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        io.github.miguelsilvaporto.sccport.crafter.client.CrafterIcons.register(register);
        blockIcon = register.registerIcon("scc_unofficial:" + textureName);
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        try {
            return light(CrafterMeta.formed(world.getBlockMetadata(x, y, z)));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    protected int light(boolean formed) {
        return 0;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world == null || player == null) {
            return false;
        }
        io.github.miguelsilvaporto.sccport.crafter.TileEntityGreatCrafter core = Multiblock.coreFor(world, x, y, z);
        if (core == null) {
            return false;
        }
        if (!world.isRemote
            && !SccSecurity.check(player, world, core.xCoord, core.yCoord, core.zCoord, SccSecurity.Right.BUILD)) {
            return true;
        }
        if (player.isSneaking()) {
            if (!world.isRemote) {
                SccNotices.actionBar(
                    player,
                    new net.minecraft.util.ChatComponentTranslation(
                        "scc.msg.crafter.info",
                        io.github.miguelsilvaporto.sccport.lang.ChatNumbers.args(
                            net.minecraft.util.EnumChatFormatting.AQUA + core.tier()
                                .id() + net.minecraft.util.EnumChatFormatting.RESET,
                            Integer.valueOf(core.capacity()),
                            Integer.valueOf(core.busySlots()),
                            Integer.valueOf(core.speed()))));
            }
            return true;
        }
        if (!world.isRemote) {
            CrafterGui.openGreat(player, world, core.xCoord, core.yCoord, core.zCoord);
        }
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        if (world != null && !world.isRemote) {
            TileEntityGreatCrafter core = Multiblock.coreFor(world, x, y, z);
            if (core != null) {
                core.unformStructure();
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
    }
}
