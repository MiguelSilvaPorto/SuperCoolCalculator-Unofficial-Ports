/*
 * Block, placement and sound of the Transfer Calculator, adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), de/scc/calculator/network/TransferCalculatorBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.block;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.StatCollector;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.Upgradable;
import io.github.miguelsilvaporto.sccport.transfer.TransferSettings;

/**
 * Transfer Calculator block. Its facing points into the container in front (like the connector),
 * metadata bit 8 is the original's active animation state, and the six tiers are separate blocks
 * of the same family so {@link Upgradable} can swap them while the tile entity keeps every
 * setting.
 */
public class BlockTransferCalculator extends BlockContainer implements Upgradable {

    public static final int META_ACTIVE = 8;
    private static final int META_FACING_MASK = 7;
    private static final int MAX_REMEMBERED_DROPS = 256;

    private static final EnumMap<SccTier, BlockTransferCalculator> FAMILY = new EnumMap<SccTier, BlockTransferCalculator>(
        SccTier.class);
    private static final Map<World, Map<String, NBTTagCompound>> DROPPED_SETTINGS = new WeakHashMap<World, Map<String, NBTTagCompound>>();

    /** Render id assigned by the client proxy before the game renders blocks. */
    public static int renderId = 0;

    private final SccTier tier;
    @SideOnly(Side.CLIENT)
    private IIcon[] modelIcons;

    public BlockTransferCalculator(SccTier tier) {
        this(tier, blockName(tier), true);
    }

    protected BlockTransferCalculator(SccTier tier, String registryName, boolean registerInFamily) {
        super(Material.iron);
        this.tier = tier == null ? SccTier.BASIC : tier;
        if (registerInFamily) {
            FAMILY.put(this.tier, this);
        }
        setHardness(2.0F);
        setResistance(6.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName(registryName);
        setBlockTextureName(SccPort.MODID + ":transfer_calculator_" + this.tier.id() + "_side_l");
    }

    public static String blockName(SccTier tier) {
        SccTier value = tier == null ? SccTier.BASIC : tier;
        return value == SccTier.BASIC ? "transfer_calculator" : "transfer_calculator_" + value.id();
    }

    public static BlockTransferCalculator forTier(SccTier tier) {
        return tier == null ? null : FAMILY.get(tier);
    }

    @Override
    public SccTier tier() {
        return tier;
    }

    @Override
    public Block upgradedBlock(SccTier target) {
        return forTier(target);
    }

    /** Base power cost in hundredths of FE per tick, scaled by the tier as in SCC 1.7.3 SccPower. */
    public int rawPowerCostHundredths() {
        switch (tier) {
            case RED_DWARF:
                return 150;
            case YELLOW_STAR:
                return 200;
            case BLUE_GIANT:
                return 300;
            case NEUTRON_STAR:
                return 400;
            case SINGULARITY:
                return 600;
            default:
                return 100;
        }
    }

    public static int metadata(int facing, boolean active) {
        int normalized = facing < 0 || facing > 5 ? ForgeDirection.NORTH.ordinal() : facing;
        return normalized | (active ? META_ACTIVE : 0);
    }

    public static int facingOf(int metadata) {
        int facing = metadata & META_FACING_MASK;
        return facing >= 0 && facing <= 5 ? facing : ForgeDirection.NORTH.ordinal();
    }

    public static boolean isActive(int metadata) {
        return (metadata & META_ACTIVE) != 0;
    }

    public static boolean setActive(World world, int x, int y, int z, boolean active) {
        if (world == null || world.isRemote) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockTransferCalculator)) {
            return false;
        }
        int meta = world.getBlockMetadata(x, y, z);
        boolean wasActive = isActive(meta);
        if (wasActive == active) {
            return false;
        }
        int next = metadata(facingOf(meta), active);
        world.setBlockMetadataWithNotify(x, y, z, next, 2);
        return true;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityTransferCalculator(tier);
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public int getRenderType() {
        return renderId;
    }

    @Override
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        return true;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        String prefix = SccPort.MODID + ":transfer_calculator_" + tier.id() + "_";
        IIcon[] icons = new IIcon[11];
        icons[0] = register.registerIcon(prefix + "front");
        icons[1] = register.registerIcon(prefix + "back");
        icons[2] = register.registerIcon(prefix + "side_l");
        icons[3] = register.registerIcon(prefix + "side_r");
        icons[4] = register.registerIcon(prefix + "top");
        icons[5] = register.registerIcon(prefix + "bottom");
        icons[6] = register.registerIcon(prefix + "front_active");
        icons[7] = register.registerIcon(prefix + "back_active");
        icons[8] = register.registerIcon(prefix + "side_l_active");
        icons[9] = register.registerIcon(prefix + "side_r_active");
        icons[10] = register.registerIcon(prefix + "top_active");
        modelIcons = icons;
        blockIcon = icons[2];
    }

    /**
     * Icon of one model face for the renderer and item model: 0 front, 1 back, 2 side_l,
     * 3 side_r, 4 top, 5 bottom. The active textures swap every face except the bottom one.
     */
    @SideOnly(Side.CLIENT)
    public IIcon modelIcon(int modelFace, boolean active) {
        if (modelIcons == null || modelFace < 0 || modelFace > 5) {
            return blockIcon;
        }
        if (!active || modelFace == 5) {
            return modelIcons[modelFace];
        }
        return modelIcons[6 + modelFace];
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int metadata) {
        if (modelIcons == null) {
            return blockIcon;
        }
        boolean active = isActive(metadata);
        int facing = facingOf(metadata);
        int modelSide = modelSideOf(side, facing);
        return modelIcon(modelSide, active);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        return getIcon(side, world.getBlockMetadata(x, y, z));
    }

    /** Maps a world face to the north-facing model face, using the blockstate rotations. */
    public static int modelSideOf(int worldSide, int facing) {
        if (worldSide == ForgeDirection.DOWN.ordinal()) {
            return 5;
        }
        if (worldSide == ForgeDirection.UP.ordinal()) {
            return 4;
        }
        if (facing == ForgeDirection.UP.ordinal()) {
            return worldSide == ForgeDirection.NORTH.ordinal() ? 4
                : worldSide == ForgeDirection.SOUTH.ordinal() ? 5 : -1;
        }
        if (facing == ForgeDirection.DOWN.ordinal()) {
            return worldSide == ForgeDirection.NORTH.ordinal() ? 5
                : worldSide == ForgeDirection.SOUTH.ordinal() ? 4 : -1;
        }
        int rotation = rotationOf(facing);
        int[] horizontal = { ForgeDirection.NORTH.ordinal(), ForgeDirection.EAST.ordinal(),
            ForgeDirection.SOUTH.ordinal(), ForgeDirection.WEST.ordinal() };
        int index = 0;
        for (int i = 0; i < horizontal.length; i++) {
            if (horizontal[i] == worldSide) {
                index = i;
                break;
            }
        }
        int model = horizontal[Math.floorMod(index - rotation, horizontal.length)];
        if (model == ForgeDirection.NORTH.ordinal()) {
            return 0;
        }
        if (model == ForgeDirection.SOUTH.ordinal()) {
            return 1;
        }
        if (model == ForgeDirection.WEST.ordinal()) {
            return 2;
        }
        return 3;
    }

    public static int rotationOf(int facing) {
        if (facing == ForgeDirection.EAST.ordinal()) {
            return 1;
        }
        if (facing == ForgeDirection.SOUTH.ordinal()) {
            return 2;
        }
        if (facing == ForgeDirection.WEST.ordinal()) {
            return 3;
        }
        return 0;
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (world == null || stack == null || !stack.hasTagCompound()) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityTransferCalculator) {
            ((TileEntityTransferCalculator) tile).readSettingsFromStack(stack);
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player == null || world == null || NetworkBlocks.placesPart(player)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityTransferCalculator)) {
            return false;
        }
        player.openGui(SccPort.instance, SccPort.GUI_TRANSFER, world, x, y, z);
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
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbour) {
        if (world == null || world.isRemote) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityTransferCalculator) {
            ((TileEntityTransferCalculator) tile).wake();
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        if (world != null && !world.isRemote) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityTransferCalculator) {
                rememberDropped(world, x, y, z, ((TileEntityTransferCalculator) tile).settings());
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    private static void rememberDropped(World world, int x, int y, int z, TransferSettings settings) {
        if (world == null || settings == null) {
            return;
        }
        Map<String, NBTTagCompound> byPosition;
        synchronized (DROPPED_SETTINGS) {
            byPosition = DROPPED_SETTINGS.get(world);
            if (byPosition == null) {
                byPosition = new HashMap<String, NBTTagCompound>();
                DROPPED_SETTINGS.put(world, byPosition);
            }
            if (byPosition.size() >= MAX_REMEMBERED_DROPS) {
                byPosition.clear();
            }
        }
        NBTTagCompound tag = new NBTTagCompound();
        settings.writeToNBT(tag);
        byPosition.put(positionKey(x, y, z), tag);
    }

    private static NBTTagCompound takeDropped(World world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        synchronized (DROPPED_SETTINGS) {
            Map<String, NBTTagCompound> byPosition = DROPPED_SETTINGS.get(world);
            return byPosition == null ? null : byPosition.remove(positionKey(x, y, z));
        }
    }

    private static String positionKey(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    @Override
    public java.util.ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        java.util.ArrayList<ItemStack> drops = new java.util.ArrayList<ItemStack>();
        Item item = Item.getItemFromBlock(this);
        if (item == null) {
            return drops;
        }
        TileEntity tile = world == null ? null : world.getTileEntity(x, y, z);
        TransferSettings settings = null;
        if (tile instanceof TileEntityTransferCalculator) {
            settings = ((TileEntityTransferCalculator) tile).settings();
        }
        if (settings != null) {
            drops.add(ItemTransferCalculator.stackFor(item, settings));
            return drops;
        }
        NBTTagCompound remembered = takeDropped(world, x, y, z);
        if (remembered != null) {
            TransferSettings loaded = TransferSettings.fromNBT(remembered);
            drops.add(ItemTransferCalculator.stackFor(item, loaded));
            return drops;
        }
        drops.add(new ItemStack(item, 1, 0));
        return drops;
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        Item item = Item.getItemFromBlock(this);
        if (item == null) {
            return null;
        }
        TileEntity tile = world == null ? null : world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityTransferCalculator) {
            return ItemTransferCalculator.stackFor(item, ((TileEntityTransferCalculator) tile).settings());
        }
        return new ItemStack(item, 1, 0);
    }

    public static String tooltipKey() {
        return "scc.tip.transfer_calculator";
    }

    public String localizedTooltip() {
        return StatCollector.translateToLocal(tooltipKey());
    }
}
