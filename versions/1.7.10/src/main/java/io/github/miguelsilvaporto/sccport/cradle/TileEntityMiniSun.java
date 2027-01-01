/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Mini Sun block entity adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file gear/MiniSunBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.common.util.ForgeDirection;

import cofh.api.energy.IEnergyReceiver;
import cpw.mods.fml.common.Optional;
import io.github.miguelsilvaporto.sccport.facade.FacadeLight;
import io.github.miguelsilvaporto.sccport.parts.PartProtection;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.sky.SkyPower;

/**
 * Tile entity of the Mini Sun. Every 20 ticks it draws up to 20,000 FE from the SCC network
 * while below 75 %, spends 200 FE (10 FE/t) while lit, grows nearby plants and keeps the orbit
 * lights alive. A redstone signal switches the light off without forgetting the on/off state.
 */
@Optional.Interface(iface = "cofh.api.energy.IEnergyReceiver", modid = "CoFHAPI|energy", striprefs = true)
public class TileEntityMiniSun extends TileEntity implements IEnergyReceiver {

    public static final int CAPACITY = 250000;
    public static final int THRESHOLD = 200;
    public static final int INPUT = 1000;
    public static final int NET_PER_SECOND = 20000;
    public static final int RECHARGE_BELOW = 187500;
    public static final int GROW_RADIUS = 8;
    public static final int GROW_TRIES = 12;
    public static final double SPAWN_RADIUS = 16.0D;

    /** Ring of 16 light positions: 8 on the sun's height, 8 three blocks below. */
    private static final int[][] LIGHTS;

    static {
        int[][] flat = { { 6, 0 }, { -6, 0 }, { 0, 6 }, { 0, -6 }, { 4, 4 }, { 4, -4 }, { -4, 4 }, { -4, -4 } };
        LIGHTS = new int[flat.length * 2][];
        for (int i = 0; i < flat.length; i++) {
            LIGHTS[i] = new int[] { flat[i][0], 0, flat[i][1] };
            LIGHTS[i + flat.length] = new int[] { flat[i][0], -3, flat[i][1] };
        }
    }

    private int energy;
    private boolean on = true;
    private UUID owner;
    private int timer;

    public int energy() {
        return energy;
    }

    public void setEnergy(int value) {
        int clamped = Math.max(0, Math.min(CAPACITY, value));
        if (clamped != energy) {
            energy = clamped;
            markDirty();
        }
    }

    public boolean on() {
        return on;
    }

    public UUID owner() {
        return owner;
    }

    public void setOwner(UUID owner) {
        this.owner = owner;
        markDirty();
    }

    /** True when the block metadata says lit; the client renderer and orbit lights read this. */
    public boolean lit() {
        return worldObj != null && worldObj.blockExists(xCoord, yCoord, zCoord)
            && BlockMiniSun.isLit(worldObj.getBlockMetadata(xCoord, yCoord, zCoord));
    }

    public boolean toggle() {
        on = !on;
        markDirty();
        if (worldObj != null && !worldObj.isRemote) {
            update(false);
        }
        return on;
    }

    public void redstoneChanged() {
        if (worldObj != null && !worldObj.isRemote) {
            update(false);
        }
    }

    @Override
    public boolean canUpdate() {
        return true;
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        timer++;
        if (timer % 20 != 0) {
            return;
        }
        if (energy < RECHARGE_BELOW) {
            long wanted = Math.min(CAPACITY - energy, NET_PER_SECOND);
            long drawn = SkyPower
                .draw(
                    worldObj,
                    xCoord,
                    yCoord,
                    zCoord,
                    wanted,
                    false,
                    io.github.miguelsilvaporto.sccport.controller.PowerGroups.OTHER)
                .drawn();
            if (drawn > 0L) {
                setEnergy((int) Math.min(CAPACITY, energy + drawn));
            }
        }
        update(true);
        if (lit()) {
            if (timer % 40 == 0) {
                placeLights();
            }
            grow();
        }
    }

    private void update(boolean consume) {
        if (worldObj == null || worldObj.isRemote || !worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        boolean nextLit = on && energy >= THRESHOLD
            && !worldObj.isBlockIndirectlyGettingPowered(xCoord, yCoord, zCoord);
        if (nextLit && consume) {
            energy = Math.max(0, energy - THRESHOLD);
            markDirty();
        }
        BlockMiniSun.setLit(worldObj, xCoord, yCoord, zCoord, nextLit);
        SunLights.sun(worldObj, xCoord, yCoord, zCoord, nextLit);
    }

    private EntityPlayer ownerPlayer() {
        if (owner == null || worldObj == null || worldObj.playerEntities == null) {
            return null;
        }
        for (Object each : worldObj.playerEntities) {
            if (each instanceof EntityPlayer && owner.equals(((EntityPlayer) each).getUniqueID())) {
                return (EntityPlayer) each;
            }
        }
        return null;
    }

    private void placeLights() {
        EntityPlayer player = ownerPlayer();
        if (player == null) {
            return;
        }
        for (int[] light : LIGHTS) {
            int lx = xCoord + light[0];
            int ly = yCoord + light[1];
            int lz = zCoord + light[2];
            if (!worldObj.blockExists(lx, ly, lz)) {
                continue;
            }
            Block block = worldObj.getBlock(lx, ly, lz);
            if (block == io.github.miguelsilvaporto.sccport.orbit.OrbitContent.ORBIT_LIGHT) {
                if (worldObj.getBlockMetadata(lx, ly, lz) < 15) {
                    worldObj.setBlockMetadataWithNotify(lx, ly, lz, 15, 2);
                    FacadeLight.refresh(worldObj, lx, ly, lz);
                }
            } else if (block != null && block.isAir(worldObj, lx, ly, lz)
                && worldObj.getBlockLightValue(lx, ly, lz) < 14
                && SccSecurity.checkNear(player, worldObj, lx, ly, lz, SccSecurity.Right.BUILD)
                && PartProtection.canPlace(worldObj, lx, ly, lz, worldObj.getBlock(lx, ly - 1, lz), player, null)) {
                    worldObj
                        .setBlock(lx, ly, lz, io.github.miguelsilvaporto.sccport.orbit.OrbitContent.ORBIT_LIGHT, 15, 3);
                    FacadeLight.refresh(worldObj, lx, ly, lz);
                }
        }
    }

    private void grow() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        for (int i = 0; i < GROW_TRIES; i++) {
            int bx = xCoord + worldObj.rand.nextInt(2 * GROW_RADIUS + 1) - GROW_RADIUS;
            int by = yCoord + worldObj.rand.nextInt(8) - 6;
            int bz = zCoord + worldObj.rand.nextInt(2 * GROW_RADIUS + 1) - GROW_RADIUS;
            if (!worldObj.blockExists(bx, by, bz)) {
                continue;
            }
            Block block = worldObj.getBlock(bx, by, bz);
            if (block != null && plant(block) && block.getTickRandomly()) {
                block.updateTick(worldObj, bx, by, bz, worldObj.rand);
            }
        }
    }

    /** Crops, saplings, stems, reeds, cactus, cocoa and nether wart of 1.7.10. */
    public static boolean plant(Block block) {
        return block instanceof net.minecraft.block.BlockCrops || block instanceof net.minecraft.block.BlockStem
            || block instanceof net.minecraft.block.BlockSapling
            || block instanceof net.minecraft.block.BlockReed
            || block instanceof net.minecraft.block.BlockCactus
            || block instanceof net.minecraft.block.BlockCocoa
            || block instanceof net.minecraft.block.BlockNetherWart;
    }

    @Override
    public void validate() {
        super.validate();
        if (worldObj != null && !worldObj.isRemote) {
            SunLights.sun(worldObj, xCoord, yCoord, zCoord, lit());
            FacadeLight.refreshLoaded(this);
        }
    }

    @Override
    public void invalidate() {
        if (worldObj != null) {
            SunLights.sun(worldObj, xCoord, yCoord, zCoord, false);
        }
        super.invalidate();
    }

    @Override
    public void onChunkUnload() {
        if (worldObj != null) {
            SunLights.sun(worldObj, xCoord, yCoord, zCoord, false);
        }
        super.onChunkUnload();
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("SunFE", energy);
        tag.setBoolean("SunOn", on);
        if (owner != null) {
            tag.setString("SunOwner", owner.toString());
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        energy = Math.max(0, Math.min(CAPACITY, tag.getInteger("SunFE")));
        on = !tag.hasKey("SunOn") || tag.getBoolean("SunOn");
        if (tag.hasKey("SunOwner")) {
            try {
                owner = UUID.fromString(tag.getString("SunOwner"));
            } catch (RuntimeException ignored) {
                owner = null;
            }
        } else {
            owner = null;
        }
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return AxisAlignedBB
            .getBoundingBox(xCoord - 0.5D, yCoord - 0.5D, zCoord - 0.5D, xCoord + 1.5D, yCoord + 1.5D, zCoord + 1.5D);
    }

    // ------------------------------------------------------------------ CoFH RF/FE input

    public int receiveEnergy(int maxReceive, boolean simulate) {
        int accepted = Math.max(0, Math.min(Math.min(maxReceive, INPUT), CAPACITY - energy));
        if (!simulate && accepted > 0) {
            energy += accepted;
            markDirty();
        }
        return accepted;
    }

    public int getEnergyStored() {
        return energy;
    }

    public int getMaxEnergyStored() {
        return CAPACITY;
    }

    public int extractEnergy(int maxExtract, boolean simulate) {
        return 0;
    }

    @Override
    public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
        return receiveEnergy(maxReceive, simulate);
    }

    @Override
    public int getEnergyStored(ForgeDirection from) {
        return getEnergyStored();
    }

    @Override
    public int getMaxEnergyStored(ForgeDirection from) {
        return getMaxEnergyStored();
    }

    @Override
    public boolean canConnectEnergy(ForgeDirection from) {
        return true;
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
