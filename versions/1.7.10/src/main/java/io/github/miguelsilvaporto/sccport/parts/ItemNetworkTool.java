/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network Tool item, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/NetworkToolItem.java, extended with Stellar Distributor binding and linking.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.distributor.BlockStellarDistributor;
import io.github.miguelsilvaporto.sccport.distributor.DistributorConfig;
import io.github.miguelsilvaporto.sccport.distributor.DistributorEndpointFactory;
import io.github.miguelsilvaporto.sccport.distributor.DistributorPos;
import io.github.miguelsilvaporto.sccport.distributor.DistributorText;
import io.github.miguelsilvaporto.sccport.distributor.TileEntityStellarDistributor;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.processing.DistributorClassifier;
import io.github.miguelsilvaporto.sccport.processing.DistributorEndpoint;

public class ItemNetworkTool extends Item {

    public static final String BOUND_TAG = "SccDistributor";

    public ItemNetworkTool() {
        setMaxStackSize(1);
        setUnlocalizedName("network_tool");
        setTextureName(SccPort.MODID + ":network_tool");
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (stack == null || player == null || world == null) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        if (player.isSneaking()) {
            if (block instanceof BlockStellarDistributor) {
                if (!world.isRemote) {
                    bind(stack, dimension(world), x, y, z);
                    TileEntity tile = world.getTileEntity(x, y, z);
                    boolean linkedMode = tile instanceof TileEntityStellarDistributor
                        && ((TileEntityStellarDistributor) tile).linkedMode();
                    DistributorText.tell(
                        player,
                        linkedMode ? "scc.msg.distributor.bound" : "scc.msg.distributor.bound.area",
                        EnumChatFormatting.GOLD,
                        positionText(dimension(world), x, y, z));
                    syncHeld(player);
                }
                return true;
            }
            if (boundPos(stack) != null) {
                if (!world.isRemote && player instanceof EntityPlayerMP) {
                    handleBoundClick((EntityPlayerMP) player, stack, world, x, y, z, block);
                }
                return true;
            }
        }
        if (!NetworkBlocks.isNetworkBlock(block)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!(player instanceof EntityPlayerMP)) {
            return false;
        }
        String report;
        try {
            report = NetworkReport.report(world, x, y, z);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "Network Tool operation failed",
                ignored);
            report = "b|" + StatCollector.translateToLocal("scc.gui.tool.failed") + "\n";
        }
        PartsNetwork.sendReport((EntityPlayerMP) player, report);
        return true;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (stack != null && player != null && player.isSneaking()) {
            if (boundPos(stack) != null) {
                unbind(stack);
                if (world != null && !world.isRemote) {
                    DistributorText.tell(player, "scc.msg.distributor.unbound", EnumChatFormatting.GOLD);
                    syncHeld(player);
                }
            }
        }
        return stack;
    }

    @SuppressWarnings("unchecked")
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null) {
            return;
        }
        String line = StatCollector.translateToLocal("scc.tip.network_tool");
        if (line != null && !line.isEmpty() && !line.equals("scc.tip.network_tool")) {
            TooltipLines.add(tooltip, line);
        }
        int[] bound = boundPos(stack);
        if (bound != null) {
            String text = StatCollector.translateToLocalFormatted(
                "scc.tip.network_tool.bound",
                positionText(bound[0], bound[1], bound[2], bound[3]));
            if (text != null && !text.isEmpty() && !text.equals("scc.tip.network_tool.bound")) {
                TooltipLines.add(tooltip, EnumChatFormatting.GOLD + text);
            }
        }
    }

    public static void bind(ItemStack stack, int dim, int x, int y, int z) {
        if (stack == null) {
            return;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        NBTTagCompound bound = new NBTTagCompound();
        bound.setInteger("d", dim);
        bound.setInteger("x", x);
        bound.setInteger("y", y);
        bound.setInteger("z", z);
        tag.setTag(BOUND_TAG, bound);
    }

    public static void unbind(ItemStack stack) {
        if (stack == null || stack.getTagCompound() == null) {
            return;
        }
        NBTTagCompound tag = stack.getTagCompound();
        tag.removeTag(BOUND_TAG);
        if (tag.hasNoTags()) {
            stack.setTagCompound(null);
        }
    }

    /** Returns {dimension, x, y, z} or null when the tool is not bound to a distributor. */
    public int[] boundPos(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null || !tag.hasKey(BOUND_TAG)) {
            return null;
        }
        NBTTagCompound bound = tag.getCompoundTag(BOUND_TAG);
        if (!bound.hasKey("d") || !bound.hasKey("x") || !bound.hasKey("y") || !bound.hasKey("z")) {
            return null;
        }
        return new int[] { bound.getInteger("d"), bound.getInteger("x"), bound.getInteger("y"), bound.getInteger("z") };
    }

    private static void handleBoundClick(EntityPlayerMP player, ItemStack stack, World world, int x, int y, int z,
        Block block) {
        int[] bound = ((ItemNetworkTool) stack.getItem()).boundPos(stack);
        if (bound == null) {
            return;
        }
        int targetDim = dimension(world);
        World distributorWorld = bound[0] == targetDim ? world : DimensionManager.getWorld(bound[0]);
        if (distributorWorld == null || !distributorWorld.blockExists(bound[1], bound[2], bound[3])) {
            DistributorText.tell(player, "scc.msg.distributor.gone", EnumChatFormatting.RED);
            return;
        }
        TileEntity distributorTile = distributorWorld.getTileEntity(bound[1], bound[2], bound[3]);
        if (!(distributorTile instanceof TileEntityStellarDistributor)) {
            DistributorText.tell(player, "scc.msg.distributor.gone", EnumChatFormatting.RED);
            return;
        }
        TileEntityStellarDistributor distributor = (TileEntityStellarDistributor) distributorTile;
        DistributorPos target = new DistributorPos(targetDim, x, y, z);
        TileEntity targetTile = world.getTileEntity(x, y, z);
        String name = block == null ? "" : block.getLocalizedName();
        if (BlockStellarDistributor.isOwnBlock(block)) {
            DistributorText.tell(player, "scc.msg.distributor.own", EnumChatFormatting.RED);
            return;
        }
        if (!distributor.inRange(target)) {
            DistributorText.tell(player, "scc.msg.distributor.range", EnumChatFormatting.RED);
            return;
        }
        if (isNever(world, targetTile, block, x, y, z)) {
            DistributorText.tell(player, "scc.msg.distributor.never", EnumChatFormatting.RED, name);
            return;
        }
        if (distributor.linkedMode()) {
            if (distributor.hasLink(target)) {
                distributor.removeLink(target);
                DistributorText.tell(
                    player,
                    "scc.msg.distributor.unlinked",
                    EnumChatFormatting.GRAY,
                    name,
                    Integer.valueOf(distributor.linkCount()));
            } else if (!distributor.addLink(target)) {
                DistributorText.tell(
                    player,
                    "scc.msg.distributor.full",
                    EnumChatFormatting.RED,
                    Integer.valueOf(TileEntityStellarDistributor.MAX_LINKS));
            } else {
                DistributorText.tell(
                    player,
                    "scc.msg.distributor.linked",
                    EnumChatFormatting.GOLD,
                    name,
                    Integer.valueOf(distributor.linkCount()));
            }
        } else {
            boolean nowExcluded = distributor.toggleExcluded(target);
            if (nowExcluded) {
                DistributorText.tell(
                    player,
                    "scc.msg.distributor.excluded",
                    EnumChatFormatting.GOLD,
                    name,
                    Integer.valueOf(distributor.excludedCount()));
            } else {
                DistributorText.tell(player, "scc.msg.distributor.included", EnumChatFormatting.GOLD, name);
            }
        }
    }

    private static boolean isNever(World world, TileEntity tile, Block block, int x, int y, int z) {
        if (tile == null || block == null) {
            return false;
        }
        String blockName;
        try {
            blockName = Block.blockRegistry.getNameForObject(block);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "Network Tool operation failed",
                ignored);
            blockName = null;
        }
        if (blockName == null || blockName.isEmpty()) {
            blockName = block.getUnlocalizedName();
        }
        DistributorEndpointFactory.Probe probe = DistributorEndpointFactory
            .probe(tile, blockName, world.getBlockMetadata(x, y, z), "network_tool");
        if (probe == null) {
            return false;
        }
        DistributorEndpoint endpoint = new DistributorEndpoint(
            "tool:" + x + ":" + y + ":" + z,
            "type:" + probe.typeId,
            probe.modId,
            probe.ruleBlockKey(),
            probe.endpoint,
            probe.info,
            true,
            0,
            false);
        DistributorClassifier.Kind kind = DistributorClassifier.classify(endpoint, DistributorConfig.policy());
        return kind == DistributorClassifier.Kind.NEVER || kind == DistributorClassifier.Kind.IGNORED;
    }

    private static int dimension(World world) {
        return world == null || world.provider == null ? 0 : world.provider.dimensionId;
    }

    private static String positionText(int dim, int x, int y, int z) {
        return x + ", " + y + ", " + z + " [DIM " + dim + "]";
    }

    private static void syncHeld(EntityPlayer player) {
        PlayerItems.changed(player);
    }
}
