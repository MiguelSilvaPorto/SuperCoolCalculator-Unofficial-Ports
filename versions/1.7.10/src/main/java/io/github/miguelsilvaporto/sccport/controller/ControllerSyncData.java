/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Per-viewer controller window state: network rules, standing orders, compress mode, timeout,
 * recipe types and the live map snapshot. Sent only to players who have the controller window open.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.controller;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.processing.NetworkMachines;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Immutable controller window snapshot carried by the per-viewer sync packet. */
public final class ControllerSyncData {

    public static final int MAX_MAP_SITES = 512;
    public static final int MAX_PAYLOAD_BYTES = 1_048_576;

    public static final class MapSite {

        private final int x;
        private final int y;
        private final int z;
        private final String kind;
        private final String name;

        public MapSite(int x, int y, int z, String kind, String name) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.kind = kind == null ? "machine" : kind;
            this.name = name == null ? "" : name;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        public int z() {
            return z;
        }

        public String kind() {
            return kind;
        }

        public String name() {
            return name;
        }
    }

    private final String rulesText;
    private final String ordersText;
    private final int compressMode;
    private final int orderTimeout;
    private final List<String> recipeTypes;
    private final List<MapSite> mapSites;
    private final int asleepCount;
    private final boolean truncated;

    public ControllerSyncData(String rulesText, String ordersText, int compressMode, int orderTimeout,
        List<String> recipeTypes, List<MapSite> mapSites, int asleepCount, boolean truncated) {
        this.rulesText = rulesText == null ? "" : rulesText;
        this.ordersText = ordersText == null ? "" : ordersText;
        this.compressMode = Math.max(0, Math.min(3, compressMode));
        this.orderTimeout = Math.max(-1, Math.min(604800, orderTimeout));
        this.recipeTypes = recipeTypes == null ? Collections.<String>emptyList()
            : Collections.unmodifiableList(new ArrayList<String>(recipeTypes));
        this.mapSites = mapSites == null ? Collections.<MapSite>emptyList()
            : Collections.unmodifiableList(new ArrayList<MapSite>(mapSites));
        this.asleepCount = Math.max(0, asleepCount);
        this.truncated = truncated;
    }

    public String getRulesText() {
        return rulesText;
    }

    public String getOrdersText() {
        return ordersText;
    }

    public int getCompressMode() {
        return compressMode;
    }

    public int getOrderTimeout() {
        return orderTimeout;
    }

    public List<String> getRecipeTypes() {
        return recipeTypes;
    }

    public List<MapSite> getMapSites() {
        return mapSites;
    }

    public int getAsleepCount() {
        return asleepCount;
    }

    public boolean isTruncated() {
        return truncated;
    }

    public boolean sameState(ControllerSyncData other) {
        if (other == null) {
            return false;
        }
        return compressMode == other.compressMode && orderTimeout == other.orderTimeout
            && asleepCount == other.asleepCount
            && truncated == other.truncated
            && rulesText.equals(other.rulesText)
            && ordersText.equals(other.ordersText)
            && recipeTypes.equals(other.recipeTypes)
            && mapSitesEqual(mapSites, other.mapSites);
    }

    private static boolean mapSitesEqual(List<MapSite> first, List<MapSite> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (int i = 0; i < first.size(); i++) {
            MapSite a = first.get(i);
            MapSite b = second.get(i);
            if (a.x != b.x || a.y != b.y || a.z != b.z || !a.kind.equals(b.kind) || !a.name.equals(b.name)) {
                return false;
            }
        }
        return true;
    }

    /** Builds the part of the snapshot that only changes with the network topology. */
    public static final class NetworkViewBase {

        public final List<String> recipeTypes;
        public final List<MapSite> mapSites;
        public final int asleepCount;
        public final boolean truncated;

        NetworkViewBase(List<String> recipeTypes, List<MapSite> mapSites, int asleepCount, boolean truncated) {
            this.recipeTypes = recipeTypes;
            this.mapSites = mapSites;
            this.asleepCount = asleepCount;
            this.truncated = truncated;
        }
    }

    public static NetworkViewBase captureNetwork(World world, NetworkView view) {
        Set<String> types = new LinkedHashSet<String>();
        types.add("minecraft:crafting");
        try {
            NetworkMachines.Info machines = NetworkMachines.scan(world, view);
            types.addAll(machines.machineTypes());
        } catch (Throwable ignored) {
            // optional machines
        }
        List<MapSite> sites = new ArrayList<MapSite>();
        boolean truncated = view.truncated();
        if (world != null && view != null) {
            for (NetworkView.Site site : view.sites()) {
                if (sites.size() >= MAX_MAP_SITES) {
                    truncated = true;
                    break;
                }
                if (!world.blockExists(site.x(), site.y(), site.z())) {
                    continue;
                }
                Block block;
                try {
                    block = world.getBlock(site.x(), site.y(), site.z());
                } catch (Throwable ignored) {
                    block = null;
                }
                if (block == null) {
                    continue;
                }
                String id = "";
                String name = "?";
                try {
                    Object reg = Block.blockRegistry.getNameForObject(block);
                    id = reg == null ? "" : String.valueOf(reg);
                } catch (Throwable ignored) {
                    // fall through
                }
                try {
                    String localized = block.getLocalizedName();
                    if (localized != null && !localized.isEmpty()) {
                        name = localized;
                    }
                } catch (Throwable ignored) {
                    // fall through
                }
                sites.add(new MapSite(site.x(), site.y(), site.z(), kindOf(id), name));
            }
        }
        int asleep = view == null ? 0 : view.asleep()
            .size();
        return new NetworkViewBase(
            new ArrayList<String>(types),
            sites,
            asleep,
            truncated || view != null && view.truncated());
    }

    private static String kindOf(String blockId) {
        String id = blockId == null ? "" : blockId.toLowerCase(java.util.Locale.ROOT);
        if (id.contains("cable_bus")) {
            return "bus";
        }
        if (id.contains("cable")) {
            return "cable";
        }
        if (id.contains("storage_connector")) {
            return "storage";
        }
        if (id.contains("terminal")) {
            return "terminal";
        }
        if (id.contains("controller")) {
            return "controller";
        }
        if (id.contains("wireless") || id.contains("antenna")) {
            return "wireless";
        }
        if (id.contains("harvester") || id.contains("quarry") || id.contains("star_forge")
            || id.contains("star_anvil") || id.contains("focus_pylon") || id.contains("distributor")) {
            return "star";
        }
        if (id.contains("requester") || id.contains("interface") || id.contains("transfer")
            || id.contains("processing") || id.contains("crafter") || id.contains("calculator")) {
            return "machine";
        }
        return "machine";
    }

    public static ControllerSyncData capture(World world, NetworkView view, TileEntityCalculatorController lead,
        TileEntityCalculatorController viewer, NetworkViewBase base) {
        String rules = lead == null ? "" : lead.recipeRules()
            .encode();
        String orders = lead == null ? "" : lead.standingOrders()
            .encode();
        int compress = lead == null ? 0 : lead.compressMode();
        int timeout = lead == null ? 0 : lead.orderTimeoutSeconds();
        NetworkViewBase safeBase = base;
        if (safeBase == null) {
            safeBase = captureNetwork(world, view);
        }
        return new ControllerSyncData(
            rules,
            orders,
            compress,
            timeout,
            safeBase.recipeTypes,
            safeBase.mapSites,
            safeBase.asleepCount,
            safeBase.truncated);
    }

    public byte[] toBytes() {
        try {
            NBTTagCompound root = new NBTTagCompound();
            root.setString("rules", rulesText);
            root.setString("orders", ordersText);
            root.setInteger("compress", compressMode);
            root.setInteger("timeout", orderTimeout);
            NBTTagList types = new NBTTagList();
            for (String type : recipeTypes) {
                types.appendTag(new NBTTagString(type));
            }
            root.setTag("recipeTypes", types);
            NBTTagList sites = new NBTTagList();
            for (MapSite site : mapSites) {
                NBTTagCompound tag = new NBTTagCompound();
                tag.setInteger("x", site.x);
                tag.setInteger("y", site.y);
                tag.setInteger("z", site.z);
                tag.setString("kind", site.kind);
                tag.setString("name", site.name);
                sites.appendTag(tag);
            }
            root.setTag("map", sites);
            root.setInteger("asleep", asleepCount);
            root.setBoolean("truncated", truncated);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            CompressedStreamTools.write(root, new DataOutputStream(bytes));
            return bytes.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Could not encode controller sync data", e);
        }
    }

    public static ControllerSyncData fromBytes(byte[] raw) {
        if (raw == null || raw.length == 0 || raw.length > MAX_PAYLOAD_BYTES) {
            return null;
        }
        try {
            NBTTagCompound root = CompressedStreamTools
                .read(new DataInputStream(new ByteArrayInputStream(raw)));
            if (root == null) {
                return null;
            }
            String rules = root.getString("rules");
            String orders = root.getString("orders");
            if (rules.length() > 5_000_000 || orders.length() > 100_000) {
                return null;
            }
            List<String> types = new ArrayList<String>();
            NBTTagList typeList = root.getTagList("recipeTypes", 8);
            for (int i = 0; i < typeList.tagCount() && i < 256; i++) {
                String value = typeList.getStringTagAt(i);
                if (value != null && !value.isEmpty() && value.length() <= 512) {
                    types.add(value);
                }
            }
            List<MapSite> sites = new ArrayList<MapSite>();
            NBTTagList siteList = root.getTagList("map", 10);
            for (int i = 0; i < siteList.tagCount() && i < MAX_MAP_SITES; i++) {
                NBTTagCompound tag = siteList.getCompoundTagAt(i);
                String kind = tag.getString("kind");
                String name = tag.getString("name");
                if (kind.length() > 32) {
                    kind = kind.substring(0, 32);
                }
                if (name.length() > 256) {
                    name = name.substring(0, 256);
                }
                sites.add(
                    new MapSite(
                        tag.getInteger("x"),
                        tag.getInteger("y"),
                        tag.getInteger("z"),
                        kind,
                        name));
            }
            return new ControllerSyncData(
                rules,
                orders,
                root.getInteger("compress"),
                root.getInteger("timeout"),
                types,
                sites,
                root.getInteger("asleep"),
                root.getBoolean("truncated"));
        } catch (Exception e) {
            return null;
        }
    }
}
