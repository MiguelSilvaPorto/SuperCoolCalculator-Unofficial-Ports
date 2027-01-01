package io.github.miguelsilvaporto.sccport.block;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/**
 * Item of the Storage Connector. Placement follows the original: clicking a cable or panel puts
 * the connector on that side (or in the adjacent block facing back if that side is taken), and
 * clicking any other block puts a standalone connector next to it, facing it. Settings travel in
 * the item's NBT when a connector is broken.
 */
public class ItemStorageConnector extends ItemBlock {

    public ItemStorageConnector(Block block) {
        super(block);
    }

    /** The game asks for room beside the clicked block; a part goes into the block itself. */
    @Override
    @SideOnly(Side.CLIENT)
    public boolean func_150936_a(World world, int x, int y, int z, int side, EntityPlayer player, ItemStack stack) {
        return NetworkBlocks.takesPart(world, x, y, z, side)
            || super.func_150936_a(world, x, y, z, side, player, stack);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (stack == null || player == null) {
            return false;
        }
        Block clicked = world.getBlock(x, y, z);
        boolean host = clicked instanceof BlockCable || clicked instanceof BlockStorageConnector;
        int placeX = x;
        int placeY = y;
        int placeZ = z;
        int desiredFacing;
        if (host && !player.isSneaking()) {
            if (hostHasPartOnSide(world, x, y, z, side)) {
                ForgeDirection direction = ForgeDirection.getOrientation(side);
                placeX += direction.offsetX;
                placeY += direction.offsetY;
                placeZ += direction.offsetZ;
                desiredFacing = direction.getOpposite()
                    .ordinal();
            } else {
                desiredFacing = side;
            }
        } else {
            ForgeDirection direction = ForgeDirection.getOrientation(side);
            placeX += direction.offsetX;
            placeY += direction.offsetY;
            placeZ += direction.offsetZ;
            desiredFacing = direction.getOpposite()
                .ordinal();
        }
        if (!world.blockExists(placeX, placeY, placeZ)) {
            return false;
        }
        if (!world.isRemote) {
            if (host && !SccSecurity.check(player, world, x, y, z, SccSecurity.Right.BUILD)) {
                return true;
            }
            if (!SccSecurity.mayJoin(player, world, placeX, placeY, placeZ)) {
                SccNotices.actionBar(
                    player,
                    "scc.msg.security.denied",
                    new net.minecraft.util.ChatComponentTranslation("scc.right.build"));
                return true;
            }
        }
        boolean placed = placeConnector(world, placeX, placeY, placeZ, desiredFacing, stack);
        if (placed) {
            if (!world.isRemote) {
                world.playSoundEffect(
                    placeX + 0.5D,
                    placeY + 0.5D,
                    placeZ + 0.5D,
                    SccPort.storageConnector.stepSound.getBreakSound(),
                    1.0F,
                    1.0F);
                if (!player.capabilities.isCreativeMode) {
                    stack.stackSize--;
                    PlayerItems.changed(player);
                }
            }
            return true;
        }
        return false;
    }

    private static boolean hostHasPartOnSide(World world, int x, int y, int z, int side) {
        Block block = world.getBlock(x, y, z);
        if (block instanceof BlockCable) {
            TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
            return cable != null && (cable.getPart(side) != null || cable.getPanel(side) != null);
        }
        if (block instanceof BlockStorageConnector) {
            TileEntityStorageConnector connector = BlockStorageConnector.connectorAt(world, x, y, z);
            return connector != null && connector.facing() == side;
        }
        return false;
    }

    private static boolean placeConnector(World world, int x, int y, int z, int facing, ItemStack stack) {
        Block existing = world.getBlock(x, y, z);
        if (existing instanceof BlockCable) {
            final TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
            if (world.isRemote) {
                showPart(world, cable, facing, stack);
                return true;
            }
            if (cable == null || cable.getPart(facing) != null || cable.getPanel(facing) != null) {
                // The client may show a part that is not there.
                world.markBlockForUpdate(x, y, z);
                return false;
            }
            cable.addPart(facing, stateFromStack(stack, facing));
            cable.markPartChanged();
            world.notifyBlocksOfNeighborChange(x, y, z, existing);
            NetworkCache.invalidate(world);
            return true;
        }
        if (existing instanceof BlockStorageConnector) {
            if (world.isRemote) {
                return true;
            }
            TileEntityStorageConnector connector = BlockStorageConnector.connectorAt(world, x, y, z);
            if (connector == null || connector.facing() == facing) {
                return false;
            }
            TileEntityCable cable = openForParts(world, x, y, z, connector);
            cable.addPart(facing, stateFromStack(stack, facing));
            cable.markPartChanged();
            world.notifyBlocksOfNeighborChange(x, y, z, SccPort.cable);
            NetworkCache.invalidate(world);
            return true;
        }
        if (!existing.isAir(world, x, y, z) && !existing.isReplaceable(world, x, y, z)) {
            return false;
        }
        // Both sides place the block, as with every vanilla block. A refusing server sends the old block back.
        ConnectorState state = stateFromStack(stack, facing);
        world.setBlock(x, y, z, SccPort.storageConnector, ConnectorState.normalizeFacing(facing), 3);
        TileEntityStorageConnector placed = BlockStorageConnector.connectorAt(world, x, y, z);
        if (placed == null) {
            placed = new TileEntityStorageConnector(facing);
            placed.setWorldObj(world);
            placed.xCoord = x;
            placed.yCoord = y;
            placed.zCoord = z;
            world.setTileEntity(x, y, z, placed);
        }
        placed.state()
            .copyFrom(state);
        placed.markChanged();
        if (!world.isRemote) {
            world.notifyBlocksOfNeighborChange(x, y, z, SccPort.storageConnector);
            NetworkCache.invalidate(world);
        }
        return true;
    }

    /** Turns a lone connector into a block that takes more parts; the connector and its settings stay. */
    private static TileEntityCable openForParts(World world, int x, int y, int z,
        TileEntityStorageConnector connector) {
        int facing = connector.facing();
        ConnectorState state = connector.state()
            .copy();
        world.setBlock(x, y, z, SccPort.cable, 0, 3);
        TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
        if (cable == null) {
            cable = new TileEntityCable(false);
            cable.setWorldObj(world);
            cable.xCoord = x;
            cable.yCoord = y;
            cable.zCoord = z;
            world.setTileEntity(x, y, z, cable);
        }
        cable.setHasCable(false);
        cable.addPart(facing, state);
        return cable;
    }

    /** Lets a panel or monitor into the block of a lone connector, if that side is free. */
    public static void makeRoom(EntityPlayer player, World world, int x, int y, int z, int side) {
        TileEntityStorageConnector connector = world.getBlock(x, y, z) instanceof BlockStorageConnector
            ? BlockStorageConnector.connectorAt(world, x, y, z)
            : null;
        if (connector == null || world.isRemote
            || player.isSneaking()
            || connector.facing() == side
            || !SccSecurity.check(player, world, x, y, z, SccSecurity.Right.BUILD)) {
            return;
        }
        openForParts(world, x, y, z, connector).markPartChanged();
        NetworkCache.invalidate(world);
    }

    /** Shows the part on the client at once; {@link PlacementGuess} removes it if the server refuses. */
    private static void showPart(World world, final TileEntityCable cable, final int facing, ItemStack stack) {
        if (cable == null || cable.getPart(facing) != null) {
            return;
        }
        final ConnectorState shown = cable.addPart(facing, stateFromStack(stack, facing));
        cable.markPartChanged();
        PlacementGuess.add(world, cable.xCoord, cable.yCoord, cable.zCoord, System.currentTimeMillis(), new Runnable() {

            @Override
            public void run() {
                if (!cable.isInvalid() && cable.getPart(facing) == shown) {
                    cable.removePart(facing);
                    cable.markPartChanged();
                }
            }
        });
    }

    private static ConnectorState stateFromStack(ItemStack stack, int facing) {
        ConnectorState state = new ConnectorState();
        if (stack != null && stack.hasTagCompound()) {
            state.load(stack.getTagCompound());
        }
        state.setFacing(facing);
        return state;
    }

    /** Creates the drop item of a connector part, carrying its settings. */
    public static ItemStack createStack(ConnectorState state) {
        return stackFor(net.minecraft.item.Item.getItemFromBlock(SccPort.storageConnector), state);
    }

    static ItemStack stackFor(net.minecraft.item.Item item, ConnectorState state) {
        ItemStack stack = new ItemStack(item, 1, 0);
        NBTTagCompound tag = new NBTTagCompound();
        if (state != null) {
            state.save(tag);
        }
        // Facing belongs to the placed connector, not to the item; omit it so a broken connector
        // without changed settings carries no NBT and stacks with a freshly crafted one.
        tag.removeTag("facing");
        if (!tag.hasNoTags()) {
            stack.setTagCompound(tag);
        }
        return stack;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> tooltip, boolean advanced) {
        TooltipLines.add(tooltip, StatCollector.translateToLocal("scc.tip.storage_connector"));
    }
}
