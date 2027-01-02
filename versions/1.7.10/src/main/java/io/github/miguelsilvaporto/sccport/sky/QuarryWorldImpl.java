package io.github.miguelsilvaporto.sccport.sky;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.IFluidBlock;
import net.minecraftforge.fluids.IFluidHandler;

import com.mojang.authlib.GameProfile;

import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.breaking.BlockItems;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.forge.ForgeSounds;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Connects {@link QuarryEngine} to a Minecraft world without ever loading a chunk. */
public final class QuarryWorldImpl implements QuarryWorld {

    private final World world;
    private final int coreX;
    private final int coreY;
    private final int coreZ;
    private FakePlayer fakePlayer;
    private UUID fakeOwner;
    private String fakeOwnerName = "";
    private final int harvestTier;

    public QuarryWorldImpl(World world, int coreX, int coreY, int coreZ) {
        this(world, coreX, coreY, coreZ, (SccTier) null);
    }

    public QuarryWorldImpl(World world, int coreX, int coreY, int coreZ, SccTier tier) {
        this.world = world;
        this.coreX = coreX;
        this.coreY = coreY;
        this.coreZ = coreZ;
        this.harvestTier = tier == null ? 0 : tier.ordinal();
    }

    @Override
    public boolean blockLoaded(int x, int y, int z) {
        return world != null && y >= 0 && y < 256 && world.blockExists(x, y, z);
    }

    private long reachedTick = Long.MIN_VALUE;
    private int reachedX;
    private int reachedZ;

    @Override
    public String reach(int x, int y, int z, int most) {
        if (world == null || y < 0 || y > 255) {
            return "unloaded";
        }
        long now = world.getTotalWorldTime();
        if (now == reachedTick && x >> 4 == reachedX && z >> 4 == reachedZ) {
            return null;
        }
        String wait = QuarryChunks.reach(world, coreX, coreY, coreZ, x >> 4, z >> 4, most);
        if (wait == null) {
            reachedTick = now;
            reachedX = x >> 4;
            reachedZ = z >> 4;
        }
        return wait;
    }

    @Override
    public Block blockAt(int x, int y, int z) {
        return blockLoaded(x, y, z) ? world.getBlock(x, y, z) : Blocks.air;
    }

    @Override
    public int metaAt(int x, int y, int z) {
        return blockLoaded(x, y, z) ? world.getBlockMetadata(x, y, z) : 0;
    }

    @Override
    public float hardness(int x, int y, int z, Block block, int meta) {
        return block == null || !blockLoaded(x, y, z) ? -1.0F : block.getBlockHardness(world, x, y, z);
    }

    @Override
    public boolean isAir(int x, int y, int z) {
        if (!blockLoaded(x, y, z)) {
            return true;
        }
        Block block = world.getBlock(x, y, z);
        return block == null || block == Blocks.air || block.getMaterial() == net.minecraft.block.material.Material.air;
    }

    @Override
    public boolean isFluid(int x, int y, int z) {
        if (!blockLoaded(x, y, z)) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        return block != null && block.getMaterial()
            .isLiquid();
    }

    @Override
    public boolean isSourceFluid(int x, int y, int z) {
        if (!blockLoaded(x, y, z)) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        if (block == null || !block.getMaterial()
            .isLiquid()) {
            return false;
        }
        if (block instanceof net.minecraftforge.fluids.BlockFluidFinite) {
            return true; // nothing sustains it and it does not dry up
        }
        // Zero is the source; a falling column has eight and is only flowing.
        return world.getBlockMetadata(x, y, z) == 0;
    }

    @Override
    public boolean isNetworkBlock(int x, int y, int z) {
        return blockLoaded(x, y, z) && NetworkBlocks.isNetworkBlock(world.getBlock(x, y, z));
    }

    @Override
    public boolean holdsItems(int x, int y, int z) {
        if (!blockLoaded(x, y, z)) {
            return false;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile == null) {
            return false;
        }
        if (tile instanceof IInventory) {
            IInventory inventory = (IInventory) tile;
            for (int i = 0; i < inventory.getSizeInventory(); i++) {
                ItemStack stack = inventory.getStackInSlot(i);
                if (stack != null && stack.stackSize > 0) {
                    return true;
                }
            }
        }
        if (tile instanceof IFluidHandler) {
            IFluidHandler handler = (IFluidHandler) tile;
            try {
                net.minecraftforge.fluids.FluidTankInfo[] infos = handler.getTankInfo(null);
                if (infos != null) {
                    for (net.minecraftforge.fluids.FluidTankInfo info : infos) {
                        if (info != null && info.fluid != null && info.fluid.amount > 0) {
                            return true;
                        }
                    }
                }
            } catch (Throwable ignored) {
                // Some tiles only accept a side for getTankInfo; ignore and treat as non-inventory.
            }
        }
        return false;
    }

    @Override
    public boolean hasEntities(int x, int y, int z) {
        if (!blockLoaded(x, y, z)) {
            return false;
        }
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D);
        return !world.getEntitiesWithinAABB(EntityLivingBase.class, box)
            .isEmpty();
    }

    @Override
    public boolean isRedstonePowered(int x, int y, int z) {
        return blockLoaded(x, y, z) && world.isBlockIndirectlyGettingPowered(x, y, z);
    }

    @Override
    public void setAir(int x, int y, int z) {
        if (blockLoaded(x, y, z)) {
            world.setBlock(x, y, z, Blocks.air, 0, 3);
        }
    }

    @Override
    public void setBlock(int x, int y, int z, Block block, int meta) {
        if (blockLoaded(x, y, z)) {
            world.setBlock(x, y, z, block, meta, 3);
        } else {
            // Placement into an unloaded chunk is refused; the work loop checks blockLoaded first.
        }
    }

    @Override
    public boolean fireBreakEvent(int x, int y, int z, Block block, int meta, UUID owner, String ownerName) {
        if (!blockLoaded(x, y, z)) {
            return false;
        }
        if (block == null || !(world instanceof WorldServer)) {
            return true;
        }
        EntityPlayer player = fakePlayer(owner, ownerName);
        BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(x, y, z, world, block, meta, player);
        MinecraftForge.EVENT_BUS.post(event);
        return !event.isCanceled();
    }

    @Override
    public List<ItemStack> drops(int x, int y, int z, int fortune, boolean silk, UUID owner, String ownerName) {
        if (!blockLoaded(x, y, z)) {
            return Collections.emptyList();
        }
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        if (block == null || block == Blocks.air) {
            return Collections.emptyList();
        }
        EntityPlayer player = fakePlayer(owner, ownerName);
        if (player != null) {
            ItemStack tool = virtualTool(fortune, silk, harvestTier);
            if (tool != null) {
                player.inventory.currentItem = 0;
                player.inventory.mainInventory[0] = tool;
            }
        }
        if (silk && block.canSilkHarvest(world, player, x, y, z, meta)) {
            ItemStack whole = BlockItems.silk(block, meta);
            if (whole != null) {
                List<ItemStack> silkDrops = new ArrayList<ItemStack>(1);
                silkDrops.add(whole);
                return silkDrops;
            }
        }
        List<ItemStack> result = block.getDrops(world, x, y, z, meta, silk ? 0 : fortune);
        return result == null ? Collections.<ItemStack>emptyList() : result;
    }

    private ItemStack virtualTool(int fortune, boolean silk, int tier) {
        Item pick = null;
        if (tier <= 0) {
            pick = Items.iron_pickaxe;
        }
        if (pick == null) {
            pick = Items.diamond_pickaxe;
        }
        if (pick == null) {
            return null;
        }
        ItemStack tool = new ItemStack(pick);
        if (silk) {
            tool.addEnchantment(net.minecraft.enchantment.Enchantment.silkTouch, 1);
        } else if (fortune > 0) {
            tool.addEnchantment(net.minecraft.enchantment.Enchantment.fortune, Math.min(5, fortune));
        }
        return tool;
    }

    @Override
    public boolean powerEnabled() {
        return SkyConfig.power();
    }

    @Override
    public long drawPower(long wanted, boolean simulate) {
        return SkyPower
            .draw(
                world,
                coreX,
                coreY,
                coreZ,
                wanted,
                simulate,
                io.github.miguelsilvaporto.sccport.controller.PowerGroups.MACHINES)
            .drawn();
    }

    @Override
    public void storeFluid(int x, int y, int z) {
        if (!isSourceFluid(x, y, z)) {
            return;
        }
        NetworkView view = NetworkCache.view(world, coreX, coreY, coreZ);
        if (view == null) {
            return;
        }
        view.keepFresh(this);
        if (view.isDiscovering() && !view.readMissing()) {
            return;
        }
        Block block = world.getBlock(x, y, z);
        if (block instanceof IFluidBlock && !((IFluidBlock) block).canDrain(world, x, y, z)) {
            return;
        }
        Fluid fluid;
        if (block instanceof IFluidBlock) {
            fluid = ((IFluidBlock) block).getFluid();
        } else if (block.getMaterial() == net.minecraft.block.material.Material.water) {
            fluid = FluidRegistry.WATER;
        } else if (block.getMaterial() == net.minecraft.block.material.Material.lava) {
            fluid = FluidRegistry.LAVA;
        } else {
            fluid = FluidRegistry.lookupFluidForBlock(block);
        }
        if (fluid != null) {
            new NetworkFluids(view).fill(TerminalFluidKey.of(fluid, null), FluidContainerRegistry.BUCKET_VOLUME, false);
        }
    }

    @Override
    public ItemStack insertNetwork(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) {
            return null;
        }
        NetworkView view = NetworkCache.view(world, coreX, coreY, coreZ);
        if (view == null) {
            return stack;
        }
        view.keepFresh(this);
        if (view.isDiscovering() && !view.readMissing()) {
            return stack.copy();
        }
        ItemStack remainder = view.insert(stack.copy(), false);
        return remainder == null || remainder.stackSize <= 0 ? null : remainder;
    }

    @Override
    public ItemStack insertAdjacent(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) {
            return null;
        }
        List<IInventory> inventories = new ArrayList<IInventory>(6);
        int[][] offsets = { { 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 }, { 0, 0, 1 }, { 0, 0, -1 } };
        for (int[] offset : offsets) {
            int nx = coreX + offset[0];
            int ny = coreY + offset[1];
            int nz = coreZ + offset[2];
            if (!blockLoaded(nx, ny, nz)) {
                continue;
            }
            Block block = world.getBlock(nx, ny, nz);
            if (block == null || NetworkBlocks.isNetworkBlock(block)) {
                continue;
            }
            TileEntity tile = world.getTileEntity(nx, ny, nz);
            if (tile instanceof IInventory) {
                inventories.add((IInventory) tile);
            }
        }
        if (inventories.isEmpty()) {
            return stack;
        }
        ItemStack remainder = StorageLogic.insert(inventories, stack.copy(), false);
        return remainder == null || remainder.stackSize <= 0 ? null : remainder;
    }

    @Override
    public ItemStack extractNetwork(ItemStack prototype, int amount) {
        if (prototype == null || amount <= 0) {
            return null;
        }
        NetworkView view = NetworkCache.view(world, coreX, coreY, coreZ);
        if (view == null) {
            return null;
        }
        view.keepFresh(this);
        if (view.isDiscovering() && !view.readMissing()) {
            return null;
        }
        ItemStack extracted = view.extract(prototype, amount, false);
        return extracted == null || extracted.stackSize <= 0 ? null : extracted;
    }

    @Override
    public long gameTime() {
        return world.getTotalWorldTime();
    }

    @Override
    public int maxBuildHeight() {
        return 256;
    }

    @Override
    public void setActive(int x, int y, int z, boolean active) {
        if (world.blockExists(x, y, z)) {
            BlockStarQuarry.setActive(world, x, y, z, active);
        }
    }

    @Override
    public void count(UUID owner, long blocks, boolean finished) {
        io.github.miguelsilvaporto.sccport.cosmos.StarLogStore store = owner == null || world == null ? null
            : io.github.miguelsilvaporto.sccport.cosmos.StarLogStore.get(world);
        if (store == null) {
            return;
        }
        if (blocks > 0L) {
            store.addStat(owner, io.github.miguelsilvaporto.sccport.cosmos.StarStats.QUARRY, blocks);
        }
        if (finished) {
            EntityPlayer player = world.func_152378_a(owner);
            if (player != null) {
                io.github.miguelsilvaporto.sccport.cosmos.StarLog.award(player, "quarry");
            } else {
                store.record(owner, "quarry", io.github.miguelsilvaporto.sccport.cosmos.StarLog.today(world));
            }
        }
    }

    @Override
    public void notice(UUID owner, String ownerName, int x, int y, int z, boolean filled) {
        if (owner == null || world == null || world.isRemote) {
            return;
        }
        EntityPlayer player = world.func_152378_a(owner);
        if (player != null) {
            SccNotices.actionBar(
                player,
                EnumChatFormatting.AQUA,
                filled ? "scc.quarry.notice.filled" : "scc.quarry.notice.done",
                x,
                y,
                z);
        }
    }

    @Override
    public void sync() {
        if (world != null && !world.isRemote && world.blockExists(coreX, coreY, coreZ)) {
            world.markBlockForUpdate(coreX, coreY, coreZ);
        }
    }

    @Override
    public boolean watched() {
        if (world == null) {
            return false;
        }
        for (Object object : world.playerEntities) {
            if (!(object instanceof EntityPlayer)) {
                continue;
            }
            EntityPlayer player = (EntityPlayer) object;
            if (player.openContainer instanceof ContainerStarQuarry
                && ((ContainerStarQuarry) player.openContainer).isFor(coreX, coreY, coreZ)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String blockKey(int x, int y, int z) {
        if (!blockLoaded(x, y, z)) {
            return "";
        }
        Block block = world.getBlock(x, y, z);
        return BlockItems.key(block, world.getBlockMetadata(x, y, z));
    }

    @Override
    public void playSound(String key, double x, double y, double z, float volume, float pitch) {
        if (world == null || world.isRemote || key == null) {
            return;
        }
        if (key.startsWith("forge_")) {
            ForgeSounds.play(world, x, y, z, key, volume, pitch);
        } else {
            world.playSoundEffect(x, y, z, "scc_sky:" + key, volume, pitch);
        }
    }

    private EntityPlayer fakePlayer(UUID owner, String ownerName) {
        if (!(world instanceof WorldServer)) {
            return null;
        }
        if (fakePlayer != null && (owner == null ? fakeOwner == null : owner.equals(fakeOwner))
            && (ownerName == null ? fakeOwnerName.isEmpty() : ownerName.equals(fakeOwnerName))) {
            fakePlayer.setPosition(coreX + 0.5D, coreY + 0.5D, coreZ + 0.5D);
            return fakePlayer;
        }
        UUID uuid = owner == null ? UUID.nameUUIDFromBytes("[SCC Quarry]".getBytes()) : owner;
        String name = ownerName == null || ownerName.isEmpty() ? "[SCC]" : ownerName;
        try {
            fakePlayer = FakePlayerFactory.get((WorldServer) world, new GameProfile(uuid, name));
            fakePlayer.setPosition(coreX + 0.5D, coreY + 0.5D, coreZ + 0.5D);
            fakeOwner = owner;
            fakeOwnerName = ownerName == null ? "" : ownerName;
        } catch (Throwable ignored) {
            fakePlayer = null;
        }
        return fakePlayer;
    }
}
