package io.github.miguelsilvaporto.sccport.forge;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.parts.WrenchDrops;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sound.SoundCue;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

/**
 * Star Anvil block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code gear/StarAnvilBlock.java} and {@code gear/StellarGear.java:777-786}. The facing is
 * stored in metadata 0..3 (0 south, 1 west, 2 north, 3 east) and placed clockwise from the
 * player's horizontal look direction.
 */
public class BlockStarAnvil extends SettingsBlockContainer {

    public BlockStarAnvil() {
        super(Material.anvil);
        setHardness(5.0F);
        // 1.7.10 stores resistance * 3 and divides by 5 in getExplosionResistance: 2000 -> 1200 blast resistance.
        setResistance(2000.0F);
        setStepSound(soundTypeAnvil);
        setLightLevel(4.0F / 15.0F);
        setLightOpacity(0);
        setBlockName("star_anvil");
        setBlockTextureName(SccPort.MODID + ":star_anvil_side");
    }

    public static int facingFromYaw(float yaw) {
        int horizontal = MathHelper.floor_double(yaw * 4.0F / 360.0F + 0.5D) & 3;
        return (horizontal + 1) & 3;
    }

    public static boolean isXAxis(int metadata) {
        int facing = metadata & 3;
        return facing == 1 || facing == 3;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityStarAnvil();
    }

    @Override
    public int getRenderType() {
        return ForgeRendererIds.RENDER;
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
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (placer != null) {
            world.setBlockMetadataWithNotify(x, y, z, facingFromYaw(placer.rotationYaw), 2);
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player != null && player.isSneaking() && NetworkBlocks.placesPart(player)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (player != null && SccPort.instance != null) {
            player.openGui(SccPort.instance, SccPort.GUI_STAR_ANVIL, world, x, y, z);
        }
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityStarAnvil) {
            List<ItemStack> drops = ((TileEntityStarAnvil) tile).drain();
            if (!world.isRemote && !drops.isEmpty()) {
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
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        if (isXAxis(meta)) {
            return AxisAlignedBB.getBoundingBox(x, y, z + 2.0D / 16.0D, x + 1.0D, y + 1.0D, z + 14.0D / 16.0D);
        }
        return AxisAlignedBB.getBoundingBox(x + 2.0D / 16.0D, y, z, x + 14.0D / 16.0D, y + 1.0D, z + 1.0D);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        if (isXAxis(world.getBlockMetadata(x, y, z))) {
            setBlockBounds(0.0F, 0.0F, 2.0F / 16.0F, 1.0F, 1.0F, 14.0F / 16.0F);
        } else {
            setBlockBounds(2.0F / 16.0F, 0.0F, 0.0F, 14.0F / 16.0F, 1.0F, 1.0F);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        ForgeBlockIcons.register(register);
        blockIcon = ForgeBlockIcons.anvilSide;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        if (side == 1) {
            return ForgeBlockIcons.anvilTop;
        }
        if (side == 0) {
            return ForgeBlockIcons.anvilBottom;
        }
        return ForgeBlockIcons.anvilSide;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if (random.nextInt(40) != 0) {
            return;
        }
        boolean xAxis = isXAxis(world.getBlockMetadata(x, y, z));
        double along = 0.15D + random.nextDouble() * 0.7D;
        double across = 0.3D + random.nextDouble() * 0.4D;
        double px = x + (xAxis ? along : across);
        double pz = z + (xAxis ? across : along);
        world.spawnParticle("enchantmenttable", px, y + 1.02D, pz, 0.0D, 0.6D + random.nextDouble() * 0.4D, 0.0D);
    }

    public static void playUpgradeEffects(World world, int x, int y, int z, AnvilLogic.UpgradeKind kind, int newTier) {
        if (world == null || world.isRemote || kind == null || kind == AnvilLogic.UpgradeKind.NONE) {
            return;
        }
        playSoundAt(world, x, y, z, SoundCues.ANVIL_UPGRADE_TABLE);
        if (kind == AnvilLogic.UpgradeKind.POCKET) {
            Sparks.burst(world, SparkKind.END_ROD, x + 0.5D, y + 1.1D, z + 0.5D, 24, 0.35D, 0.2D, 0.35D, 0.05D);
        } else if (kind == AnvilLogic.UpgradeKind.WINGS) {
            playSoundAt(world, x, y, z, SoundCues.ANVIL_WINGS_ELYTRA);
            Sparks.burst(world, SparkKind.END_ROD, x + 0.5D, y + 1.1D, z + 0.5D, 30, 0.4D, 0.2D, 0.4D, 0.05D);
        } else if (kind == AnvilLogic.UpgradeKind.OMNI || kind == AnvilLogic.UpgradeKind.MODULE) {
            playSoundAt(world, x, y, z, SoundCues.ANVIL_OMNI_BEACON);
            Sparks.burst(world, SparkKind.ENCHANT, x + 0.5D, y + 1.1D, z + 0.5D, 40, 0.4D, 0.3D, 0.4D, 0.6D);
        } else {
            ServerSounds.playAt(world, x + 0.5D, y + 1.0D, z + 0.5D, SoundCues.starAnvilTier(newTier));
            Sparks.burst(
                world,
                newTier >= 5 ? SparkKind.REVERSE_PORTAL : SparkKind.END_ROD,
                x + 0.5D,
                y + 1.1D,
                z + 0.5D,
                30,
                0.3D,
                0.2D,
                0.3D,
                0.05D);
        }
    }

    public static void playResonanceEffects(World world, int x, int y, int z) {
        if (world == null || world.isRemote) {
            return;
        }
        Sparks.burst(world, SparkKind.REVERSE_PORTAL, x + 0.5D, y + 1.1D, z + 0.5D, 40, 0.35D, 0.25D, 0.35D, 0.08D);
        playSoundAt(world, x, y, z, SoundCues.ANVIL_RESONANCE_BELL);
        playSoundAt(world, x, y, z, SoundCues.ANVIL_RESONANCE_AMETHYST);
    }

    public static void playModuleEffects(World world, int x, int y, int z) {
        if (world == null || world.isRemote) {
            return;
        }
        Sparks.burst(world, SparkKind.END_ROD, x + 0.5D, y + 1.1D, z + 0.5D, 16, 0.35D, 0.25D, 0.35D, 0.05D);
        playSoundAt(world, x, y, z, SoundCues.ANVIL_MODULE_REMOVE);
    }

    private static void playSoundAt(World world, int x, int y, int z, SoundCue cue) {
        ServerSounds.playAt(world, x + 0.5D, y + 1.0D, z + 0.5D, cue);
    }
}
