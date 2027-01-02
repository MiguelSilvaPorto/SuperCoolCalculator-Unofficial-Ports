package io.github.miguelsilvaporto.sccport.crafter;

import java.util.List;

import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.Upgradable;

/** Calculation Crafter core block (six tiers, 1.4.1 style wiring through the own mod). */
public class BlockCalculationCrafter extends SettingsBlockContainer implements Upgradable {

    private final SccTier tier;
    private final String textureName;

    public BlockCalculationCrafter(SccTier tier) {
        this(tier, CrafterNames.calculation(tier), "calculation_crafter_" + tier.id());
    }

    protected BlockCalculationCrafter(SccTier tier, String name, String textureName) {
        super(Material.rock);
        this.tier = tier;
        this.textureName = textureName;
        setBlockName(name);
        setBlockTextureName("scc_unofficial:" + textureName);
        setCreativeTab(io.github.miguelsilvaporto.sccport.SccPort.tabStorage);
        setHardness(3.5F);
        setResistance(3.0F);
        setStepSound(soundTypeMetal);
    }

    @Override
    public SccTier tier() {
        return tier;
    }

    @Override
    public net.minecraft.block.Block upgradedBlock(SccTier target) {
        if (target == null || target == tier) {
            return this;
        }
        if (this instanceof BlockGreatCrafter) {
            boolean huge = ((BlockGreatCrafter) this).size() == BlockGreatCrafter.HUGE_SIZE;
            return huge ? CrafterBlocks.HUGE.get(target) : CrafterBlocks.BIG.get(target);
        }
        return CrafterBlocks.CALCULATION.get(target);
    }

    protected String textureName() {
        return textureName;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityCalculationCrafter(tier);
    }

    @Override
    public boolean hasTileEntity(int metadata) {
        return true;
    }

    @Override
    public int getRenderType() {
        return CrafterRendererIds.RENDER;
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
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(net.minecraft.client.renderer.texture.IIconRegister register) {
        io.github.miguelsilvaporto.sccport.crafter.client.CrafterIcons.register(register);
        blockIcon = register.registerIcon("scc_unofficial:" + textureName);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        return blockIcon;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world == null || player == null) {
            return false;
        }
        if (!world.isRemote) {
            if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.BUILD)) {
                return true;
            }
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityCalculationCrafter) {
                announce(world, x, y, z, (TileEntityCalculationCrafter) tile, player);
            }
        }
        return true;
    }

    /** Chat report printed when right-clicking a crafter (the original had no window for calculation crafters). */
    protected void announce(World world, int x, int y, int z, TileEntityCalculationCrafter tile, EntityPlayer player) {
        int cap = tile.capacity();
        int free = tile.freeSlots();
        int speed = tile.speed();
        SccNotices.actionBar(
            player,
            new ChatComponentTranslation(
                "scc.msg.crafter.info",
                io.github.miguelsilvaporto.sccport.lang.ChatNumbers.args(
                    io.github.miguelsilvaporto.sccport.tier.TierUpgrades.tierComponent(tile.tier()),
                    Integer.valueOf(cap),
                    Integer.valueOf(Math.max(0, cap - free)),
                    Integer.valueOf(speed))));
        // There is one line above the hotbar: what the crafter is doing replaces what it can do.
        List<CrafterJobView> views = tile.views();
        if (!views.isEmpty()) {
            CrafterJobView view = views.get(0);
            String name = view.result() == null ? "?"
                : view.result()
                    .getDisplayName();
            String status = "scc.job.status." + view.statusKeySuffix();
            net.minecraft.util.IChatComponent jobName = new net.minecraft.util.ChatComponentText(name + " x")
                .appendSibling(io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(view.amount()));
            SccNotices.actionBar(
                player,
                new ChatComponentTranslation(
                    "scc.msg.crafter.job",
                    io.github.miguelsilvaporto.sccport.lang.ChatNumbers.args(
                        jobName,
                        Integer.valueOf(view.step()),
                        Integer.valueOf(view.stepCount()),
                        new ChatComponentTranslation(status),
                        Long.valueOf(view.doneCrafts()),
                        Long.valueOf(view.totalCrafts()))));
        }
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, net.minecraft.entity.EntityLivingBase placer,
        ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, net.minecraft.block.Block block, int metadata) {
        if (world != null && !world.isRemote && !io.github.miguelsilvaporto.sccport.tier.TierUpgrades.swapping()) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityCalculationCrafter) {
                java.util.List<CrafterJob> jobs = ((TileEntityCalculationCrafter) tile).drainJobsForRequeue();
                io.github.miguelsilvaporto.sccport.order.OrderQueue.requeueBroken(world, x, y, z, jobs);
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
    }

    @Override
    public int getLightValue(net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        try {
            return CrafterMeta.active(world.getBlockMetadata(x, y, z)) ? 7 : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }
}
