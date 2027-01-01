/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Star Logbook milestones adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/StarLog.java, network/StarLogbookItem.java and client/screen/StarLogScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.gear.StellarGear;

/** Per-player milestones with the day they were reached and their sync. */
public final class StarLog {

    public enum Kind {
        ADV,
        ITEM,
        GEAR,
        FLIGHT,
        EVENT
    }

    public static final class Milestone {

        private final String id;
        private final String icon;
        private final String legacyIcon;
        private final Kind kind;
        private final String arg;

        Milestone(String id, String icon, String legacyIcon, Kind kind, String arg) {
            this.id = id;
            this.icon = icon;
            this.legacyIcon = legacyIcon;
            this.kind = kind;
            this.arg = arg;
        }

        public String id() {
            return id;
        }

        public String icon() {
            return icon;
        }

        public Kind kind() {
            return kind;
        }

        public String arg() {
            return arg;
        }

        public ItemStack iconStack() {
            Item item = resolve(icon);
            if (item == null && legacyIcon != null) {
                item = resolve(legacyIcon);
            }
            if (item == null) {
                item = Item.getItemFromBlock(net.minecraft.init.Blocks.brick_block);
            }
            return item == null ? new ItemStack(net.minecraft.init.Items.book, 1) : new ItemStack(item, 1, 0);
        }

        private static Item resolve(String name) {
            if (name == null || name.isEmpty() || Item.itemRegistry == null) {
                return null;
            }
            try {
                Object value = Item.itemRegistry.getObject(name);
                if (value instanceof Item) {
                    return (Item) value;
                }
            } catch (Throwable ignored) {
                // Fall through to alternate names.
            }
            return null;
        }
    }

    /** Resolves an icon registry name for callers outside this package (stats tab, toast). */
    public static ItemStack iconStack(String name) {
        Item item = Milestone.resolve(name);
        if (item == null) {
            item = Item.getItemFromBlock(net.minecraft.init.Blocks.brick_block);
        }
        return item == null ? new ItemStack(net.minecraft.init.Items.book, 1) : new ItemStack(item, 1, 0);
    }

    public static final List<Milestone> ALL = Collections.unmodifiableList(
        Arrays.asList(
            new Milestone("network", "scc_unofficial:storage_terminal", null, Kind.ADV, "terminal"),
            new Milestone(
                "order",
                "scc_crafters:calculation_crafter",
                "scc_unofficial:calculation_crafter",
                Kind.ADV,
                "autocraft"),
            new Milestone("chain", "scc_unofficial:processing_calculator", null, Kind.ADV, "multistep"),
            new Milestone("wireless", "scc_terminals:wireless_terminal", null, Kind.ADV, "wireless"),
            new Milestone("bridge", "scc_terminals:wireless_transmitter", null, Kind.ADV, "bridge"),
            new Milestone("upgrade", "scc_unofficial:item_storage_red_dwarf", null, Kind.ADV, "upgrade"),
            new Milestone("lens", "scc_unofficial:lens_basic", null, Kind.ITEM, "scc_unofficial:lens_basic"),
            new Milestone("sky", "scc_unofficial:sky_harvester", null, Kind.ADV, "sky_harvester"),
            new Milestone(
                "matter_red_dwarf",
                "scc_unofficial:red_dwarf_ember",
                null,
                Kind.ITEM,
                "scc_unofficial:red_dwarf_ember"),
            new Milestone("matter_yellow_star", "scc_unofficial:sun_core", null, Kind.ITEM, "scc_unofficial:sun_core"),
            new Milestone(
                "matter_blue_giant",
                "scc_unofficial:blue_plasma",
                null,
                Kind.ITEM,
                "scc_unofficial:blue_plasma"),
            new Milestone(
                "matter_neutron_star",
                "scc_unofficial:neutronium",
                null,
                Kind.ITEM,
                "scc_unofficial:neutronium"),
            new Milestone(
                "matter_singularity",
                "scc_unofficial:dark_matter",
                null,
                Kind.ITEM,
                "scc_unofficial:dark_matter"),
            new Milestone("meteor", "scc_cosmos:meteorite", null, Kind.EVENT, ""),
            new Milestone("meteor_shower", "scc_unofficial:star_shard", null, Kind.EVENT, ""),
            new Milestone("sky_sensor", "scc_cosmos:sky_sensor", null, Kind.ITEM, "scc_cosmos:sky_sensor"),
            new Milestone("forge", "scc_unofficial:star_forge", null, Kind.ADV, "star_forge"),
            new Milestone("quarry", "scc_unofficial:star_quarry", null, Kind.EVENT, ""),
            new Milestone("cradle", "scc_unofficial:stellar_cradle", null, Kind.ADV, "cradle"),
            new Milestone("supernova", "scc_unofficial:blue_giant_seed", null, Kind.ADV, "supernova"),
            new Milestone("pulsar", "scc_unofficial:pulsar_prism", null, Kind.ADV, "pulsar"),
            new Milestone("singularity", "scc_unofficial:star_core_singularity", null, Kind.ADV, "singularity"),
            new Milestone("chronon", "scc_unofficial:chronon", null, Kind.ITEM, "scc_unofficial:chronon"),
            new Milestone("wormhole", "scc_unofficial:wormhole_gate", null, Kind.ADV, "wormhole"),
            new Milestone("gear", "scc_unofficial:stellar_drill", null, Kind.GEAR, "0"),
            new Milestone("gear_red_dwarf", "scc_unofficial:star_core_red_dwarf", null, Kind.GEAR, "1"),
            new Milestone("gear_yellow_star", "scc_unofficial:star_core_yellow_star", null, Kind.GEAR, "2"),
            new Milestone("gear_blue_giant", "scc_unofficial:star_core_blue_giant", null, Kind.GEAR, "3"),
            new Milestone("gear_neutron_star", "scc_unofficial:star_core_neutron_star", null, Kind.GEAR, "4"),
            new Milestone("gear_singularity", "scc_unofficial:star_core_singularity", null, Kind.GEAR, "5"),
            new Milestone("little_star", "scc_gravity:little_star", null, Kind.ITEM, "scc_gravity:little_star"),
            new Milestone("pocket", "scc_tools:stellar_pocket", null, Kind.ITEM, "scc_tools:stellar_pocket"),
            new Milestone("exo_flight", "scc_unofficial:stellar_exo_chestplate", null, Kind.FLIGHT, "")));

    private StarLog() {}

    public static Milestone find(String id) {
        if (id == null) {
            return null;
        }
        for (Milestone milestone : ALL) {
            if (milestone.id.equals(id)) {
                return milestone;
            }
        }
        return null;
    }

    public static void award(EntityPlayer player, String id) {
        if (!(player instanceof EntityPlayerMP) || find(id) == null) {
            return;
        }
        try {
            record((EntityPlayerMP) player, id, today(player.worldObj));
        } catch (Throwable error) {
            io.github.miguelsilvaporto.sccport.SccPort.LOG
                .warn("Starlog could not record {}: {}", id, error.toString());
        }
    }

    public static void awardNear(World world, int x, int y, int z, double radius, String id) {
        if (world == null || world.isRemote || radius < 0.0D) {
            return;
        }
        double radiusSq = radius * radius;
        for (Object object : world.playerEntities) {
            if (!(object instanceof EntityPlayer)) {
                continue;
            }
            EntityPlayer player = (EntityPlayer) object;
            double dx = player.posX - (x + 0.5D);
            double dy = player.posY - (y + 0.5D);
            double dz = player.posZ - (z + 0.5D);
            if (dx * dx + dy * dy + dz * dz <= radiusSq) {
                award(player, id);
            }
        }
    }

    public static int today(World world) {
        long dayTime = world == null ? 0L : world.getWorldTime();
        long day = Math.max(0L, dayTime) / 24000L + 1L;
        return (int) Math.min(Integer.MAX_VALUE, day);
    }

    public static boolean record(EntityPlayerMP player, String id, int day) {
        StarLogStore store = StarLogStore.get(player == null ? null : player.worldObj);
        if (store == null || player == null || find(id) == null) {
            return false;
        }
        boolean added = store.record(player.getUniqueID(), id, day);
        if (added) {
            io.github.miguelsilvaporto.sccport.SccPort.LOG
                .info("Starlog: {} reached {} on day {}", player.getCommandSenderName(), id, Integer.valueOf(day));
            sync(player, id);
        }
        return added;
    }

    public static Map<String, Integer> log(EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP)) {
            return Collections.emptyMap();
        }
        StarLogStore store = StarLogStore.get(player.worldObj);
        return store == null ? Collections.<String, Integer>emptyMap() : store.log(player.getUniqueID());
    }

    public static boolean has(EntityPlayer player, String id) {
        return log(player).containsKey(id);
    }

    public static void sync(EntityPlayerMP player, String fresh) {
        if (player == null) {
            return;
        }
        StarLogStore store = StarLogStore.get(player.worldObj);
        String text = store == null ? null : store.logText(player.getUniqueID());
        CosmosNetwork.sendStarLog(player, text, fresh == null ? "" : fresh);
    }

    public static void onLogin(EntityPlayerMP player) {
        if (player == null) {
            return;
        }
        try {
            scan(player);
        } catch (Throwable error) {
            io.github.miguelsilvaporto.sccport.SccPort.LOG.warn("Starlog scan failed: {}", error.toString());
        }
        sync(player, "");
    }

    /** Inventory-based milestones (ITEM, GEAR, FLIGHT); called on login and every 40 ticks. */
    public static void scan(EntityPlayerMP player) {
        if (player == null || player.inventory == null) {
            return;
        }
        StarLogStore store = StarLogStore.get(player.worldObj);
        if (store == null) {
            return;
        }
        Set<String> items = new HashSet<String>();
        int bestTier = -1;
        for (int i = 0; i < player.inventory.mainInventory.length; i++) {
            ItemStack stack = player.inventory.mainInventory[i];
            if (stack == null || stack.getItem() == null) {
                continue;
            }
            String name = itemName(stack.getItem());
            if (name != null) {
                items.add(name);
            }
            if (StellarGear.isGear(stack)) {
                bestTier = Math.max(bestTier, StellarGear.tier(stack));
            }
        }
        for (int i = 0; i < player.inventory.armorInventory.length; i++) {
            ItemStack stack = player.inventory.armorInventory[i];
            if (stack == null || stack.getItem() == null) {
                continue;
            }
            String name = itemName(stack.getItem());
            if (name != null) {
                items.add(name);
            }
            if (StellarGear.isGear(stack)) {
                bestTier = Math.max(bestTier, StellarGear.tier(stack));
            }
        }
        int today = today(player.worldObj);
        if (items.contains("scc_terminals:wireless_terminal")) {
            record(player, "wireless", today);
        }
        if (items.contains("scc_terminals:wireless_transmitter") || items.contains("scc_terminals:wireless_receiver")) {
            record(player, "bridge", today);
        }
        if (items.contains("scc_unofficial:blue_giant_seed")) {
            record(player, "supernova", today);
        }
        if (items.contains("scc_unofficial:pulsar_prism")) {
            record(player, "pulsar", today);
        }
        if (items.contains("scc_unofficial:star_core_singularity")) {
            record(player, "singularity", today);
        }
        scanNearby(player, today);
        for (Milestone milestone : ALL) {
            if (store.hasMilestone(player.getUniqueID(), milestone.id)) {
                continue;
            }
            if (milestone.kind == Kind.ITEM) {
                if (items.contains(milestone.arg)) {
                    record(player, milestone.id, today);
                }
            } else if (milestone.kind == Kind.GEAR) {
                int need;
                try {
                    need = Integer.parseInt(milestone.arg);
                } catch (NumberFormatException ignored) {
                    need = 0;
                }
                if (bestTier >= need) {
                    record(player, milestone.id, today);
                }
            } else if (milestone.kind == Kind.FLIGHT && fullSingularitySet(player)) {
                record(player, milestone.id, today);
            }
        }
    }

    /** Direct hooks for milestones that have no in-game event in the port. */
    private static void scanNearby(EntityPlayerMP player, int today) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        try {
            int baseX = ((int) Math.floor(player.posX)) >> 4;
            int baseZ = ((int) Math.floor(player.posZ)) >> 4;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int cx = baseX + dx;
                    int cz = baseZ + dz;
                    if (!player.worldObj.getChunkProvider()
                        .chunkExists(cx, cz)) {
                        continue;
                    }
                    net.minecraft.world.chunk.Chunk chunk = player.worldObj.getChunkFromChunkCoords(cx, cz);
                    if (chunk == null) {
                        continue;
                    }
                    for (Object object : chunk.chunkTileEntityMap.values()) {
                        if (!(object instanceof net.minecraft.tileentity.TileEntity)) {
                            continue;
                        }
                        net.minecraft.tileentity.TileEntity tile = (net.minecraft.tileentity.TileEntity) object;
                        if (Math.abs(tile.xCoord + 0.5D - player.posX) > 16.0D
                            || Math.abs(tile.zCoord + 0.5D - player.posZ) > 16.0D
                            || Math.abs(tile.yCoord - player.posY) > 16.0D) {
                            continue;
                        }
                        if (tile instanceof io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController) {
                            record(player, "network", today);
                        } else if (tile instanceof io.github.miguelsilvaporto.sccport.sky.TileEntitySkyHarvester) {
                            record(player, "sky", today);
                        } else if (tile instanceof io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge) {
                            record(player, "forge", today);
                        } else if (tile instanceof io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry) {
                            record(player, "quarry", today);
                        } else
                            if (tile instanceof io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator) {
                                record(player, "chain", today);
                            }
                    }
                }
            }
        } catch (Throwable ignored) {
            // A broken nearby tile must never break the logbook scan.
        }
    }

    private static boolean fullSingularitySet(EntityPlayerMP player) {
        if (player == null || player.inventory == null) {
            return false;
        }
        int pieces = 0;
        for (int i = 0; i < player.inventory.armorInventory.length; i++) {
            ItemStack stack = player.inventory.armorInventory[i];
            if (stack != null && StellarGear.isGear(stack) && StellarGear.tier(stack) >= StellarGear.MAX_TIER) {
                pieces++;
            }
        }
        return pieces >= 4;
    }

    public static String itemName(Item item) {
        if (item == null) {
            return null;
        }
        try {
            Object name = Item.itemRegistry.getNameForObject(item);
            return name == null ? null : String.valueOf(name);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Called by the server tick for one player (offset by id so not all scan on the same tick). */
    public static void tickPlayer(EntityPlayerMP player) {
        if (player == null) {
            return;
        }
        if ((player.ticksExisted + (player.getEntityId() & 31)) % 40 == 0) {
            scan(player);
        }
    }

    /** Advancements of the original map to these ids on the port (kept for future callers). */
    public static String milestoneForAdvancement(String path) {
        for (Milestone milestone : ALL) {
            if (milestone.kind == Kind.ADV && milestone.arg.equals(path)) {
                return milestone.id;
            }
        }
        return null;
    }

    /** List of ids reached by a UUID in a store (test helper). */
    public static List<String> reached(UUID player, StarLogStore store) {
        List<String> ids = new ArrayList<String>();
        if (store != null) {
            ids.addAll(
                store.log(player)
                    .keySet());
        }
        return ids;
    }
}
