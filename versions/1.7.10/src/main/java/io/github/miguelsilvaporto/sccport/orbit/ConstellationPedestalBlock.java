/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Constellation Pedestal block: expansion upgrades, window opening and safe drops,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/ConstellationPedestalBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.parts.WrenchDrops;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

public class ConstellationPedestalBlock extends BlockContainer {

    public static final int MIN_SLOTS = 4;
    public static final int MAX_SLOTS = 6;
    public static final int MAX_METADATA = MAX_SLOTS - MIN_SLOTS;
    public static int renderId;

    @SideOnly(Side.CLIENT)
    private IIcon topIcon;
    @SideOnly(Side.CLIENT)
    private IIcon sideIcon;
    @SideOnly(Side.CLIENT)
    private IIcon bottomIcon;

    public ConstellationPedestalBlock() {
        super(Material.iron);
        setBlockName("constellation_pedestal");
        setHardness(3.5F);
        setResistance(10.0F);
        setStepSound(Block.soundTypeMetal);
        setLightLevel(6.0F / 15.0F);
        setLightOpacity(0);
        setHarvestLevel("pickaxe", 0);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityConstellationPedestal();
    }

    /** Slots of a block state: metadata 0, 1, 2 means 4, 5, 6 slots. */
    public static int slots(int metadata) {
        return MIN_SLOTS + Math.max(0, Math.min(MAX_METADATA, metadata));
    }

    public static int slots(IBlockAccess world, int x, int y, int z) {
        if (world == null) {
            return MIN_SLOTS;
        }
        return slots(world.getBlockMetadata(x, y, z));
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
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        topIcon = register.registerIcon(OrbitMod.MODID + ":constellation_pedestal_top");
        sideIcon = register.registerIcon(OrbitMod.MODID + ":constellation_pedestal_side");
        bottomIcon = register.registerIcon(OrbitMod.MODID + ":constellation_pedestal_bottom");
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
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 14.0F / 16.0F, 1.0F);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 14.0F / 16.0F, 1.0F);
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list,
        Entity entity) {
        addBox(
            x + 1.0F / 16.0F,
            y,
            z + 1.0F / 16.0F,
            x + 15.0F / 16.0F,
            y + 3.0F / 16.0F,
            z + 15.0F / 16.0F,
            mask,
            list);
        addBox(
            x + 4.0F / 16.0F,
            y + 3.0F / 16.0F,
            z + 4.0F / 16.0F,
            x + 12.0F / 16.0F,
            y + 11.0F / 16.0F,
            z + 12.0F / 16.0F,
            mask,
            list);
        addBox(x, y + 11.0F / 16.0F, z, x + 1.0F, y + 14.0F / 16.0F, z + 1.0F, mask, list);
    }

    @SuppressWarnings("rawtypes")
    private static void addBox(double minX, double minY, double minZ, double maxX, double maxY, double maxZ,
        AxisAlignedBB mask, List list) {
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
        if (mask != null && box.intersectsWith(mask)) {
            list.add(box);
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 14.0D / 16.0D, z + 1.0D);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 14.0D / 16.0D, z + 1.0D);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world == null || player == null) {
            return false;
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (held != null && held.getItem() instanceof ConstellationExpansionItem) {
            if (world.isRemote) {
                return true;
            }
            expand(world, x, y, z, player, held, (ConstellationExpansionItem) held.getItem());
            return true;
        }
        if (held != null && (held.getItem() instanceof ItemBlock || NetworkBlocks.placesPart(player))) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityConstellationPedestal)) {
            return false;
        }
        if (OrbitMod.instance != null) {
            player.openGui(OrbitMod.instance, OrbitGuiHandler.GUI_PEDESTAL, world, x, y, z);
        }
        return true;
    }

    private static void expand(World world, int x, int y, int z, EntityPlayer player, ItemStack held,
        ConstellationExpansionItem item) {
        int current = slots(world.getBlockMetadata(x, y, z));
        String message = null;
        if (current >= item.slots()) {
            message = "scc.pedestal.expansion.already";
        } else if (current < item.slots() - 1) {
            message = "scc.pedestal.expansion.need_i";
        } else {
            world.setBlockMetadataWithNotify(x, y, z, item.slots() - MIN_SLOTS, 3);
            if (player.capabilities == null || !player.capabilities.isCreativeMode) {
                held.stackSize--;
                if (held.stackSize <= 0) {
                    player.inventory.mainInventory[player.inventory.currentItem] = null;
                }
                PlayerItems.changed(player);
            }
            ServerSounds.playAt(world, x + 0.5D, y + 0.5D, z + 0.5D, SccSoundEvents.AMETHYST_RESONATE, 1.0F, 1.2F);
            ServerSounds.playAt(world, x + 0.5D, y + 0.5D, z + 0.5D, SccSoundEvents.BEACON_SELECT, 0.5F, 1.6F);
            Sparks.burst(world, SparkKind.END_ROD, x + 0.5D, y + 1.0D, z + 0.5D, 20, 0.35D, 0.3D, 0.35D, 0.03D);
            OrbitText
                .message(player, EnumChatFormatting.GOLD, "scc.pedestal.expansion.done", Integer.valueOf(item.slots()));
        }
        if (message != null) {
            OrbitText.message(player, EnumChatFormatting.GRAY, message);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        if (world != null && !world.isRemote) {
            TileEntity tile = world.blockExists(x, y, z) ? world.getTileEntity(x, y, z) : null;
            if (tile instanceof TileEntityConstellationPedestal) {
                TileEntityConstellationPedestal pedestal = (TileEntityConstellationPedestal) tile;
                pedestal.markBroken();
                ItemStack formation = pedestal.getStackInSlot(0);
                if (formation != null && formation.getItem() instanceof OrbitFormationItem) {
                    drop(world, x, y, z, formation);
                } else {
                    if (formation != null && formation.getItem() != null) {
                        drop(world, x, y, z, formation);
                    }
                    for (int i = 1; i < TileEntityConstellationPedestal.SIZE; i++) {
                        ItemStack stack = pedestal.getStackInSlot(i);
                        if (stack != null && stack.getItem() != null) {
                            drop(world, x, y, z, stack);
                        }
                    }
                }
                pedestal.clear();
                for (Object each : new ArrayList<Object>(world.playerEntities)) {
                    if (!(each instanceof EntityPlayerMP)) {
                        continue;
                    }
                    EntityPlayerMP viewer = (EntityPlayerMP) each;
                    if (viewer.openContainer instanceof ContainerConstellationPedestal) {
                        ContainerConstellationPedestal container = (ContainerConstellationPedestal) viewer.openContainer;
                        if (container.world() == world && container.worldX() == x
                            && container.worldY() == y
                            && container.worldZ() == z) {
                            viewer.closeScreen();
                        }
                    }
                }
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
    }

    private static void drop(World world, int x, int y, int z, ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return;
        }
        // A wrench dismantle collects its contents into the player's inventory instead of the ground.
        if (WrenchDrops.record(stack)) {
            return;
        }
        EntityItem entity = new EntityItem(world, x + 0.5D, y + 0.5D, z + 0.5D, stack.copy());
        world.spawnEntityInWorld(entity);
    }

    @Override
    public int damageDropped(int metadata) {
        return Math.max(0, Math.min(MAX_METADATA, metadata));
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>(1);
        Item item = Item.getItemFromBlock(this);
        if (item != null) {
            drops.add(new ItemStack(item, 1, damageDropped(metadata)));
        }
        return drops;
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        Item item = Item.getItemFromBlock(this);
        int metadata = world == null ? 0 : world.getBlockMetadata(x, y, z);
        return item == null ? null : new ItemStack(item, 1, damageDropped(metadata));
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return 6;
    }
}
