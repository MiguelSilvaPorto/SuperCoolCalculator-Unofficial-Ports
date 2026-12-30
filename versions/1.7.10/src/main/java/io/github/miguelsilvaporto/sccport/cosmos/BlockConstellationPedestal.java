/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Constellation Pedestal block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ConstellationPedestalBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Pedestal that holds an Orbit Formation and up to six satellite placeholders. */
public class BlockConstellationPedestal extends Block implements ITileEntityProvider, CosmosTooltip {

    private static final Map<World, Map<Long, PendingDrop>> PENDING = Collections
        .synchronizedMap(new WeakHashMap<World, Map<Long, PendingDrop>>());

    private IIcon iconSide;
    private IIcon iconTop;
    private IIcon iconBottom;

    private static final class PendingDrop {

        final int slots;
        final ItemStack formation;

        PendingDrop(int slots, ItemStack formation) {
            this.slots = slots;
            this.formation = formation == null ? null : formation.copy();
        }
    }

    private static long positionKey(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (y & 0xFFF) << 26) | (long) (z & 0x3FFFFFF);
    }

    public BlockConstellationPedestal() {
        super(Material.iron);
        setHardness(3.5F);
        // 1.7.10 scales resistance by 3/5, so 10 gives the original 6.0.
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setLightLevel(6.0F / 15.0F);
        setBlockBounds(1.0F / 16.0F, 0.0F, 1.0F / 16.0F, 15.0F / 16.0F, 14.0F / 16.0F, 15.0F / 16.0F);
        setBlockName("constellation_pedestal");
        setBlockTextureName(CosmosMod.MODID + ":constellation_pedestal_side");
        setHarvestLevel("pickaxe", 0);
        setLightOpacity(0);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityConstellationPedestal();
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    public static int slots(World world, int x, int y, int z) {
        if (world == null || !world.blockExists(x, y, z)) {
            return TileEntityConstellationPedestal.MIN_SLOTS;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        return tile instanceof TileEntityConstellationPedestal ? ((TileEntityConstellationPedestal) tile).slots()
            : TileEntityConstellationPedestal.MIN_SLOTS;
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (world == null || world.isRemote || stack == null) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityConstellationPedestal && stack.hasTagCompound()
            && stack.stackTagCompound.hasKey("PedestalSlots")) {
            ((TileEntityConstellationPedestal) tile).setSlots(stack.stackTagCompound.getInteger("PedestalSlots"));
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player == null || world == null) {
            return false;
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (held != null && held.getItem() instanceof ItemConstellationExpansion) {
            return ((ItemConstellationExpansion) held.getItem())
                .onItemUse(held, player, world, x, y, z, side, hitX, hitY, hitZ);
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityConstellationPedestal)) {
            return false;
        }
        if (!world.isRemote && CosmosMod.instance != null) {
            player.openGui(CosmosMod.instance, CosmosMod.GUI_PEDESTAL, world, x, y, z);
        }
        return true;
    }

    @Override
    public void onBlockHarvested(World world, int x, int y, int z, int metadata, EntityPlayer player) {
        if (world == null || world.isRemote || !world.blockExists(x, y, z)) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityConstellationPedestal)) {
            return;
        }
        TileEntityConstellationPedestal pedestal = (TileEntityConstellationPedestal) tile;
        long key = positionKey(x, y, z);
        Map<Long, PendingDrop> pending = PENDING.get(world);
        if (pending == null) {
            pending = new WeakHashMap<Long, PendingDrop>();
            PENDING.put(world, pending);
        }
        pending.put(Long.valueOf(key), new PendingDrop(pedestal.slots(), pedestal.formation()));
    }

    private static PendingDrop takePending(World world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        synchronized (PENDING) {
            Map<Long, PendingDrop> pending = PENDING.get(world);
            if (pending == null) {
                return null;
            }
            PendingDrop drop = pending.remove(Long.valueOf(positionKey(x, y, z)));
            if (pending.isEmpty()) {
                PENDING.remove(world);
            }
            return drop;
        }
    }

    private ArrayList<ItemStack> dropsFor(int slots, ItemStack formation) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        ItemStack self = new ItemStack(this, 1);
        if (slots != TileEntityConstellationPedestal.MIN_SLOTS) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("PedestalSlots", slots);
            self.setTagCompound(tag);
        }
        drops.add(self);
        if (formation != null) {
            drops.add(formation.copy());
        }
        return drops;
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        PendingDrop pending = takePending(world, x, y, z);
        if (pending != null) {
            return dropsFor(pending.slots, pending.formation);
        }
        TileEntity tile = world == null || !world.blockExists(x, y, z) ? null : world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityConstellationPedestal)) {
            ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
            drops.add(new ItemStack(this, 1));
            return drops;
        }
        TileEntityConstellationPedestal pedestal = (TileEntityConstellationPedestal) tile;
        return dropsFor(pedestal.slots(), pedestal.formation());
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        iconSide = register.registerIcon(CosmosMod.MODID + ":constellation_pedestal_side");
        iconTop = register.registerIcon(CosmosMod.MODID + ":constellation_pedestal_top");
        iconBottom = register.registerIcon(CosmosMod.MODID + ":constellation_pedestal_bottom");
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
        return new String[] { "scc.tip.pedestal" };
    }
}
