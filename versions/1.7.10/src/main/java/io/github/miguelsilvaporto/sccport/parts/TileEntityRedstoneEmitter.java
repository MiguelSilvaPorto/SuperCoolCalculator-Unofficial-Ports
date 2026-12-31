/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Redstone emitter state, 10 tick checks, limits and NBT adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), network/RedstoneEmitterBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** Tile entity of both redstone emitters. */
public class TileEntityRedstoneEmitter extends TileEntity implements SettingsCardHost {

    private ItemKey item;
    private long amount = RedstoneEmitterLogic.DEFAULT_AMOUNT;
    private int mode;
    private long have;
    private boolean lit;
    private transient long nextCheck;

    public ItemKey item() {
        return item;
    }

    public long amount() {
        return amount;
    }

    public int mode() {
        return mode;
    }

    public long have() {
        return have;
    }

    public boolean lit() {
        return lit;
    }

    @Override
    public NBTTagCompound captureSettings() {
        if (item == null && amount == RedstoneEmitterLogic.DEFAULT_AMOUNT
            && mode == RedstoneEmitterLogic.MODE_AT_LEAST) {
            return null;
        }
        return copySettings();
    }

    @Override
    public NBTTagCompound copySettings() {
        NBTTagCompound tag = new NBTTagCompound();
        if (item != null) {
            String encoded = TerminalItemCodec.encodeKey(item);
            if (encoded != null) {
                tag.setString("item", encoded);
            }
        }
        tag.setLong("amount", amount);
        tag.setInteger("mode", mode);
        return tag;
    }

    @Override
    public boolean pasteSettings(NBTTagCompound settings) {
        if (settings == null) {
            return false;
        }
        item = null;
        if (settings.hasKey("item")) {
            try {
                String encoded = settings.getString("item");
                if (encoded != null && !encoded.isEmpty()) {
                    item = TerminalItemCodec.decodeKey(encoded);
                }
            } catch (Throwable ignored) {
                item = null;
            }
        }
        amount = settings.hasKey("amount") ? RedstoneEmitterLogic.clampAmount(settings.getLong("amount"))
            : RedstoneEmitterLogic.DEFAULT_AMOUNT;
        mode = RedstoneEmitterLogic.normalizeMode(settings.getInteger("mode"));
        nextCheck = 0L;
        markSync();
        return true;
    }

    public void setItem(ItemKey key) {
        item = key;
        nextCheck = 0L;
        markSync();
    }

    public void setAmount(long value) {
        amount = RedstoneEmitterLogic.clampAmount(value);
        nextCheck = 0L;
        markSync();
    }

    public void setMode(int value) {
        mode = RedstoneEmitterLogic.normalizeMode(value);
        nextCheck = 0L;
        markSync();
    }

    public void markSync() {
        markDirty();
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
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
        if (item == null && !lit) {
            if (have != 0L) {
                have = 0L;
                markSync();
            }
            return;
        }
        long now = worldObj.getTotalWorldTime();
        if (now < nextCheck) {
            return;
        }
        nextCheck = now + RedstoneEmitterLogic.INTERVAL;
        long stock = 0L;
        if (item != null) {
            try {
                NetworkView view = NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
                if (view != null) {
                    view.keepFresh(this);
                    if (view.isDiscovering() && !view.readMissing()) {
                        return;
                    }
                    stock = view.count(item);
                }
            } catch (Throwable ignored) {
                stock = 0L;
            }
        }
        boolean signal = RedstoneEmitterLogic.shouldSignal(item != null, mode, stock, amount);
        boolean changed = stock != have || signal != lit;
        have = stock;
        if (signal != lit) {
            lit = signal;
            applyLit();
        }
        if (changed) {
            markSync();
        }
    }

    private void applyLit() {
        World world = worldObj;
        if (world == null) {
            return;
        }
        try {
            Block block = world.getBlock(xCoord, yCoord, zCoord);
            if (block instanceof BlockRedstoneEmitter) {
                int metadata = world.getBlockMetadata(xCoord, yCoord, zCoord);
                int wanted = ((BlockRedstoneEmitter) block).metaWithLit(metadata, lit);
                if (wanted != metadata) {
                    world.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, wanted, 3);
                }
                world.notifyBlocksOfNeighborChange(xCoord, yCoord, zCoord, block);
            }
        } catch (Throwable ignored) {
            // A broken block reference never stops the server tick.
        }
    }

    private void writeState(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        if (item != null) {
            String encoded = TerminalItemCodec.encodeKey(item);
            if (encoded != null) {
                tag.setString("item", encoded);
            }
        }
        tag.setLong("amount", amount);
        tag.setInteger("mode", mode);
        tag.setLong("have", have);
        tag.setBoolean("lit", lit);
    }

    private void readState(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        item = null;
        if (tag.hasKey("item")) {
            try {
                String encoded = tag.getString("item");
                if (encoded != null && !encoded.isEmpty()) {
                    item = TerminalItemCodec.decodeKey(encoded);
                }
            } catch (Throwable ignored) {
                item = null;
            }
        }
        amount = tag.hasKey("amount") ? RedstoneEmitterLogic.clampAmount(tag.getLong("amount"))
            : RedstoneEmitterLogic.DEFAULT_AMOUNT;
        mode = RedstoneEmitterLogic.normalizeMode(tag.getInteger("mode"));
        have = Math.max(0L, tag.getLong("have"));
        lit = tag.getBoolean("lit");
        nextCheck = 0L;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readState(tag);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeState(tag);
    }

    @Override
    public net.minecraft.network.Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeState(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        if (pkt != null) {
            readState(pkt.func_148857_g());
        }
        if (worldObj != null && worldObj.isRemote) {
            worldObj
                .markBlockRangeForRenderUpdate(xCoord - 1, yCoord - 1, zCoord - 1, xCoord + 1, yCoord + 1, zCoord + 1);
        }
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
