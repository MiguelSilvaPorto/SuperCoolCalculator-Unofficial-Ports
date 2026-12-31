/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Chrono Dial block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ChronoDialBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.ArrayList;

import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.settings.BlockSettings;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;

/** Stepped pedestal with a clockwork armillary sphere; one working dial per dimension. */
public class BlockChronoDial extends SettingsBlockContainer {

    private IIcon iconSide;
    private IIcon iconTop;
    private IIcon iconBottom;
    private IIcon iconFrame;

    public BlockChronoDial() {
        super(Material.iron);
        setHardness(2.0F);
        // 1.7.10 scales resistance by 3/5, so 10 gives the original 6.0.
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setLightLevel(5.0F / 15.0F);
        setBlockBounds(1.0F / 16.0F, 0.0F, 1.0F / 16.0F, 15.0F / 16.0F, 9.0F / 16.0F, 15.0F / 16.0F);
        setBlockName("chrono_dial");
        setBlockTextureName(CosmosMod.MODID + ":planetarium_side");
        setHarvestLevel("pickaxe", 0);
        setLightOpacity(0);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityChronoDial();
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
    public int getRenderType() {
        return 0;
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (world == null || world.isRemote || !(placer instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) placer;
        TileEntity found = world.getTileEntity(x, y, z);
        if (!(found instanceof TileEntityChronoDial)) {
            return;
        }
        TileEntityChronoDial dial = (TileEntityChronoDial) found;
        String name = player.getGameProfile() == null ? player.getCommandSenderName()
            : player.getGameProfile()
                .getName();
        dial.setOwner(player.getUniqueID(), name);
        TileEntityChronoDial leader = TileEntityChronoDial.leaderOf(world, x, y, z);
        if (leader != null) {
            ChatComponentTranslation message = new ChatComponentTranslation(
                "scc.chrono.other.placed",
                leader.ownerText(),
                Integer.valueOf(leader.xCoord),
                Integer.valueOf(leader.yCoord),
                Integer.valueOf(leader.zCoord));
            message.getChatStyle()
                .setColor(EnumChatFormatting.GOLD);
            player.addChatMessage(message);
        }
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
        if (!world.isRemote && !SccSecurity.check(player, world, x, y, z, SccSecurity.Right.BUILD)) {
            return true;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityChronoDial)) {
            return false;
        }
        if (!world.isRemote && CosmosMod.instance != null) {
            player.openGui(CosmosMod.instance, CosmosMod.GUI_CHRONO_DIAL, world, x, y, z);
        }
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        iconSide = register.registerIcon(CosmosMod.MODID + ":planetarium_side");
        iconTop = register.registerIcon(CosmosMod.MODID + ":planetarium_top");
        iconBottom = register.registerIcon(CosmosMod.MODID + ":planetarium_bottom");
        iconFrame = register.registerIcon(CosmosMod.MODID + ":planetarium_frame");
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
        return iconSide != null ? iconSide : iconFrame;
    }
}
