/*
 * Block, placement and lifecycle of the Processing Calculator, adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), network/ProcessingCalculatorBlock.java and
 * network/ProcessingCalculatorBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.Upgradable;

/**
 * Processing Calculator block: faces a machine, has facing and active metadata bits like the
 * original, provides redstone when working, drops with every setting and taught recipe, and
 * has six tier blocks of one family for {@link Upgradable}.
 */
public class BlockProcessingCalculator extends SettingsBlockContainer implements Upgradable {

    public static final int META_ACTIVE = 8;
    private static final int META_FACING_MASK = 7;
    private static final int MAX_REMEMBERED_DROPS = 256;

    private static final Map<SccTier, BlockProcessingCalculator> FAMILY = new java.util.EnumMap<SccTier, BlockProcessingCalculator>(
        SccTier.class);
    private static final Map<World, Map<String, NBTTagCompound>> DROPPED_STATE = new WeakHashMap<World, Map<String, NBTTagCompound>>();

    @SideOnly(Side.CLIENT)
    private IIcon[] icons;

    private final SccTier tier;

    public BlockProcessingCalculator(SccTier tier) {
        this(tier, blockName(tier), true);
    }

    /** Set by the client; 0 is the plain cube. */
    public static int modelRenderId = 0;

    protected BlockProcessingCalculator(SccTier tier, String registryName, boolean registerInFamily) {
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
        setBlockTextureName(SccPort.MODID + ":processing_calculator_" + this.tier.id() + "_side_l");
        setCreativeTab(SccPort.tabStorage);
    }

    public static String blockName(SccTier tier) {
        SccTier value = tier == null ? SccTier.BASIC : tier;
        return value == SccTier.BASIC ? "processing_calculator" : "processing_calculator_" + value.id();
    }

    public static BlockProcessingCalculator forTier(SccTier tier) {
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

    /** Base power cost in hundredths of FE per tick, scaled by the tier (SccPower.rawCost). */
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
        if (!(block instanceof BlockProcessingCalculator)) {
            return false;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if (isActive(meta) == active) {
            return false;
        }
        world.setBlockMetadataWithNotify(x, y, z, metadata(facingOf(meta), active), 2);
        return true;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityProcessingCalculator(tier);
    }

    @Override
    public int getRenderType() {
        return modelRenderId;
    }

    @Override
    public boolean isOpaqueCube() {
        return true;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return true;
    }

    @Override
    public boolean canProvidePower() {
        return true;
    }

    @Override
    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        return redstoneOf(world, x, y, z);
    }

    @Override
    public int isProvidingStrongPower(IBlockAccess world, int x, int y, int z, int side) {
        return redstoneOf(world, x, y, z);
    }

    private static int redstoneOf(IBlockAccess world, int x, int y, int z) {
        if (world == null) {
            return 0;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityProcessingCalculator) {
            return ((TileEntityProcessingCalculator) tile).flowPower();
        }
        return 0;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        String prefix = SccPort.MODID + ":processing_calculator_" + tier.id() + "_";
        String[] names = { "front", "back", "side_l", "side_r", "top", "bottom" };
        IIcon[] registered = new IIcon[12];
        for (int i = 0; i < names.length; i++) {
            registered[i] = register.registerIcon(prefix + names[i]);
            registered[6 + i] = register.registerIcon(prefix + names[i] + "_active");
        }
        icons = registered;
        blockIcon = registered[2];
    }

    @SideOnly(Side.CLIENT)
    public IIcon modelIcon(int modelFace, boolean active) {
        if (icons == null || modelFace < 0 || modelFace > 5) {
            return blockIcon;
        }
        if (!active) {
            return icons[modelFace];
        }
        return icons[6 + modelFace];
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int metadata) {
        if (icons == null) {
            return blockIcon;
        }
        int modelSide = modelSideOf(side, facingOf(metadata));
        return modelIcon(modelSide, isActive(metadata));
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        return getIcon(side, world.getBlockMetadata(x, y, z));
    }

    /** Maps a world face to the north-facing model face, matching the original blockstate turns. */
    public static int modelSideOf(int worldSide, int facing) {
        if (facing == ForgeDirection.UP.ordinal() || facing == ForgeDirection.DOWN.ordinal()) {
            if (worldSide == facing) {
                return 0;
            }
            if (worldSide == (facing ^ 1)) {
                return 1;
            }
        }
        if (worldSide == ForgeDirection.UP.ordinal()) {
            return 4;
        }
        if (worldSide == ForgeDirection.DOWN.ordinal()) {
            return 5;
        }
        if (facing == ForgeDirection.UP.ordinal()) {
            return worldSide == ForgeDirection.NORTH.ordinal() ? 4
                : worldSide == ForgeDirection.SOUTH.ordinal() ? 5 : worldSide == ForgeDirection.WEST.ordinal() ? 2 : 3;
        }
        if (facing == ForgeDirection.DOWN.ordinal()) {
            return worldSide == ForgeDirection.NORTH.ordinal() ? 5
                : worldSide == ForgeDirection.SOUTH.ordinal() ? 4 : worldSide == ForgeDirection.WEST.ordinal() ? 2 : 3;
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
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player == null || world == null || NetworkBlocks.placesPart(player)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityProcessingCalculator)) {
            return false;
        }
        if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.BUILD)) {
            return true;
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (ProcessingModules
            .installFrom(player, (TileEntityProcessingCalculator) world.getTileEntity(x, y, z), held)) {
            if (held.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.click", 0.4F, 1.2F);
            return true;
        }
        if (((TileEntityProcessingCalculator) world.getTileEntity(x, y, z)).machineInFront() != null) {
            io.github.miguelsilvaporto.sccport.achievement.SccAchievements.award(player, "processing");
        }
        player.openGui(SccPort.instance, SccPort.GUI_PROCESSING, world, x, y, z);
        return true;
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbour) {
        if (world == null || world.isRemote) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityProcessingCalculator) {
            ((TileEntityProcessingCalculator) tile).wake();
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        if (world != null && !world.isRemote && !io.github.miguelsilvaporto.sccport.tier.TierUpgrades.swapping()) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityProcessingCalculator) {
                TileEntityProcessingCalculator calculator = (TileEntityProcessingCalculator) tile;
                calculator.onBroken();
                rememberDropped(world, x, y, z, calculator.captureDropState());
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    private static void rememberDropped(World world, int x, int y, int z, NBTTagCompound state) {
        if (world == null || state == null) {
            return;
        }
        Map<String, NBTTagCompound> byPosition;
        synchronized (DROPPED_STATE) {
            byPosition = DROPPED_STATE.get(world);
            if (byPosition == null) {
                byPosition = new HashMap<String, NBTTagCompound>();
                DROPPED_STATE.put(world, byPosition);
            }
            if (byPosition.size() >= MAX_REMEMBERED_DROPS) {
                byPosition.clear();
            }
        }
        byPosition.put(positionKey(x, y, z), state);
    }

    private static NBTTagCompound takeDropped(World world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        synchronized (DROPPED_STATE) {
            Map<String, NBTTagCompound> byPosition = DROPPED_STATE.get(world);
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
        if (tile instanceof TileEntityProcessingCalculator) {
            drops.add(ItemProcessingCalculator.stackFor(item, ((TileEntityProcessingCalculator) tile).captureState()));
            return drops;
        }
        NBTTagCompound remembered = takeDropped(world, x, y, z);
        if (remembered != null) {
            drops.add(ItemProcessingCalculator.stackFor(item, remembered));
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
        if (tile instanceof TileEntityProcessingCalculator) {
            return ItemProcessingCalculator.stackFor(item, ((TileEntityProcessingCalculator) tile).captureState());
        }
        return new ItemStack(item, 1, 0);
    }

    public static String tooltipKey() {
        return "scc_processing.tip.processing_calculator";
    }
}
