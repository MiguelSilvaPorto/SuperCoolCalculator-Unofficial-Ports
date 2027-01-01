package io.github.miguelsilvaporto.sccport.sky;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.forge.ForgeSounds;
import io.github.miguelsilvaporto.sccport.sparks.StarBurstPayload;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;
import io.github.miguelsilvaporto.sccport.structure.StructureKind;
import io.github.miguelsilvaporto.sccport.structure.StructureSurvey;
import io.github.miguelsilvaporto.sccport.structure.StructureWorld;

/** Connects {@link SkyHarvesterCore} to a Minecraft world without ever loading chunks. */
public final class SkyHarvesterWorldImpl implements SkyHarvesterWorld {

    private final World world;
    private final int x;
    private final int y;
    private final int z;

    public SkyHarvesterWorldImpl(World world, int x, int y, int z) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public boolean blockLoaded(int bx, int by, int bz) {
        return world != null && world.blockExists(bx, by, bz);
    }

    @Override
    public boolean isFormed(int bx, int by, int bz) {
        if (!world.blockExists(bx, by, bz)) {
            return false;
        }
        Block block = world.getBlock(bx, by, bz);
        if (!(block instanceof BlockSkyHarvester)) {
            return false;
        }
        int size = ((BlockSkyHarvester) block).harvesterSize();
        if (size > 1) {
            GreatHarvester.Survey survey = GreatHarvester.survey(world, bx, by, bz, size);
            if (survey == null) {
                // A deck chunk is not loaded: keep the last synced formation state.
                return BlockSkyHarvester.isFormed(world.getBlockMetadata(bx, by, bz));
            }
            return survey.complete();
        }
        StructureSurvey survey = StructureKind.SKY_HARVESTER.survey(StructureWorld.of(world), bx, by, bz, size);
        if (survey.hasUnloaded()) {
            return false;
        }
        return survey.complete();
    }

    @Override
    public void setFormed(int bx, int by, int bz, boolean formed) {
        if (!world.blockExists(bx, by, bz)) {
            return;
        }
        Block block = world.getBlock(bx, by, bz);
        int size = block instanceof BlockSkyHarvester ? ((BlockSkyHarvester) block).harvesterSize() : 1;
        if (size > 1) {
            GreatHarvester.applyFormed(world, bx, by, bz, size, formed);
            return;
        }
        BlockSkyHarvester.setFormed(world, bx, by, bz, formed);
        for (int i = 1; i <= GreatHarvester.masts(size); i++) {
            int my = by + i;
            if (!world.blockExists(bx, my, bz)) {
                continue;
            }
            BlockHarvesterMast.setFormed(world, bx, my, bz, formed);
            if (!formed) {
                BlockHarvesterMast.setLit(world, bx, my, bz, false);
            }
        }
    }

    @Override
    public void setMastLit(int bx, int by, int bz, boolean lit) {
        BlockHarvesterMast.setLit(world, bx, by, bz, lit);
    }

    @Override
    public boolean isSkyWorld() {
        return SkyWorld.isSkyWorld(world);
    }

    @Override
    public boolean canSeeSky(int bx, int by, int bz) {
        return world.blockExists(bx, by, bz) && world.canBlockSeeTheSky(bx, by, bz);
    }

    @Override
    public boolean isRainingAt(int bx, int by, int bz) {
        if (!world.blockExists(bx, by, bz) || !world.isRaining()) {
            return false;
        }
        if (world.getBiomeGenForCoords(bx, bz)
            .getIntRainfall() <= 0) {
            return false;
        }
        return world.canBlockSeeTheSky(bx, by, bz);
    }

    @Override
    public long dayTime() {
        return world.getWorldTime();
    }

    @Override
    public long gameTime() {
        return world.getTotalWorldTime();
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
                x,
                y,
                z,
                wanted,
                simulate,
                io.github.miguelsilvaporto.sccport.controller.PowerGroups.HARVESTERS)
            .drawn();
    }

    @Override
    public boolean shed() {
        NetworkView view = NetworkCache.view(world, x, y, z);
        return view != null && view.isShed(io.github.miguelsilvaporto.sccport.controller.PowerGroups.HARVESTERS);
    }

    @Override
    public boolean hasPowerSource() {
        return SkyPower.hasSource(world, x, y, z);
    }

    @Override
    public long givePower(long amount) {
        return SkyPower
            .feed(world, x, y, z, amount, io.github.miguelsilvaporto.sccport.controller.PowerGroups.SRC_PHOTONS);
    }

    @Override
    public boolean hasPowerTarget() {
        return SkyPower.hasSource(world, x, y, z);
    }

    @Override
    public ItemStack insertNetwork(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) {
            return null;
        }
        NetworkView view = NetworkCache.view(world, x, y, z);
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
            int nx = x + offset[0];
            int ny = y + offset[1];
            int nz = z + offset[2];
            if (!world.blockExists(nx, ny, nz)) {
                continue;
            }
            Block block = world.getBlock(nx, ny, nz);
            if (block == null || NetworkBlocks.isNetworkBlock(block)) {
                continue;
            }
            TileEntity tile = world.getTileEntity(nx, ny, nz);
            if (tile instanceof IInventory && !(tile instanceof TileEntitySkyHarvester)) {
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
    public void playSound(String key, double sx, double sy, double sz, float volume, float pitch) {
        if (world == null || world.isRemote || key == null) {
            return;
        }
        if (key.startsWith("forge_")) {
            ForgeSounds.play(world, sx, sy, sz, key, volume, pitch);
        } else {
            world.playSoundEffect(sx, sy, sz, "scc_sky:" + key, volume, pitch);
        }
    }

    @Override
    public void burst(int bx, int by, int bz, int kind) {
        if (world == null || world.isRemote) {
            return;
        }
        int size = 1;
        if (world.blockExists(bx, by, bz)) {
            Block block = world.getBlock(bx, by, bz);
            if (block instanceof BlockSkyHarvester) {
                size = ((BlockSkyHarvester) block).harvesterSize();
            }
        }
        double py = kind == 1 ? by + GreatHarvester.lensHeight(size) : by + 1.5D;
        StarBurstPayload.send(world, bx + 0.5D, py, bz + 0.5D, StarBurstPayload.HARVESTER_FORMED);
    }

    @Override
    public void sync() {
        if (world == null || world.isRemote || !world.blockExists(x, y, z)) {
            return;
        }
        world.markBlockForUpdate(x, y, z);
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
            if (player.openContainer instanceof ContainerSkyHarvester
                && ((ContainerSkyHarvester) player.openContainer).isFor(x, y, z)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void awardStarLog(String id) {
        if (world == null || id == null) {
            return;
        }
        if (id.startsWith("matter_")) {
            io.github.miguelsilvaporto.sccport.cosmos.StarLog.awardNear(world, x, y, z, 32.0D, id);
        } else {
            io.github.miguelsilvaporto.sccport.achievement.SccAchievements.awardNear(world, x, y, z, id);
        }
    }
}
