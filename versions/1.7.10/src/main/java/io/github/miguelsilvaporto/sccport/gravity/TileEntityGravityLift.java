/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Gravity Lift tile entity,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), cosmos/GravityLiftBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.common.util.ForgeDirection;

import cofh.api.energy.IEnergyReceiver;
import cpw.mods.fml.common.Optional;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;

/** Buffer of 4000 FE and the distance to the partner above, which the client draws as a beam. */
@Optional.Interface(iface = "cofh.api.energy.IEnergyReceiver", modid = "CoFHAPI|energy", striprefs = true)
public class TileEntityGravityLift extends TileEntity implements IEnergyReceiver, BlockSettingsHost {

    public static final int BUFFER = 4000;
    public static final int INPUT = 1000;

    private int up;
    private int timer;
    private int energy;

    public int up() {
        return up;
    }

    public int energy() {
        return energy;
    }

    @Override
    public NBTTagCompound captureSettings() {
        if (up <= 0) {
            return null;
        }
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("LiftUp", up);
        return tag;
    }

    @Override
    public void applySettings(NBTTagCompound settings) {
        int wanted = settings == null ? 0 : settings.getInteger("LiftUp");
        up = Math.max(0, Math.min(GravityLift.MAX_DISTANCE, wanted));
        markDirty();
    }

    public NBTTagCompound captureItemExtras() {
        NBTTagCompound tag = new NBTTagCompound();
        if (energy > 0) {
            tag.setInteger("energy", energy);
        }
        return tag;
    }

    public void applyItemExtras(NBTTagCompound blockTag) {
        if (blockTag == null || !blockTag.hasKey("energy", 99)) {
            return;
        }
        energy = Math.max(0, Math.min(BUFFER, blockTag.getInteger("energy")));
        markDirty();
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    boolean payFromBuffer(long cost) {
        if (cost < 0L || cost > energy) {
            return false;
        }
        energy -= (int) cost;
        markDirty();
        return true;
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        if (++timer >= 10) {
            timer = 0;
            int found = GravityLift.findUp(worldObj, xCoord, yCoord, zCoord);
            if (found != up) {
                up = found;
                markDirty();
                worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
            }
        }
        if (up > 0) {
            for (Object each : worldObj.playerEntities) {
                EntityPlayer player = (EntityPlayer) each;
                if (inBeam(player.boundingBox)) {
                    player.fallDistance = 0.0F;
                }
            }
        }
    }

    private boolean inBeam(AxisAlignedBB box) {
        return box.maxX > xCoord + 0.05D && box.minX < xCoord + 0.95D
            && box.maxZ > zCoord + 0.05D
            && box.minZ < zCoord + 0.95D
            && box.maxY > yCoord + 1
            && box.minY < yCoord + up + 1.0D;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("LiftUp", up);
        tag.setInteger("LiftFE", energy);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        up = Math.max(0, Math.min(GravityLift.MAX_DISTANCE, tag.getInteger("LiftUp")));
        energy = Math.max(0, Math.min(BUFFER, tag.getInteger("LiftFE")));
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("LiftUp", up);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 0, tag);
    }

    @Override
    public void onDataPacket(NetworkManager manager, S35PacketUpdateTileEntity packet) {
        up = packet.func_148857_g()
            .getInteger("LiftUp");
    }

    @SideOnly(Side.CLIENT)
    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return AxisAlignedBB.getBoundingBox(xCoord, yCoord, zCoord, xCoord + 1, yCoord + up + 1, zCoord + 1);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public double getMaxRenderDistanceSquared() {
        return 128.0D * 128.0D;
    }

    @Override
    public int receiveEnergy(ForgeDirection from, int amount, boolean simulate) {
        int taken = Math.max(0, Math.min(Math.min(amount, INPUT), BUFFER - energy));
        if (!simulate && taken > 0) {
            energy += taken;
            markDirty();
        }
        return taken;
    }

    @Override
    public int getEnergyStored(ForgeDirection from) {
        return energy;
    }

    @Override
    public int getMaxEnergyStored(ForgeDirection from) {
        return BUFFER;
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
