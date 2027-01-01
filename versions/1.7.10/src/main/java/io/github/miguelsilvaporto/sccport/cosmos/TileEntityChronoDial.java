/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Chrono Dial tile entity adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ChronoDialBlockEntity.java. S03PacketTimeUpdate and WorldInfo replace 1.21 APIs.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S03PacketTimeUpdate;
import net.minecraft.network.play.server.S2BPacketChangeGameState;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldInfo;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** The one Chrono Dial leading its dimension; spends network Chronon to turn sky and weather. */
public class TileEntityChronoDial extends TileEntity implements BlockSettingsHost {

    public static final int TIME_OFF = 0;
    public static final int TIME_DAY = 1;
    public static final int TIME_NIGHT = 2;
    public static final int TIME_FIXED = 3;
    public static final int WEATHER_OFF = 0;
    public static final int WEATHER_CLEAR = 1;
    public static final int WEATHER_RAIN = 2;
    public static final int WEATHER_THUNDER = 3;
    public static final int ST_IDLE = 0;
    public static final int ST_SKIPPING = 1;
    public static final int ST_NO_CHRONON = 2;
    public static final int ST_NO_NETWORK = 3;
    public static final int ST_NO_SKY = 4;
    public static final int ST_PAUSED = 5;
    public static final int ST_OTHER = 6;
    public static final int ST_HOLDING = 7;
    public static final int SKIP_TICKS = 60;
    public static final int NIGHT_FROM = 12600;
    public static final int NIGHT_TO = 23400;
    public static final int NIGHT_TARGET = 14000;

    /** Tests slow the 60 tick transition; never changed in game. */
    public static int slowSkip;

    private static final class Leader {

        final int x;
        final int y;
        final int z;
        final long seen;

        Leader(int x, int y, int z, long seen) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.seen = seen;
        }
    }

    private static final Map<Integer, Leader> LEADERS = new HashMap<Integer, Leader>();

    private int timeMode;
    private int weatherMode;
    private int hour = 12;
    private int status;
    private int skipLeft;
    private int skipTotal = SKIP_TICKS;
    private long skipFrom;
    private long skipTo;
    private int heldTicks;
    private long stock = -1L;
    private long skips;
    private long weatherChanges;
    private long chrononUsed;
    private int slowTick;
    private int weatherTick;
    private boolean weatherBroke;
    private UUID ownerId;
    private String ownerName = "";
    private long otherPos;
    private String otherOwner = "";

    public static void clearLeaders() {
        LEADERS.clear();
    }

    public int timeMode() {
        return timeMode;
    }

    public int weatherMode() {
        return weatherMode;
    }

    public int hour() {
        return hour;
    }

    public int status() {
        return status;
    }

    public boolean skipping() {
        return status == ST_SKIPPING || skipLeft > 0;
    }

    public int skipLeft() {
        return skipLeft;
    }

    public long stock() {
        return stock;
    }

    public long skips() {
        return skips;
    }

    public long weatherChanges() {
        return weatherChanges;
    }

    public long chrononUsed() {
        return chrononUsed;
    }

    public String ownerName() {
        return ownerName == null ? "" : ownerName;
    }

    public String ownerText() {
        return ownerName == null || ownerName.isEmpty() ? CosmosText.tr("scc.gui.chrono.owner.unknown", "unknown")
            : ownerName;
    }

    public long otherPos() {
        return otherPos;
    }

    public String otherPosText() {
        return unpackX(otherPos) + ", " + unpackY(otherPos) + ", " + unpackZ(otherPos);
    }

    public String otherOwner() {
        return otherOwner == null ? "" : otherOwner;
    }

    public String otherOwnerText() {
        return otherOwner == null || otherOwner.isEmpty() ? CosmosText.tr("scc.gui.chrono.owner.unknown", "unknown")
            : otherOwner;
    }

    public void setOwner(UUID id, String name) {
        ownerId = id;
        ownerName = name == null ? "" : name;
        changed();
    }

    public static long packPos(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) y & 0xFFFL) << 26 | (long) z & 0x3FFFFFFL;
    }

    public static int unpackX(long packed) {
        return (int) (packed >> 38);
    }

    public static int unpackY(long packed) {
        return (int) (packed >> 26 & 0xFFFL);
    }

    public static int unpackZ(long packed) {
        return (int) (packed & 0x3FFFFFFL);
    }

    /** Only one dial per dimension; a leader that has not ticked for 40 ticks yields. */
    public static TileEntityChronoDial leaderOf(World world, int x, int y, int z) {
        if (world == null || world.provider == null) {
            return null;
        }
        Leader leader = LEADERS.get(Integer.valueOf(world.provider.dimensionId));
        if (leader == null || (leader.x == x && leader.y == y && leader.z == z)) {
            return null;
        }
        if (Math.abs(world.getTotalWorldTime() - leader.seen) > 40L) {
            return null;
        }
        if (!world.blockExists(leader.x, leader.y, leader.z)) {
            return null;
        }
        TileEntity found = world.getTileEntity(leader.x, leader.y, leader.z);
        return found instanceof TileEntityChronoDial ? (TileEntityChronoDial) found : null;
    }

    private boolean lead(World world) {
        if (world == null || world.provider == null) {
            return true;
        }
        TileEntityChronoDial other = leaderOf(world, xCoord, yCoord, zCoord);
        if (other == null) {
            LEADERS.put(
                Integer.valueOf(world.provider.dimensionId),
                new Leader(xCoord, yCoord, zCoord, world.getTotalWorldTime()));
            return true;
        }
        long packed = packPos(other.xCoord, other.yCoord, other.zCoord);
        if (packed != otherPos || !other.ownerName()
            .equals(otherOwner)) {
            otherPos = packed;
            otherOwner = other.ownerName();
            changed();
        }
        return false;
    }

    public void setTimeMode(int value) {
        timeMode = Math.max(0, Math.min(3, value));
        heldTicks = 0;
        changed();
    }

    public void setWeatherMode(int value) {
        weatherMode = Math.max(0, Math.min(3, value));
        changed();
    }

    public void setHour(int value) {
        hour = Math.floorMod(value, 24);
        heldTicks = 0;
        changed();
    }

    /** Tick-of-day for a clock hour: 0 is dawn at 6000 and 12 is midnight at 18000. */
    public static int ticksOfHour(int value) {
        return Math.floorMod(value * 1000 - 6000, 24000);
    }

    public static double smoothstep(double t) {
        double clamped = Math.max(0.0D, Math.min(1.0D, t));
        return clamped * clamped * (3.0D - 2.0D * clamped);
    }

    public static boolean ownSky(World world) {
        return world != null && world.provider != null && !world.provider.hasNoSky;
    }

    @Override
    public boolean canUpdate() {
        return true;
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote || !(worldObj instanceof WorldServer)) {
            return;
        }
        if (!worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        if (skipLeft > 0) {
            stepSkip((WorldServer) worldObj);
            return;
        }
        int next = evaluate((WorldServer) worldObj);
        if (next != status) {
            status = next;
            changed();
        }
        if (++slowTick >= 40) {
            slowTick = 0;
            long count = countStock((WorldServer) worldObj);
            if (count != stock) {
                stock = count;
                changed();
            }
        }
    }

    private int evaluate(WorldServer world) {
        if (timeMode == TIME_OFF && weatherMode == WEATHER_OFF) {
            return ST_IDLE;
        }
        if (!ownSky(world)) {
            return ST_NO_SKY;
        }
        if (world.isBlockIndirectlyGettingPowered(xCoord, yCoord, zCoord)) {
            return ST_PAUSED;
        }
        NetworkView view = network(world);
        if (view == null || view.storages()
            .isEmpty()) {
            return ST_NO_NETWORK;
        }
        view.keepFresh(this);
        if (!lead(world)) {
            return ST_OTHER;
        }
        int result = ST_IDLE;
        long now = world.getWorldTime();
        int time = (int) Math.floorMod(now, 24000L);
        ControllerConfig config = ControllerConfig.get();
        if (timeMode == TIME_DAY) {
            if (time >= NIGHT_FROM && time < NIGHT_TO) {
                if (!pay(world, view, config.chronoSkipCost())) {
                    return ST_NO_CHRONON;
                }
                startSkip(now, now + (24000L - time));
                skips++;
                return ST_SKIPPING;
            }
        } else if (timeMode == TIME_NIGHT) {
            if (time < NIGHT_FROM || time >= NIGHT_TO) {
                if (!pay(world, view, config.chronoSkipCost())) {
                    return ST_NO_CHRONON;
                }
                startSkip(now, now + Math.floorMod(NIGHT_TARGET - time, 24000));
                skips++;
                return ST_SKIPPING;
            }
        } else if (timeMode == TIME_FIXED) {
            int target = ticksOfHour(hour);
            int delta = Math.floorMod(time - target, 24000);
            if (delta > 40) {
                if (!pay(world, view, config.chronoHoldCost())) {
                    return ST_NO_CHRONON;
                }
                heldTicks = 0;
                startSkip(now, now + Math.floorMod(target - time, 24000));
                skips++;
                return ST_SKIPPING;
            }
            if (++heldTicks >= 24000) {
                if (!pay(world, view, config.chronoHoldCost())) {
                    heldTicks = 24000;
                    return ST_NO_CHRONON;
                }
                heldTicks = 0;
            }
            if (delta > 0) {
                world.setWorldTime(now - delta);
            }
            result = ST_HOLDING;
        }

        if (weatherMode == WEATHER_OFF) {
            weatherBroke = false;
        } else if (++weatherTick >= 20) {
            weatherTick = 0;
            boolean raining = world.getWorldInfo()
                .isRaining();
            boolean thundering = world.getWorldInfo()
                .isThundering();
            boolean wantRain = weatherMode != WEATHER_CLEAR;
            boolean wantThunder = weatherMode == WEATHER_THUNDER;
            weatherBroke = false;
            if (raining != wantRain || thundering != wantThunder) {
                if (pay(world, view, config.chronoWeatherCost())) {
                    setWeather(world, wantRain, wantThunder);
                    weatherChanges++;
                    changed();
                } else {
                    weatherBroke = true;
                }
            }
        }
        return weatherBroke ? ST_NO_CHRONON : result;
    }

    /** Sets WorldInfo and notifies the clients of this dimension immediately. */
    static void setWeather(WorldServer world, boolean rain, boolean thunder) {
        WorldInfo info = world.getWorldInfo();
        info.setRaining(rain);
        info.setThundering(thunder);
        info.setRainTime(rain ? 24000 : 0);
        info.setThunderTime(thunder ? 24000 : 0);
        world.prevRainingStrength = rain ? 1.0F : 0.0F;
        world.rainingStrength = rain ? 1.0F : 0.0F;
        world.prevThunderingStrength = thunder ? 1.0F : 0.0F;
        world.thunderingStrength = thunder ? 1.0F : 0.0F;
        MinecraftServer server = MinecraftServer.getServer();
        if (server != null && server.getConfigurationManager() != null) {
            int dim = world.provider.dimensionId;
            server.getConfigurationManager()
                .sendPacketToAllPlayersInDimension(new S2BPacketChangeGameState(rain ? 1 : 2, 0.0F), dim);
            server.getConfigurationManager()
                .sendPacketToAllPlayersInDimension(new S2BPacketChangeGameState(7, rain ? 1.0F : 0.0F), dim);
            server.getConfigurationManager()
                .sendPacketToAllPlayersInDimension(new S2BPacketChangeGameState(8, thunder ? 1.0F : 0.0F), dim);
        }
    }

    private void startSkip(long from, long to) {
        skipFrom = from;
        skipTo = to;
        skipLeft = slowSkip > 0 ? slowSkip : SKIP_TICKS;
        skipTotal = skipLeft;
        status = ST_SKIPPING;
        changed();
    }

    private void stepSkip(WorldServer world) {
        LEADERS.put(
            Integer.valueOf(world.provider.dimensionId),
            new Leader(xCoord, yCoord, zCoord, world.getTotalWorldTime()));
        skipLeft--;
        double progress = 1.0D - (double) skipLeft / (double) Math.max(1, skipTotal);
        long target = skipFrom + Math.round((double) (skipTo - skipFrom) * smoothstep(progress));
        if (skipLeft <= 0) {
            target = skipTo;
        }
        world.setWorldTime(target);
        MinecraftServer server = MinecraftServer.getServer();
        if (server != null && server.getConfigurationManager() != null) {
            server.getConfigurationManager()
                .sendPacketToAllPlayersInDimension(
                    new S03PacketTimeUpdate(
                        world.getTotalWorldTime(),
                        world.getWorldTime(),
                        world.getGameRules()
                            .getGameRuleBooleanValue("doDaylightCycle")),
                    world.provider.dimensionId);
        }
        if (skipLeft <= 0) {
            status = ST_IDLE;
            heldTicks = 0;
            changed();
        }
    }

    NetworkView network(World world) {
        if (world == null || !world.blockExists(xCoord, yCoord, zCoord)) {
            return null;
        }
        return NetworkCache.view(world, xCoord, yCoord, zCoord);
    }

    long countStock(World world) {
        if (ForgeMaterials.CHRONON == null) {
            return 0L;
        }
        NetworkView view = network(world);
        if (view == null || view.storages()
            .isEmpty()) {
            return 0L;
        }
        return view.count(ItemKey.of(new ItemStack(ForgeMaterials.CHRONON, 1)));
    }

    private boolean pay(WorldServer world, NetworkView view, int cost) {
        if (cost <= 0) {
            return true;
        }
        if (ForgeMaterials.CHRONON == null || view == null) {
            return false;
        }
        ItemKey key = ItemKey.of(new ItemStack(ForgeMaterials.CHRONON, 1));
        ItemStack check = view.extract(key, cost, true);
        if (check == null || check.stackSize < cost) {
            return false;
        }
        ItemStack taken = view.extract(key, cost, false);
        if (taken == null || taken.stackSize < cost) {
            if (taken != null && taken.stackSize > 0) {
                ItemStack rest = view.insert(taken.copy(), false);
                if (rest != null && rest.stackSize > 0) {
                    EntityItem item = new EntityItem(world, xCoord + 0.5D, yCoord + 0.8D, zCoord + 0.5D, rest.copy());
                    world.spawnEntityInWorld(item);
                }
            }
            return false;
        }
        chrononUsed += taken.stackSize;
        stock = Math.max(0L, stock - taken.stackSize);
        changed();
        return true;
    }

    private void changed() {
        markDirty();
        if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    @Override
    public net.minecraft.util.AxisAlignedBB getRenderBoundingBox() {
        return net.minecraft.util.AxisAlignedBB
            .getBoundingBox(xCoord - 0.5D, yCoord, zCoord - 0.5D, xCoord + 1.5D, yCoord + 1.5D, zCoord + 1.5D);
    }

    @Override
    public NBTTagCompound captureSettings() {
        if (timeMode == 0 && weatherMode == 0 && hour == 12) {
            return new NBTTagCompound();
        }
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("time", timeMode);
        tag.setInteger("weather", weatherMode);
        tag.setInteger("hour", hour);
        return tag;
    }

    @Override
    public void applySettings(NBTTagCompound settings) {
        timeMode = 0;
        weatherMode = 0;
        hour = 12;
        if (settings != null) {
            if (settings.hasKey("time")) {
                timeMode = Math.max(0, Math.min(3, settings.getInteger("time")));
            }
            if (settings.hasKey("weather")) {
                weatherMode = Math.max(0, Math.min(3, settings.getInteger("weather")));
            }
            if (settings.hasKey("hour")) {
                hour = Math.floorMod(settings.getInteger("hour"), 24);
            }
        }
        heldTicks = 0;
        markDirty();
        if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("time", timeMode);
        tag.setInteger("weather", weatherMode);
        tag.setInteger("hour", hour);
        tag.setInteger("status", status);
        tag.setInteger("skipLeft", skipLeft);
        tag.setLong("skipFrom", skipFrom);
        tag.setLong("skipTo", skipTo);
        tag.setInteger("held", heldTicks);
        tag.setLong("stock", stock);
        tag.setLong("skips", skips);
        tag.setLong("weatherChanges", weatherChanges);
        tag.setLong("chrononUsed", chrononUsed);
        if (ownerId != null) {
            tag.setString("owner", ownerId.toString());
        }
        tag.setString("ownerName", ownerName == null ? "" : ownerName);
        tag.setLong("otherPos", otherPos);
        tag.setString("otherOwner", otherOwner == null ? "" : otherOwner);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        timeMode = Math.max(0, Math.min(3, tag.getInteger("time")));
        weatherMode = Math.max(0, Math.min(3, tag.getInteger("weather")));
        hour = tag.hasKey("hour") ? Math.floorMod(tag.getInteger("hour"), 24) : 12;
        status = tag.getInteger("status");
        skipLeft = Math.max(0, Math.min(60, tag.getInteger("skipLeft")));
        skipTotal = Math.max(1, SKIP_TICKS);
        skipFrom = tag.getLong("skipFrom");
        skipTo = tag.getLong("skipTo");
        heldTicks = tag.getInteger("held");
        stock = tag.hasKey("stock") ? tag.getLong("stock") : -1L;
        skips = tag.getLong("skips");
        weatherChanges = tag.getLong("weatherChanges");
        chrononUsed = tag.getLong("chrononUsed");
        ownerId = parseUuid(tag.getString("owner"));
        ownerName = tag.getString("ownerName");
        otherPos = tag.getLong("otherPos");
        otherOwner = tag.getString("otherOwner");
    }

    private static UUID parseUuid(String text) {
        try {
            return text == null || text.isEmpty() ? null : UUID.fromString(text);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeToNBT(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        if (packet != null && packet.func_148857_g() != null) {
            readFromNBT(packet.func_148857_g());
        }
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
