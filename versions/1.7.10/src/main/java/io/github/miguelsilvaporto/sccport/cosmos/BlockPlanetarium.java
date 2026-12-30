/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Planetarium block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/PlanetariumBlock.java.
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
import net.minecraft.util.IChatComponent;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.settings.BlockSettings;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;

/** Control centre of Stellar Gear, Orbit Formation and Little Stars. */
public class BlockPlanetarium extends SettingsBlockContainer implements CosmosTooltip {

    private IIcon iconSide;
    private IIcon iconTop;
    private IIcon iconBottom;

    public BlockPlanetarium() {
        super(Material.iron);
        setHardness(3.5F);
        // 1.7.10 scales resistance by 3/5, so 10 gives the original 6.0.
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 15.0F / 16.0F, 1.0F);
        setBlockName("planetarium");
        setBlockTextureName(CosmosMod.MODID + ":planetarium_side");
        setLightLevel(7.0F / 15.0F);
        setHarvestLevel("pickaxe", 0);
        setLightOpacity(0);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityPlanetarium();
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
        return 7;
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (world == null || world.isRemote || !(placer instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) placer;
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityPlanetarium) {
            String name = player.getGameProfile() == null ? player.getCommandSenderName()
                : player.getGameProfile()
                    .getName();
            ((TileEntityPlanetarium) tile).setOwner(player.getUniqueID(), name);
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
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityPlanetarium)) {
            return false;
        }
        TileEntityPlanetarium planetarium = (TileEntityPlanetarium) tile;
        if (world.isRemote) {
            return true;
        }
        if (!planetarium.mayUse(player)) {
            player.addChatMessage(
                chat(
                    "scc.planetarium.notyours",
                    EnumChatFormatting.GRAY,
                    planetarium.ownerText()));
            return true;
        }
        if (player.isSneaking()) {
            boolean next = !planetarium.projection();
            planetarium.setProjection(next);
            player.addChatMessage(
                chat(
                    next ? "scc.planetarium.projection.on" : "scc.planetarium.projection.off",
                    EnumChatFormatting.GOLD));
            ServerSounds.playAt(
                world,
                x + 0.5D,
                y + 0.8D,
                z + 0.5D,
                SccSoundEvents.AMETHYST_RESONATE,
                0.7F,
                next ? 1.5F : 0.8F);
            return true;
        }
        if (CosmosMod.instance != null) {
            player.openGui(CosmosMod.instance, CosmosMod.GUI_PLANETARIUM, world, x, y, z);
        }
        return true;
    }

    private static IChatComponent chat(String key, EnumChatFormatting colour, Object... args) {
        IChatComponent message = new ChatComponentTranslation(key, args);
        message.getChatStyle()
            .setColor(colour);
        return message;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        iconSide = register.registerIcon(CosmosMod.MODID + ":planetarium_side");
        iconTop = register.registerIcon(CosmosMod.MODID + ":planetarium_top");
        iconBottom = register.registerIcon(CosmosMod.MODID + ":planetarium_bottom");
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
        return iconSide;
    }

    @Override
    public String[] tooltipKeys() {
        return new String[] { "scc.gadget.planetarium.tip1", "scc.gadget.planetarium.tip2",
            "scc.gadget.planetarium.tip3" };
    }
}
