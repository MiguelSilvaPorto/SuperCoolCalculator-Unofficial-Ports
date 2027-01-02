/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Saved list of default transmitters, receivers and pending relinks, adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), network/DefaultTransmitters.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wireless;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSavedData;
import net.minecraftforge.common.DimensionManager;

import io.github.miguelsilvaporto.sccport.lang.ChatNumbers;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessTransmitter;

/** Per-save table of a player's default transmitter and the receivers placed in the world. */
public final class WirelessReceivers extends WorldSavedData {

    public static final String NAME = "scc_wireless_receivers";
    public static final int MAX_RECEIVERS = 20000;

    public static final class Rx {

        private final UUID owner;
        private final WirelessLink link;

        public Rx(UUID owner, WirelessLink link) {
            this.owner = owner;
            this.link = link;
        }

        public UUID owner() {
            return owner;
        }

        public WirelessLink link() {
            return link;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof Rx)) {
                return false;
            }
            Rx other = (Rx) obj;
            return (owner == null ? other.owner == null : owner.equals(other.owner))
                && (link == null ? other.link == null : link.equals(other.link));
        }

        @Override
        public int hashCode() {
            int result = owner == null ? 0 : owner.hashCode();
            return 31 * result + (link == null ? 0 : link.hashCode());
        }
    }

    private final Map<UUID, WirelessLink> defaults = new HashMap<UUID, WirelessLink>();
    private final Map<WirelessLink, Rx> receivers = new LinkedHashMap<WirelessLink, Rx>();
    private final Map<WirelessLink, WirelessLink> pending = new LinkedHashMap<WirelessLink, WirelessLink>();

    /** The game makes saved data anew by its name; without this the file could not be loaded. */
    public WirelessReceivers(String name) {
        super(name);
    }

    public WirelessReceivers() {
        super(NAME);
    }

    /** The saved table of the running server, or null outside a real server world. */
    public static WirelessReceivers get(World context) {
        if (context == null) {
            return null;
        }
        World base;
        try {
            base = DimensionManager.getWorld(0);
        } catch (Throwable ignored) {
            base = null;
        }
        if (base == null) {
            base = context;
        }
        if (base.mapStorage == null) {
            return null;
        }
        WirelessReceivers loaded = (WirelessReceivers) base.mapStorage.loadData(WirelessReceivers.class, NAME);
        if (loaded == null) {
            loaded = new WirelessReceivers();
            base.mapStorage.setData(NAME, loaded);
        }
        return loaded;
    }

    public WirelessLink defaultOf(UUID player) {
        return player == null ? null : defaults.get(player);
    }

    public boolean isDefault(UUID player, World world, int x, int y, int z) {
        if (player == null || world == null || world.provider == null) {
            return false;
        }
        WirelessLink link = defaults.get(player);
        return link != null && link.matches(x, y, z, world.provider.dimensionId);
    }

    public void setDefault(UUID player, WirelessLink link) {
        if (player == null) {
            return;
        }
        if (link == null) {
            defaults.remove(player);
        } else {
            defaults.put(player, link);
        }
        markDirty();
    }

    public Rx receiver(WirelessLink position) {
        return receivers.get(position);
    }

    public Map<WirelessLink, Rx> receiverMap() {
        return Collections.unmodifiableMap(new LinkedHashMap<WirelessLink, Rx>(receivers));
    }

    public Map<WirelessLink, WirelessLink> pendingMap() {
        return Collections.unmodifiableMap(new LinkedHashMap<WirelessLink, WirelessLink>(pending));
    }

    public WirelessLink pendingFor(WirelessLink receiver) {
        return pending.get(receiver);
    }

    public boolean pendingTo(WirelessLink receiver, WirelessLink transmitter) {
        return transmitter != null && transmitter.equals(pending.get(receiver));
    }

    public void putPending(WirelessLink receiver, WirelessLink transmitter) {
        if (receiver == null || transmitter == null) {
            return;
        }
        pending.put(receiver, transmitter);
        markDirty();
    }

    public void removePending(WirelessLink receiver) {
        if (receiver != null && pending.remove(receiver) != null) {
            markDirty();
        }
    }

    public void receive(WirelessLink position, UUID owner, WirelessLink link) {
        if (position == null) {
            return;
        }
        Rx next = new Rx(owner, link);
        Rx old = receivers.get(position);
        if (!next.equals(old)) {
            if (old != null || receivers.size() < MAX_RECEIVERS) {
                receivers.put(position, next);
                markDirty();
            }
        }
    }

    public void recordKnown(World world, WirelessLink receiver, WirelessLink transmitter) {
        if (world == null || world.provider == null || receiver == null || transmitter == null) {
            return;
        }
        if (!receivers.containsKey(receiver) && receivers.size() < MAX_RECEIVERS) {
            receivers.put(receiver, new Rx(null, transmitter));
            markDirty();
        }
    }

    public void forget(WirelessLink position) {
        if (position == null) {
            return;
        }
        boolean changed = receivers.remove(position) != null;
        changed |= pending.remove(position) != null;
        if (changed) {
            markDirty();
        }
    }

    public WirelessLink takePending(World world, int x, int y, int z) {
        if (world == null || world.provider == null) {
            return null;
        }
        WirelessLink receiver = new WirelessLink(x, y, z, world.provider.dimensionId);
        if (pending.isEmpty()) {
            return null;
        }
        WirelessLink target = pending.remove(receiver);
        if (target != null) {
            markDirty();
        }
        return target;
    }

    public static void note(World world, int x, int y, int z, UUID owner, WirelessLink link) {
        if (world == null || world.isRemote || world.provider == null) {
            return;
        }
        WirelessReceivers data = get(world);
        if (data == null) {
            return;
        }
        data.receive(new WirelessLink(x, y, z, world.provider.dimensionId), owner, link);
    }

    public static void noteKnown(World world, WirelessLink receiver, WirelessLink transmitter) {
        if (world == null || world.isRemote) {
            return;
        }
        WirelessReceivers data = get(world);
        if (data != null) {
            data.recordKnown(world, receiver, transmitter);
        }
    }

    public static void forget(World world, int x, int y, int z) {
        if (world == null || world.isRemote || world.provider == null) {
            return;
        }
        WirelessReceivers data = get(world);
        if (data != null) {
            data.forget(new WirelessLink(x, y, z, world.provider.dimensionId));
        }
    }

    public static void toggle(EntityPlayer player, TileEntityWirelessTransmitter transmitter) {
        if (player == null || transmitter == null
            || transmitter.getWorldObj() == null
            || transmitter.getWorldObj().isRemote) {
            return;
        }
        World world = transmitter.getWorldObj();
        WirelessReceivers data = get(world);
        if (data == null || world.provider == null) {
            return;
        }
        int x = transmitter.xCoord;
        int y = transmitter.yCoord;
        int z = transmitter.zCoord;
        if (data.isDefault(player.getUniqueID(), world, x, y, z)) {
            data.setDefault(player.getUniqueID(), null);
            player.addChatMessage(new ChatComponentTranslation("scc.msg.transmitter.default.off"));
        } else if (SccSecurity.check(player, world, x, y, z, SccSecurity.Right.BUILD)) {
            data.setDefault(player.getUniqueID(), new WirelessLink(x, y, z, world.provider.dimensionId));
            player.addChatMessage(
                new ChatComponentTranslation("scc.msg.transmitter.default.on", ChatNumbers.args(x, y, z)));
        }
    }

    public static boolean linkNew(EntityPlayer player, TileEntityWirelessReceiver receiver) {
        if (player == null || receiver == null
            || receiver.linked()
            || receiver.getWorldObj() == null
            || receiver.getWorldObj().isRemote) {
            return false;
        }
        WirelessReceivers data = get(receiver.getWorldObj());
        if (data == null) {
            return false;
        }
        WirelessLink target = data.defaultOf(player.getUniqueID());
        if (target == null) {
            return false;
        }
        World world = DimensionManager.getWorld(target.dimension());
        if (world == null) {
            return false;
        }
        if (world.blockExists(target.x(), target.y(), target.z())) {
            TileEntity tile = world.getTileEntity(target.x(), target.y(), target.z());
            if (!(tile instanceof TileEntityWirelessTransmitter)) {
                data.setDefault(player.getUniqueID(), null);
                player.addChatMessage(new ChatComponentTranslation("scc.msg.transmitter.default.gone"));
                return false;
            }
            if (!SccSecurity.check(player, world, target.x(), target.y(), target.z(), SccSecurity.Right.BUILD)) {
                return false;
            }
        }
        receiver.setOwner(player.getUniqueID());
        receiver.link(target.x(), target.y(), target.z(), target.dimension());
        player.addChatMessage(
            new ChatComponentTranslation(
                "scc.msg.receiver.default",
                ChatNumbers.args(target.x(), target.y(), target.z(), dimensionName(target.dimension()))));
        return true;
    }

    /** Human readable dimension name, falling back to the numeric id. */
    public static String dimensionName(int dimension) {
        try {
            WorldProvider provider = DimensionManager.getProvider(dimension);
            if (provider != null) {
                String name = provider.getDimensionName();
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            }
        } catch (Throwable ignored) {
            // Unknown in a headless test or before the provider exists.
        }
        return "Dim " + dimension;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        NBTTagList defaultsTag = new NBTTagList();
        for (Map.Entry<UUID, WirelessLink> entry : defaults.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            NBTTagCompound row = new NBTTagCompound();
            row.setString(
                "player",
                entry.getKey()
                    .toString());
            writeLink(row, "pos", entry.getValue());
            defaultsTag.appendTag(row);
        }
        tag.setTag("defaults", defaultsTag);

        NBTTagList receiversTag = new NBTTagList();
        for (Map.Entry<WirelessLink, Rx> entry : receivers.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            NBTTagCompound row = new NBTTagCompound();
            writeLink(row, "at", entry.getKey());
            Rx value = entry.getValue();
            if (value.owner() != null) {
                row.setString(
                    "owner",
                    value.owner()
                        .toString());
            }
            if (value.link() != null) {
                writeLink(row, "link", value.link());
            }
            receiversTag.appendTag(row);
        }
        if (receiversTag.tagCount() > 0) {
            tag.setTag("receivers", receiversTag);
        }

        NBTTagList pendingTag = new NBTTagList();
        for (Map.Entry<WirelessLink, WirelessLink> entry : pending.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            NBTTagCompound row = new NBTTagCompound();
            writeLink(row, "at", entry.getKey());
            writeLink(row, "to", entry.getValue());
            pendingTag.appendTag(row);
        }
        if (pendingTag.tagCount() > 0) {
            tag.setTag("pending", pendingTag);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        defaults.clear();
        receivers.clear();
        pending.clear();
        NBTTagList defaultsTag = tag.getTagList("defaults", 10);
        for (int i = 0; i < defaultsTag.tagCount(); i++) {
            NBTTagCompound row = defaultsTag.getCompoundTagAt(i);
            UUID player = uuid(row.getString("player"));
            WirelessLink link = readLink(row, "pos");
            if (player != null && link != null) {
                defaults.put(player, link);
            }
        }
        NBTTagList receiversTag = tag.getTagList("receivers", 10);
        for (int i = 0; i < receiversTag.tagCount() && receivers.size() < MAX_RECEIVERS; i++) {
            NBTTagCompound row = receiversTag.getCompoundTagAt(i);
            WirelessLink at = readLink(row, "at");
            if (at == null) {
                continue;
            }
            UUID owner = uuid(row.getString("owner"));
            WirelessLink link = readLink(row, "link");
            receivers.put(at, new Rx(owner, link));
        }
        NBTTagList pendingTag = tag.getTagList("pending", 10);
        for (int i = 0; i < pendingTag.tagCount() && pending.size() < MAX_RECEIVERS; i++) {
            NBTTagCompound row = pendingTag.getCompoundTagAt(i);
            WirelessLink at = readLink(row, "at");
            WirelessLink to = readLink(row, "to");
            if (at != null && to != null) {
                pending.put(at, to);
            }
        }
    }

    private static void writeLink(NBTTagCompound tag, String prefix, WirelessLink link) {
        tag.setInteger(prefix + "Dim", link.dimension());
        tag.setLong(prefix + "Pos", link.packedPosition());
    }

    private static WirelessLink readLink(NBTTagCompound tag, String prefix) {
        if (!tag.hasKey(prefix + "Pos", 4) || !tag.hasKey(prefix + "Dim", 3)) {
            return null;
        }
        long packed = tag.getLong(prefix + "Pos");
        return new WirelessLink(
            WirelessLink.unpackX(packed),
            WirelessLink.unpackY(packed),
            WirelessLink.unpackZ(packed),
            tag.getInteger(prefix + "Dim"));
    }

    private static UUID uuid(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    /** Test helper: every receiver position in sorted order. */
    public List<WirelessLink> receiverPositions() {
        List<WirelessLink> list = new ArrayList<WirelessLink>(receivers.keySet());
        Collections.sort(list, new java.util.Comparator<WirelessLink>() {

            @Override
            public int compare(WirelessLink a, WirelessLink b) {
                int result = Integer.compare(a.dimension(), b.dimension());
                if (result != 0) {
                    return result;
                }
                result = Integer.compare(a.x(), b.x());
                if (result != 0) {
                    return result;
                }
                result = Integer.compare(a.y(), b.y());
                return result != 0 ? result : Integer.compare(a.z(), b.z());
            }
        });
        return list;
    }
}
