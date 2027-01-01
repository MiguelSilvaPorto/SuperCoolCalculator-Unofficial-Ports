/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Constructor entity, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ConstructorBlockEntity.java. Placement and drops go through the network or a
 * fallback drop so no item is lost when an action fails.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Constructor: places blocks or drops items from the network in front of its facing side. */
public class TileEntityConstructor extends TileEntity implements SettingsCardHost {

    public static final int MODE_PLACE = 0;
    public static final int MODE_DROP = 1;
    public static final int ORDER_FIRST = 0;
    public static final int ORDER_ROUND = 1;
    public static final int ORDER_RANDOM = 2;
    public static final int MIN_EVERY = 1;
    public static final int MAX_EVERY = 100;
    public static final int DEFAULT_EVERY = 10;

    private final ItemFilter filter = new ItemFilter();
    private int mode;
    private int order;
    private int every = DEFAULT_EVERY;
    private long placed;
    private UUID owner;
    private String ownerName = "";
    private transient long nextAttempt;
    private transient int cursor;

    public ItemFilter filter() {
        return filter;
    }

    public void setFilterEntry(int slot, String entry) {
        filter.set(slot, entry);
        io.github.miguelsilvaporto.sccport.diagnostics.SccStory.recordAt(
            worldObj,
            xCoord,
            yCoord,
            zCoord,
            io.github.miguelsilvaporto.sccport.diagnostics.SccStory.Kind.FILTER_CHANGED,
            "constructor");
        markSync();
    }

    public int mode() {
        return mode;
    }

    public void cycleMode() {
        mode = mode == MODE_PLACE ? MODE_DROP : MODE_PLACE;
        markSync();
    }

    public int order() {
        return order;
    }

    public void cycleOrder() {
        order = (Math.max(0, order) + 1) % 3;
        cursor = 0;
        markSync();
    }

    public int every() {
        return every;
    }

    public void setEvery(int value) {
        every = Math.max(MIN_EVERY, Math.min(MAX_EVERY, value));
        nextAttempt = 0L;
        markSync();
    }

    public long placed() {
        return placed;
    }

    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName == null ? "" : ownerName;
    }

    public void setOwner(UUID owner, String ownerName) {
        this.owner = owner;
        this.ownerName = ownerName == null ? "" : ownerName;
        markSync();
    }

    public void setOwner(EntityPlayer player) {
        if (player != null) {
            setOwner(player.getUniqueID(), player.getCommandSenderName());
        }
    }

    public static String modeId(int mode) {
        return mode == MODE_DROP ? "drop" : "place";
    }

    public static int modeOf(String id) {
        return "drop".equals(id) ? MODE_DROP : MODE_PLACE;
    }

    public static String orderId(int order) {
        switch (order) {
            case ORDER_ROUND:
                return "round";
            case ORDER_RANDOM:
                return "random";
            default:
                return "first";
        }
    }

    public static int orderOf(String id) {
        if ("round".equals(id)) {
            return ORDER_ROUND;
        }
        if ("random".equals(id)) {
            return ORDER_RANDOM;
        }
        return ORDER_FIRST;
    }

    public void markSync() {
        super.markDirty();
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    @Override
    public NBTTagCompound captureSettings() {
        if (mode == MODE_PLACE && order == ORDER_FIRST
            && every == DEFAULT_EVERY
            && filter.isEmpty()
            && !filter.blacklist()) {
            return null;
        }
        return copySettings();
    }

    @Override
    public NBTTagCompound copySettings() {
        NBTTagCompound tag = new NBTTagCompound();
        writeConfig(tag);
        return tag;
    }

    @Override
    public boolean pasteSettings(NBTTagCompound settings) {
        if (settings == null) {
            return false;
        }
        readConfig(settings);
        nextAttempt = 0L;
        cursor = 0;
        markSync();
        return true;
    }

    private void writeConfig(NBTTagCompound tag) {
        filter.save(tag);
        tag.setString("mode", modeId(mode));
        tag.setString("order", orderId(order));
        tag.setInteger("every", every);
    }

    private void readConfig(NBTTagCompound tag) {
        filter.load(tag);
        mode = modeOf(tag.getString("mode"));
        order = orderOf(tag.getString("order"));
        every = tag.hasKey("every") ? Math.max(MIN_EVERY, Math.min(MAX_EVERY, tag.getInteger("every"))) : DEFAULT_EVERY;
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
        long now = worldObj.getTotalWorldTime();
        if (now < nextAttempt) {
            return;
        }
        nextAttempt = now + Math.max(1, every);
        if (worldObj.isBlockIndirectlyGettingPowered(xCoord, yCoord, zCoord)) {
            return;
        }
        try {
            attempt(worldObj);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Constructor operation failed",
                ignored);
            // A bad target or block never stops the server tick.
        }
    }

    private boolean attempt(final World world) {
        Block self = world.getBlock(xCoord, yCoord, zCoord);
        if (!(self instanceof BlockConstructor)) {
            return false;
        }
        int facing = PartFrontTurn.facingOf(world.getBlockMetadata(xCoord, yCoord, zCoord));
        ForgeDirection direction = ForgeDirection.getOrientation(facing);
        final int tx = xCoord + direction.offsetX;
        final int ty = yCoord + direction.offsetY;
        final int tz = zCoord + direction.offsetZ;
        if (!world.blockExists(tx, ty, tz)) {
            return false;
        }
        List<String> entries = filter.positiveEntries();
        if (entries.isEmpty()) {
            return false;
        }
        List<String> ordered = ordered(entries, world);
        NetworkView view;
        try {
            view = NetworkCache.view(world, xCoord, yCoord, zCoord);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Constructor operation failed",
                ignored);
            return false;
        }
        if (view == null || view.storages()
            .isEmpty()) {
            return false;
        }
        view.keepFresh(this);
        if (view.isDiscovering() && !view.readMissing()) {
            return false;
        }
        for (String entry : ordered) {
            Item item = ItemFilter.itemOfEntry(entry);
            if (item == null) {
                continue;
            }
            ItemKey key = availableKey(view, item, entry);
            if (key == null) {
                continue;
            }
            if (mode == MODE_PLACE) {
                if (tryPlace(world, view, key, tx, ty, tz, direction)) {
                    placed++;
                    cursor = cursor % Math.max(1, entries.size());
                    markSync();
                    return true;
                }
            } else if (tryDrop(world, view, key, direction)) {
                placed++;
                markSync();
                return true;
            }
        }
        return false;
    }

    private List<String> ordered(List<String> entries, final World world) {
        List<String> ordered = new ArrayList<String>(entries);
        int size = ordered.size();
        if (order == ORDER_ROUND && size > 1) {
            int start = Math.floorMod(cursor, size);
            List<String> rotated = new ArrayList<String>(size);
            for (int i = 0; i < size; i++) {
                rotated.add(ordered.get((start + i) % size));
            }
            cursor = (start + 1) % size;
            return rotated;
        }
        if (order == ORDER_RANDOM && size > 1) {
            try {
                Collections.shuffle(ordered, world.rand);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                    "Constructor operation failed",
                    ignored);
                // Keep the deterministic order.
            }
        }
        return ordered;
    }

    private static ItemKey availableKey(NetworkView view, Item item, String entry) {
        ItemKey direct = ItemFilter.keyOfEntry(entry);
        if (direct != null) {
            try {
                if (view.count(direct) > 0L) {
                    return direct;
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                    "Constructor operation failed",
                    ignored);
                // Fall through to scanning variants.
            }
        }
        try {
            for (java.util.Map.Entry<ItemKey, Long> stock : view.list()
                .entrySet()) {
                ItemKey key = stock.getKey();
                Long amount = stock.getValue();
                if (key != null && amount != null
                    && amount.longValue() > 0L
                    && key.getItem() == item
                    && ItemFilter.entryMeansDamage(entry, key.getDamage())) {
                    return key;
                }
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Constructor operation failed",
                ignored);
            // An unreadable stock list means no candidate.
        }
        return null;
    }

    private boolean tryPlace(final World world, NetworkView view, ItemKey key, final int tx, final int ty, final int tz,
        ForgeDirection direction) {
        ItemStack prototype = key.toStack(1);
        if (prototype == null || !(prototype.getItem() instanceof ItemBlock)) {
            return false;
        }
        final ItemBlock itemBlock = (ItemBlock) prototype.getItem();
        final Block block = itemBlock.field_150939_a;
        if (block == null || block == Blocks.air) {
            return false;
        }
        Block existing = world.getBlock(tx, ty, tz);
        if (existing != null && !existing.isAir(world, tx, ty, tz) && !existing.isReplaceable(world, tx, ty, tz)) {
            return false;
        }
        if (!block.canPlaceBlockAt(world, tx, ty, tz)) {
            return false;
        }
        if (!block.canPlaceBlockOnSide(world, tx, ty, tz, ForgeDirection.OPPOSITES[direction.ordinal()])) {
            return false;
        }
        if (!PartProtection
            .canPlace(world, tx, ty, tz, world.getBlock(xCoord, yCoord, zCoord), null, prototype, owner, ownerName)) {
            return false;
        }
        PartMachineLogic.Sink sink = new PartMachineLogic.Sink() {

            @Override
            public void drop(ItemStack stack) {
                PartMachineLogic.spawnDropped(world, xCoord + 0.5D, yCoord + 0.85D, zCoord + 0.5D, stack, false);
            }
        };
        boolean done = PartMachineLogic.takeAndUse(view, key, new PartMachineLogic.Use() {

            @Override
            public boolean use(ItemStack stack) {
                if (stack == null || !(stack.getItem() instanceof ItemBlock)) {
                    return false;
                }
                Block toPlace = ((ItemBlock) stack.getItem()).field_150939_a;
                if (toPlace == null || toPlace == Blocks.air) {
                    return false;
                }
                return world.setBlock(tx, ty, tz, toPlace, stack.getItemDamage(), 3);
            }
        }, sink);
        if (done) {
            try {
                world.playSoundEffect(tx + 0.5D, ty + 0.5D, tz + 0.5D, block.stepSound.getBreakSound(), 0.7F, 1.0F);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                    "Constructor operation failed",
                    ignored);
                // Sound is optional.
            }
        }
        return done;
    }

    private boolean tryDrop(final World world, NetworkView view, ItemKey key, final ForgeDirection direction) {
        if (!world.blockExists(xCoord + direction.offsetX, yCoord + direction.offsetY, zCoord + direction.offsetZ)) {
            return false;
        }
        PartMachineLogic.Sink sink = new PartMachineLogic.Sink() {

            @Override
            public void drop(ItemStack stack) {
                PartMachineLogic.spawnDropped(world, xCoord + 0.5D, yCoord + 0.85D, zCoord + 0.5D, stack, false);
            }
        };
        return PartMachineLogic.takeAndUse(view, key, new PartMachineLogic.Use() {

            @Override
            public boolean use(ItemStack stack) {
                double dx = xCoord + 0.5D + direction.offsetX * 0.7D;
                double dy = yCoord + 0.5D + direction.offsetY * 0.7D;
                double dz = zCoord + 0.5D + direction.offsetZ * 0.7D;
                return PartMachineLogic.spawnDropped(world, dx, dy, dz, stack, true);
            }
        }, sink);
    }

    private void writeState(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        writeConfig(tag);
        tag.setLong("placed", placed);
        if (owner != null) {
            tag.setString("owner", owner.toString());
            tag.setString("ownerName", ownerName == null ? "" : ownerName);
        }
    }

    private void readState(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        readConfig(tag);
        placed = Math.max(0L, tag.getLong("placed"));
        owner = null;
        ownerName = "";
        if (tag.hasKey("owner")) {
            try {
                owner = UUID.fromString(tag.getString("owner"));
                ownerName = tag.getString("ownerName");
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                    "Constructor operation failed",
                    ignored);
                owner = null;
                ownerName = "";
            }
        }
        nextAttempt = 0L;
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
