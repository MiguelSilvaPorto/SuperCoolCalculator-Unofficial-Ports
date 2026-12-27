/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Breaking Calculator block, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/BreakingCalculatorBlock.java and network/BreakingGrade.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.breaking;

import java.util.ArrayList;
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
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.tier.BreakingGrade;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.Upgradable;

/**
 * One of the six Breaking Calculator tiers. Metadata bit 8 is the active animation state and
 * bits 0..2 are the horizontal facing (ForgeDirection ordinals, north default). It implements
 * {@link Upgradable} so upgrade stones and the controller can raise its tier and keep settings.
 */
public class BlockBreakingCalculator extends BlockContainer implements Upgradable {

    public static final int META_ACTIVE = 8;
    private static final int META_FACING_MASK = 7;
    private static final int MAX_REMEMBERED_DROPS = 256;

    private static final Map<World, Map<String, NBTTagCompound>> DROPPED_STATE = new WeakHashMap<World, Map<String, NBTTagCompound>>();

    private final BreakingGrade grade;

    @SideOnly(Side.CLIENT)
    private IIcon[] modelIcons;

    public BlockBreakingCalculator(SccTier tier) {
        this(BreakingGrade.of(tier == null ? SccTier.BASIC : tier));
    }

    public BlockBreakingCalculator(BreakingGrade grade) {
        super(Material.iron);
        this.grade = grade == null ? BreakingGrade.BASIC : grade;
        setHardness(2.0F);
        setResistance(6.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName(this.grade.blockName());
        setBlockTextureName(
            BreakingMod.MODID + ":breaking_calculator_"
                + this.grade.tier()
                    .id()
                + "_side_l");
    }

    public static String blockName(SccTier tier) {
        return BreakingGrade.of(tier == null ? SccTier.BASIC : tier)
            .blockName();
    }

    public BreakingGrade grade() {
        return grade;
    }

    @Override
    public SccTier tier() {
        return grade.tier();
    }

    @Override
    public BlockBreakingCalculator upgradedBlock(SccTier target) {
        return target == null ? null : BreakingBlocks.block(target);
    }

    public int bonusFortune() {
        return grade.bonusFortune();
    }

    /** Base power cost in hundredths of FE per tick: SccPower.scale(200, tier). */
    public int rawPowerCostHundredths() {
        switch (grade) {
            case RED_DWARF:
                return 300;
            case YELLOW_STAR:
                return 400;
            case BLUE_GIANT:
                return 600;
            case NEUTRON_STAR:
                return 800;
            case SINGULARITY:
                return 1200;
            default:
                return 200;
        }
    }

    public static int metadata(int facing, boolean active) {
        int normalized = facing < 0 || facing > 5 ? ForgeDirection.NORTH.ordinal() : facing;
        return normalized | (active ? META_ACTIVE : 0);
    }

    public static int facingOf(int metadata) {
        int facing = metadata & META_FACING_MASK;
        if (facing != ForgeDirection.NORTH.ordinal() && facing != ForgeDirection.SOUTH.ordinal()
            && facing != ForgeDirection.WEST.ordinal()
            && facing != ForgeDirection.EAST.ordinal()) {
            return ForgeDirection.NORTH.ordinal();
        }
        return facing;
    }

    public static boolean isActive(int metadata) {
        return (metadata & META_ACTIVE) != 0;
    }

    public static boolean setActive(World world, int x, int y, int z, boolean active) {
        if (world == null || world.isRemote) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockBreakingCalculator)) {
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
        return new TileEntityBreakingCalculator(grade);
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
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        return true;
    }

    @Override
    public int getRenderType() {
        return BreakingRendererIds.RENDER;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        String prefix = BreakingMod.MODID + ":breaking_calculator_"
            + grade.tier()
                .id()
            + "_";
        String[] names = { "front", "back", "side_l", "side_r", "top", "bottom" };
        IIcon[] icons = new IIcon[11];
        for (int i = 0; i < names.length; i++) {
            icons[i] = register.registerIcon(prefix + names[i]);
        }
        for (int i = 0; i < 5; i++) {
            icons[6 + i] = register.registerIcon(prefix + names[i] + "_active");
        }
        modelIcons = icons;
        blockIcon = icons[2];
    }

    /**
     * Icon of one model face for the renderer and item model: 0 front, 1 back, 2 side_l,
     * 3 side_r, 4 top, 5 bottom. The active textures swap every face except bottom.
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
        return modelIcon(modelSideOf(side, facingOf(metadata)), isActive(metadata));
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        return getIcon(side, world.getBlockMetadata(x, y, z));
    }

    /** Maps a world face to the north-facing model face for the horizontal blockstate turns. */
    public static int modelSideOf(int worldSide, int facing) {
        if (worldSide == ForgeDirection.DOWN.ordinal()) {
            return 5;
        }
        if (worldSide == ForgeDirection.UP.ordinal()) {
            return 4;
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
        TileEntity tile = world.blockExists(x, y, z) ? world.getTileEntity(x, y, z) : null;
        if (tile instanceof TileEntityBreakingCalculator) {
            ((TileEntityBreakingCalculator) tile).applyState(stack.getTagCompound());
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
        if (!world.blockExists(x, y, z) || !(world.getTileEntity(x, y, z) instanceof TileEntityBreakingCalculator)) {
            return false;
        }
        player.openGui(BreakingMod.instance, BreakingMod.GUI_BREAKING_CALCULATOR, world, x, y, z);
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
    public void onNeighborBlockChange(World world, int x, int y, int z, net.minecraft.block.Block neighbour) {
        if (world == null || world.isRemote) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityBreakingCalculator) {
            ((TileEntityBreakingCalculator) tile).wake();
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, net.minecraft.block.Block block, int metadata) {
        if (world != null && !world.isRemote) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityBreakingCalculator) {
                TileEntityBreakingCalculator calculator = (TileEntityBreakingCalculator) tile;
                rememberDropped(world, x, y, z, calculator.captureState());
                calculator.dropTool(world, x, y, z);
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
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        Item item = Item.getItemFromBlock(this);
        if (item == null) {
            return drops;
        }
        TileEntity tile = world == null || !world.blockExists(x, y, z) ? null : world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityBreakingCalculator) {
            drops.add(ItemBreakingCalculator.stackFor(item, ((TileEntityBreakingCalculator) tile).captureState()));
            return drops;
        }
        NBTTagCompound remembered = takeDropped(world, x, y, z);
        if (remembered != null) {
            drops.add(ItemBreakingCalculator.stackFor(item, remembered));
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
        TileEntity tile = world == null || !world.blockExists(x, y, z) ? null : world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityBreakingCalculator) {
            return ItemBreakingCalculator.stackFor(item, ((TileEntityBreakingCalculator) tile).captureState());
        }
        return new ItemStack(item, 1, 0);
    }

    public static String tooltipKey() {
        return "scc.tip.breaking_calculator";
    }
}
