/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/MachineTier.java and star/LensUpgrade.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tier;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.miguelsilvaporto.sccport.ModNetwork;
import io.github.miguelsilvaporto.sccport.achievement.SccAchievements;
import io.github.miguelsilvaporto.sccport.controller.ControllerRules;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.order.NetworkFluidStore;
import io.github.miguelsilvaporto.sccport.order.NetworkPlanner;
import io.github.miguelsilvaporto.sccport.order.OrderQueue;
import io.github.miguelsilvaporto.sccport.order.OrderServer;
import io.github.miguelsilvaporto.sccport.order.OrderWorker;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.sky.LensItem;
import io.github.miguelsilvaporto.sccport.sky.Sky;
import io.github.miguelsilvaporto.sccport.sky.SkyHarvesterCore;
import io.github.miguelsilvaporto.sccport.sky.TileEntitySkyHarvester;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * The tier tab beside the window of a machine: which tiers it can reach, whether the network has the stones or can
 * make them, and the upgrade itself. Ordered stones are used by the block on its own as soon as they arrive.
 */
public final class MachineTiers {

    public enum State {
        READY,
        CRAFT,
        MISSING,
        ORDERED,
        UNKNOWN
    }

    private static final long WAIT_MILLIS = 1800000L;
    private static final long ANSWER_MILLIS = 2000L;
    /** After this long an answer says nothing any more: the storage may hold other things by now. */
    private static final long FORGET_MILLIS = 8000L;

    /** A block, or the lens inside a Sky Harvester, and what it can become. */
    static final class Subject {

        final World world;
        final int x;
        final int y;
        final int z;
        final SccTier now;
        final List<SccTier> targets;
        final int multiplier;
        final TileEntitySkyHarvester lens;

        private Subject(World world, int x, int y, int z, SccTier now, List<SccTier> targets, int multiplier,
            TileEntitySkyHarvester lens) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.now = now;
            this.targets = targets;
            this.multiplier = multiplier;
            this.lens = lens;
        }

        static Subject at(World world, int x, int y, int z) {
            if (world == null || !world.blockExists(x, y, z)) {
                return null;
            }
            List<SccTier> targets = new ArrayList<SccTier>();
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntitySkyHarvester) {
                ItemStack lens = ((TileEntitySkyHarvester) tile).getStackInSlot(SkyHarvesterCore.SLOT_LENS);
                if (lens == null || !(lens.getItem() instanceof LensItem)) {
                    return null;
                }
                SccTier now = ((LensItem) lens.getItem()).tier();
                for (SccTier tier : SccTier.values()) {
                    if (tier.ordinal() > now.ordinal()) {
                        targets.add(tier);
                    }
                }
                return new Subject(world, x, y, z, now, targets, 1, (TileEntitySkyHarvester) tile);
            }
            Block block = world.getBlock(x, y, z);
            if (!(block instanceof Upgradable) || ((Upgradable) block).tier() == null) {
                return null;
            }
            Upgradable upgradable = (Upgradable) block;
            boolean family = false;
            for (SccTier tier : SccTier.values()) {
                if (upgradable.upgradedBlock(tier) != null) {
                    family = true;
                    if (tier.ordinal() > upgradable.tier()
                        .ordinal()) {
                        targets.add(tier);
                    }
                }
            }
            return family
                ? new Subject(world, x, y, z, upgradable.tier(), targets, Math.max(1, upgradable.upgradeCost()), null)
                : null;
        }

        Map<ItemKey, Integer> needs(SccTier to) {
            Map<ItemKey, Integer> needs = new LinkedHashMap<ItemKey, Integer>();
            if (lens != null) {
                needs.put(ItemKey.of(new ItemStack(Sky.LENSES[to.ordinal()])), Integer.valueOf(1));
                return needs;
            }
            for (Map.Entry<Item, Integer> stone : TierUpgrades.stones(now, to, multiplier)
                .entrySet()) {
                needs.put(ItemKey.of(new ItemStack(stone.getKey())), stone.getValue());
            }
            return needs;
        }

        NetworkView network() {
            return NetworkCache.view(world, x, y, z);
        }

        Spot spot() {
            return new Spot(world.provider.dimensionId, x, y, z);
        }
    }

    static final class Spot {

        final int dimension;
        final int x;
        final int y;
        final int z;

        Spot(int dimension, int x, int y, int z) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Spot && ((Spot) other).dimension == dimension
                && ((Spot) other).x == x
                && ((Spot) other).y == y
                && ((Spot) other).z == z;
        }

        @Override
        public int hashCode() {
            return ((x * 31 + y) * 31 + z) * 31 + dimension;
        }
    }

    private static final class Waiting {

        SccTier to;
        ItemStack oldLens;
        long since;
        UUID player;
    }

    static final class Answer {

        private Boolean possible;
        private long time;
        private boolean asked;

        /** True when the planner has to look again. */
        boolean due(long now) {
            return !asked && now - time > ANSWER_MILLIS;
        }

        /** What the window may show; null while nothing recent is known. */
        Boolean shown(long now) {
            return now - time > FORGET_MILLIS ? null : possible;
        }

        void ask() {
            asked = true;
        }

        void answer(Boolean can, long now) {
            asked = false;
            possible = can;
            time = now;
        }
    }

    private static final Map<Spot, Waiting> WAITING = new LinkedHashMap<Spot, Waiting>();
    /** Whether the network can make the missing stones: asked on the planning thread, kept for some seconds. */
    private static final Map<String, Answer> ANSWERS = new HashMap<String, Answer>();

    private MachineTiers() {}

    public static void clear() {
        WAITING.clear();
        ANSWERS.clear();
    }

    static State state(Map<ItemKey, Integer> needs, Map<ItemKey, Long> have, boolean ordered,
        Map<ItemKey, Boolean> craftable) {
        if (needs.isEmpty()) {
            return State.MISSING;
        }
        boolean ready = true;
        boolean unknown = false;
        boolean craft = true;
        for (Map.Entry<ItemKey, Integer> need : needs.entrySet()) {
            Long there = have.get(need.getKey());
            if (there != null && there >= need.getValue()) {
                continue;
            }
            ready = false;
            Boolean possible = craftable.get(need.getKey());
            unknown |= possible == null;
            craft &= Boolean.TRUE.equals(possible);
        }
        return ready ? State.READY
            : ordered ? State.ORDERED : craft ? State.CRAFT : unknown ? State.UNKNOWN : State.MISSING;
    }

    // ------------------------------------------------------------------ which block a window belongs to

    static int[] placeOf(Container container) {
        if (container == null) {
            return null;
        }
        try {
            for (Class<?> type = container.getClass(); type != null
                && type != Container.class; type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    if (!field.getType()
                        .isPrimitive()) {
                        field.setAccessible(true);
                        Object value = field.get(container);
                        if (value instanceof TileEntity) {
                            TileEntity tile = (TileEntity) value;
                            return new int[] { tile.xCoord, tile.yCoord, tile.zCoord };
                        }
                    }
                }
            }
            Integer x = number(container, "x");
            Integer y = number(container, "y");
            Integer z = number(container, "z");
            return x == null || y == null || z == null ? null : new int[] { x, y, z };
        } catch (Throwable unusual) {
            return null;
        }
    }

    private static Integer number(Container container, String axis) throws IllegalAccessException {
        for (String name : new String[] { axis, "get" + axis.toUpperCase(java.util.Locale.ROOT), axis + "Coord" }) {
            try {
                Method method = container.getClass()
                    .getMethod(name);
                if (method.getReturnType() == int.class) {
                    return (Integer) method.invoke(container);
                }
            } catch (ReflectiveOperationException next) {
                // the next name
            }
        }
        for (Class<?> type = container.getClass(); type != null
            && type != Container.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getName()
                    .equals(axis) && field.getType() == int.class) {
                    field.setAccessible(true);
                    return field.getInt(container);
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ requests of the window

    static void handle(EntityPlayerMP player, int window, int action, int tier) {
        Container open = player.openContainer;
        if (open == null || open.windowId != window || !open.canInteractWith(player)) {
            return;
        }
        int[] place = placeOf(open);
        Subject subject = place == null ? null : Subject.at(player.worldObj, place[0], place[1], place[2]);
        if (subject == null) {
            return;
        }
        if (action == MachineTierMessage.LOOK || action == MachineTierMessage.INFO) {
            send(player, window, subject, action == MachineTierMessage.INFO);
            return;
        }
        SccTier to = tier >= 0 && tier < SccTier.values().length ? SccTier.values()[tier] : null;
        NetworkView network = subject.network();
        if (to == null || network == null
            || !subject.targets.contains(to)
            || !SccSecurity.check(player, network, SccSecurity.Right.BUILD)) {
            return;
        }
        if (action == MachineTierMessage.RAISE) {
            if (raise(subject, network, to, player)) {
                SccNotices.actionBar(
                    player,
                    subject.lens != null ? "scc.msg.lensup.done" : "scc.msg.upgrade.done",
                    name(subject, to));
                reopen(player, subject);
            } else {
                warn(player, subject.lens != null ? "scc.msg.lensup.nolens" : "scc.msg.machinetier.nostones");
            }
        } else if (action == MachineTierMessage.ORDER && SccSecurity.check(player, network, SccSecurity.Right.ORDER)) {
            order(player, subject, network, to);
        }
    }

    private static void warn(EntityPlayerMP player, String key, Object... args) {
        SccNotices.actionBar(player, EnumChatFormatting.GOLD, key, args);
    }

    private static Object name(Subject subject, SccTier tier) {
        return subject.lens != null ? new ItemStack(Sky.LENSES[tier.ordinal()]).func_151000_E()
            : new ChatComponentTranslation("scc.tier." + tier.id());
    }

    private static void send(final EntityPlayerMP player, final int window, Subject subject, boolean open) {
        List<MachineTierInfo.Row> rows = new ArrayList<MachineTierInfo.Row>();
        NetworkView network = open ? subject.network() : null;
        if (network != null && SccSecurity.may(player, network, SccSecurity.Right.TAKE)) {
            Waiting waiting = WAITING.get(subject.spot());
            long now = System.currentTimeMillis();
            Map<ItemKey, Integer> toPlan = new LinkedHashMap<ItemKey, Integer>();
            for (SccTier to : subject.targets) {
                Map<ItemKey, Integer> needs = subject.needs(to);
                Map<ItemKey, Long> have = new HashMap<ItemKey, Long>();
                Map<ItemKey, Boolean> craftable = new HashMap<ItemKey, Boolean>();
                for (Map.Entry<ItemKey, Integer> need : needs.entrySet()) {
                    long there = network.count(need.getKey());
                    have.put(need.getKey(), there);
                    int missing = (int) Math.max(0L, need.getValue() - there);
                    if (missing > 0) {
                        Answer answer = ANSWERS.get(question(subject, need.getKey(), missing));
                        if (answer == null || answer.due(now)) {
                            toPlan.put(need.getKey(), missing);
                        }
                        craftable.put(need.getKey(), answer == null ? null : answer.shown(now));
                    }
                }
                rows.add(
                    new MachineTierInfo.Row(
                        to,
                        state(needs, have, waiting != null && waiting.to == to, craftable),
                        needs,
                        have));
            }
            askPlanner(subject, network, toPlan, new Runnable() {

                @Override
                public void run() {
                    // The window learns the new state at once and not when it asks the next time.
                    handle(player, window, MachineTierMessage.INFO, 0);
                }
            });
        } else {
            for (SccTier to : subject.targets) {
                Map<ItemKey, Integer> needs = subject.needs(to);
                rows.add(
                    new MachineTierInfo.Row(
                        to,
                        open ? State.MISSING : State.UNKNOWN,
                        needs,
                        Collections.<ItemKey, Long>emptyMap()));
            }
        }
        ModNetwork.sendTiers(player, new MachineTierInfo(window, subject.now, subject.lens != null, rows));
    }

    private static String question(Subject subject, ItemKey stone, int missing) {
        return subject.spot().dimension + ":"
            + subject.x
            + ":"
            + subject.y
            + ":"
            + subject.z
            + ":"
            + subject.now
            + ":"
            + stone
            + ":"
            + missing;
    }

    // ------------------------------------------------------------------ planning

    private interface Planned {

        void done(CraftPlan plan);
    }

    private static boolean plan(Subject subject, NetworkView network, final ItemKey stone, final int amount,
        final Planned then) {
        final NetworkPlanner planner = NetworkPlanner.of(subject.world, network);
        if (planner == null) {
            return false;
        }
        final Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>(network.list());
        stock.remove(stone);
        if (subject.lens != null) {
            ItemKey own = ItemKey.of(new ItemStack(Sky.LENSES[subject.now.ordinal()]));
            Long there = stock.get(own);
            stock.put(own, (there == null ? 0L : there) + 1L);
        }
        final io.github.miguelsilvaporto.sccport.craft.FluidStore fluids = NetworkFluidStore
            .snapshot(new io.github.miguelsilvaporto.sccport.fluid.NetworkFluids(network));
        final RecipeRules rules = ControllerRules.recipeRules(subject.world, network)
            .copy();
        final long epoch = OrderServer.sessionEpoch();
        OrderServer.submitControllerJob(new OrderWorker.Job<CraftPlan>() {

            @Override
            public CraftPlan run() {
                return planner.plan(
                    stone.toStack(1),
                    amount,
                    stock,
                    fluids,
                    Collections.<ItemKey, Long>emptyMap(),
                    RecipeChoices.NONE,
                    rules);
            }
        }, new OrderWorker.Done<CraftPlan>() {

            @Override
            public void done(CraftPlan plan, Throwable error) {
                if (error != null) {
                    SccLog.warning(SccLog.Part.ORDER, "Could not plan an upgrade", error);
                }
                if (epoch == OrderServer.sessionEpoch()) {
                    then.done(plan != null && plan.isPossible() ? plan : null);
                }
            }
        });
        return true;
    }

    private static void askPlanner(Subject subject, NetworkView network, Map<ItemKey, Integer> questions,
        final Runnable answered) {
        if (ANSWERS.size() > 256) {
            ANSWERS.clear();
        }
        final int[] open = { questions.size() };
        for (Map.Entry<ItemKey, Integer> each : questions.entrySet()) {
            final String key = question(subject, each.getKey(), each.getValue());
            Answer old = ANSWERS.get(key);
            final Answer answer = old == null ? new Answer() : old;
            ANSWERS.put(key, answer);
            answer.ask();
            if (!plan(subject, network, each.getKey(), each.getValue(), new Planned() {

                @Override
                public void done(CraftPlan plan) {
                    answer.answer(plan != null, System.currentTimeMillis());
                    if (--open[0] == 0) {
                        answered.run();
                    }
                }
            })) {
                // The recipes are not ready yet: the window asks again by itself.
                answer.answer(null, 0L);
            }
        }
    }

    private static void order(final EntityPlayerMP player, final Subject subject, NetworkView network,
        final SccTier to) {
        Map<ItemKey, Integer> missing = new LinkedHashMap<ItemKey, Integer>();
        for (Map.Entry<ItemKey, Integer> need : subject.needs(to)
            .entrySet()) {
            long left = need.getValue() - network.count(need.getKey());
            if (left > 0L) {
                missing.put(need.getKey(), (int) left);
            }
        }
        if (missing.isEmpty()) {
            waitFor(player, subject, to, null);
            return;
        }
        for (final Map.Entry<ItemKey, Integer> each : missing.entrySet()) {
            final ItemKey stone = each.getKey();
            final int amount = each.getValue();
            boolean asked = plan(subject, network, stone, amount, new Planned() {

                @Override
                public void done(CraftPlan plan) {
                    submit(player, subject, to, stone, amount, plan);
                }
            });
            if (!asked) {
                cannot(player, stone);
            }
        }
    }

    private static void cannot(EntityPlayerMP player, ItemKey stone) {
        warn(
            player,
            "scc.msg.module.cantbuild",
            stone.toStack(1)
                .func_151000_E());
    }

    private static void submit(EntityPlayerMP player, Subject before, SccTier to, ItemKey stone, int amount,
        CraftPlan plan) {
        // Planning took a moment: everything is looked at again.
        Subject subject = Subject.at(before.world, before.x, before.y, before.z);
        NetworkView network = subject == null ? null : subject.network();
        if (network == null || !subject.targets.contains(to)) {
            return;
        }
        if (plan == null || !OrderQueue.available(subject.world)) {
            cannot(player, stone);
            return;
        }
        ItemStack lens = null;
        if (subject.lens != null) {
            lens = subject.lens.getStackInSlot(SkyHarvesterCore.SLOT_LENS)
                .copy();
            ItemStack left = network.insert(lens.copy(), false);
            if (left != null && left.stackSize > 0) {
                warn(player, "scc.msg.lensup.full");
                return;
            }
            subject.lens.setInventorySlotContents(SkyHarvesterCore.SLOT_LENS, null);
        }
        OrderQueue.Request request = new OrderQueue.Request();
        request.x = subject.x;
        request.y = subject.y;
        request.z = subject.z;
        request.networkKey = io.github.miguelsilvaporto.sccport.processing.WorldOrderHost.networkKeyOf(network);
        request.target = stone;
        request.amount = amount;
        request.ownerName = player.getCommandSenderName();
        request.ownerId = player.getUniqueID()
            .toString();
        request.plan = plan;
        request.view = network;
        OrderQueue.Outcome outcome = OrderQueue.submit(subject.world, request, plan);
        if (outcome == OrderQueue.Outcome.STARTED || outcome == OrderQueue.Outcome.QUEUED) {
            waitFor(player, subject, to, lens);
            return;
        }
        if (lens != null) {
            ItemStack back = network.extract(ItemKey.of(lens), 1, false);
            subject.lens.setInventorySlotContents(SkyHarvesterCore.SLOT_LENS, back);
        }
        cannot(player, stone);
    }

    private static void waitFor(EntityPlayerMP player, Subject subject, SccTier to, ItemStack oldLens) {
        Waiting waiting = new Waiting();
        waiting.to = to;
        waiting.oldLens = oldLens;
        waiting.since = System.currentTimeMillis();
        waiting.player = player.getUniqueID();
        WAITING.put(subject.spot(), waiting);
        SccNotices.actionBar(
            player,
            subject.lens != null ? "scc.msg.lensup.ordered" : "scc.msg.machinetier.ordered",
            name(subject, to));
    }

    // ------------------------------------------------------------------ the upgrade

    private static boolean raise(Subject subject, NetworkView network, SccTier to, EntityPlayerMP player) {
        Map<ItemKey, Integer> needs = subject.needs(to);
        if (needs.isEmpty()) {
            return false;
        }
        for (Map.Entry<ItemKey, Integer> need : needs.entrySet()) {
            if (network.count(need.getKey()) < need.getValue()) {
                return false;
            }
        }
        List<ItemStack> taken = new ArrayList<ItemStack>();
        boolean all = true;
        for (Map.Entry<ItemKey, Integer> need : needs.entrySet()) {
            ItemStack got = network.extract(need.getKey(), need.getValue(), false);
            if (got != null) {
                taken.add(got);
            }
            all &= got != null && got.stackSize >= need.getValue();
        }
        boolean done = all && (subject.lens != null ? putLens(subject, network, taken.get(0))
            : TierUpgrades.swap(
                subject.world,
                subject.x,
                subject.y,
                subject.z,
                ((Upgradable) subject.world.getBlock(subject.x, subject.y, subject.z)).upgradedBlock(to)));
        if (!done) {
            for (ItemStack stack : taken) {
                giveBack(subject, network, stack);
            }
            return false;
        }
        if (player != null && subject.lens == null) {
            SccAchievements.award(player, "upgrade");
        }
        return true;
    }

    private static boolean putLens(Subject subject, NetworkView network, ItemStack lens) {
        ItemStack old = subject.lens.getStackInSlot(SkyHarvesterCore.SLOT_LENS);
        subject.lens.setInventorySlotContents(SkyHarvesterCore.SLOT_LENS, lens);
        giveBack(subject, network, old);
        return true;
    }

    private static void giveBack(Subject subject, NetworkView network, ItemStack stack) {
        ItemStack left = stack == null ? null : network.insert(stack, false);
        if (left != null && left.stackSize > 0) {
            subject.world.spawnEntityInWorld(
                new net.minecraft.entity.item.EntityItem(
                    subject.world,
                    subject.x + 0.5D,
                    subject.y + 1.2D,
                    subject.z + 0.5D,
                    left));
        }
    }

    /** The window belonged to the block that was replaced. */
    private static void reopen(EntityPlayerMP player, Subject subject) {
        if (subject.lens != null) {
            return;
        }
        player.closeScreen();
        int slot = player.inventory.currentItem;
        ItemStack held = player.inventory.mainInventory[slot];
        player.inventory.mainInventory[slot] = null;
        try {
            subject.world.getBlock(subject.x, subject.y, subject.z)
                .onBlockActivated(subject.world, subject.x, subject.y, subject.z, player, 1, 0.5F, 1.0F, 0.5F);
        } catch (Throwable broken) {
            SccLog.warning(SccLog.Part.ORDER, "Could not reopen the window after the upgrade", broken);
        } finally {
            player.inventory.mainInventory[slot] = held;
        }
    }

    // ------------------------------------------------------------------ stones that were ordered

    public static final class Ticker {

        private int ticks;

        @SubscribeEvent
        public void tick(TickEvent.ServerTickEvent event) {
            if (event.phase == TickEvent.Phase.END && ++ticks % 20 == 0 && !WAITING.isEmpty()) {
                lookAtWaiting();
            }
        }
    }

    private static void lookAtWaiting() {
        for (Iterator<Map.Entry<Spot, Waiting>> each = WAITING.entrySet()
            .iterator(); each.hasNext();) {
            Map.Entry<Spot, Waiting> entry = each.next();
            Spot spot = entry.getKey();
            Waiting waiting = entry.getValue();
            World world = DimensionManager.getWorld(spot.dimension);
            if (world == null || !world.blockExists(spot.x, spot.y, spot.z)) {
                continue;
            }
            EntityPlayerMP player = playerOf(waiting.player);
            boolean late = System.currentTimeMillis() - waiting.since > WAIT_MILLIS;
            if (waiting.oldLens != null) {
                if (lensArrived(world, spot, waiting, player, late)) {
                    each.remove();
                }
                continue;
            }
            Subject subject = Subject.at(world, spot.x, spot.y, spot.z);
            NetworkView network = subject == null ? null : subject.network();
            if (late || subject == null || !subject.targets.contains(waiting.to)) {
                each.remove();
            } else if (network != null && raise(subject, network, waiting.to, player)) {
                each.remove();
                if (player != null) {
                    SccNotices.actionBar(
                        player,
                        "scc.msg.machinetier.arrived",
                        name(subject, waiting.to),
                        spot.x + ", " + spot.y + ", " + spot.z);
                    int[] open = player.worldObj == world ? placeOf(player.openContainer) : null;
                    if (open != null && open[0] == spot.x && open[1] == spot.y && open[2] == spot.z) {
                        reopen(player, subject);
                    }
                }
            }
        }
    }

    /** True when the harvester no longer waits. */
    private static boolean lensArrived(World world, Spot spot, Waiting waiting, EntityPlayerMP player, boolean late) {
        TileEntity tile = world.getTileEntity(spot.x, spot.y, spot.z);
        if (!(tile instanceof TileEntitySkyHarvester)
            || ((TileEntitySkyHarvester) tile).getStackInSlot(SkyHarvesterCore.SLOT_LENS) != null) {
            return true;
        }
        NetworkView network = NetworkCache.view(world, spot.x, spot.y, spot.z);
        if (network == null) {
            return false;
        }
        ItemStack wanted = late ? waiting.oldLens : new ItemStack(Sky.LENSES[waiting.to.ordinal()]);
        ItemStack lens = network.extract(ItemKey.of(wanted), 1, false);
        if (lens != null) {
            ((TileEntitySkyHarvester) tile).setInventorySlotContents(SkyHarvesterCore.SLOT_LENS, lens);
        }
        if (player != null && late) {
            warn(player, "scc.msg.lensup.gaveup");
        } else if (player != null && lens != null) {
            SccNotices.actionBar(
                player,
                "scc.msg.lensup.arrived",
                lens.func_151000_E(),
                spot.x + ", " + spot.y + ", " + spot.z);
        }
        return late || lens != null;
    }

    private static EntityPlayerMP playerOf(UUID id) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server != null && server.getConfigurationManager() != null) {
            for (Object each : server.getConfigurationManager().playerEntityList) {
                if (((EntityPlayerMP) each).getUniqueID()
                    .equals(id)) {
                    return (EntityPlayerMP) each;
                }
            }
        }
        return null;
    }
}
