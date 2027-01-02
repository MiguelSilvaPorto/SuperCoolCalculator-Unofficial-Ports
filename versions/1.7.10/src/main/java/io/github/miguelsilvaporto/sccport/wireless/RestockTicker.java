/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Keeps the stock on a player from the linked network: items, fluids, energy and food, adapted
 * from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/RestockTicker.java and
 * network/AutoFeed.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wireless;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.controller.PowerGroups;
import io.github.miguelsilvaporto.sccport.fluid.FluidContainers;
import io.github.miguelsilvaporto.sccport.fluid.FluidKey;
import io.github.miguelsilvaporto.sccport.fluid.FluidNetwork;
import io.github.miguelsilvaporto.sccport.fluid.FluidStackFactory;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.gear.GearEnergy;
import io.github.miguelsilvaporto.sccport.gear.GearNetworkEnergy;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gravity.PoweredGadget;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.ItemCountText;

/**
 * Server tick handler of the wireless terminal restock. With 20 players the common path is a
 * couple of arithmetic operations: a player is only looked at every fifth tick, the inventory is
 * scanned once there, and nothing else is allocated unless an active terminal is found.
 *
 * <p>
 * Not ported because 1.7.10 lacks the base: FTB Quests reporting (no FTB Quests) and repair
 * (no Mending enchantment, no standard liquid experience). See docs/research/wireless-restock.md.
 */
public final class RestockTicker {

    public static final int EVERY = 20;
    public static final int KINDS_PER_PASS = 3;
    public static final int FLUID_PER_PASS = 1000;
    public static final int ENERGY_EVERY = 5;
    public static final int ENERGY_PER_PASS = 200000;
    public static final int CONTAINERS_PER_PASS = 6;
    public static final int QUESTS_EVERY = 40;
    public static final int FEED_EVERY = 40;
    /** With less than five hearts nothing is eaten that could take more of them. */
    private static final float HEALTH_FOR_BAD_FOOD = 10.0F;
    /** Foods that gave somebody a bad effect since the server started. */
    private static final java.util.Set<ItemKey> FOUND_BAD = new java.util.HashSet<ItemKey>();

    public RestockTicker() {}

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event == null || event.phase != TickEvent.Phase.END) {
            return;
        }
        EntityPlayer player = event.player;
        if (!(player instanceof EntityPlayerMP) || player.worldObj == null
            || player.worldObj.isRemote
            || !player.isEntityAlive()) {
            return;
        }
        long ticks = ((long) player.ticksExisted + player.getEntityId()) & 0x7FFFFFFFL;
        int phase = (int) (ticks % 40L);
        if (phase % ENERGY_EVERY != 0) {
            return;
        }
        ItemStack terminal = WirelessAccess.findAny(player);
        if (terminal == null) {
            return;
        }
        RestockConfig config = RestockConfig.of(terminal);
        if (!config.restocks()) {
            return;
        }
        try {
            RestockAccess.Context context = RestockAccess.resolve(player, terminal, SccSecurity.Right.TAKE, false);
            if (context == null) {
                return;
            }
            if (phase % EVERY == 0) {
                fillItems(player, context.view, config);
                if (config.fluids()) {
                    fillFluids(player, context.view);
                }
            }
            if (config.energy()) {
                charge(player, context.view);
            }
            if (phase == 0 && config.feed()) {
                feed(player, context.view, config);
                if (config.feedCook()) {
                    FreshFoodCook.tick((EntityPlayerMP) player, context, config);
                }
            }
            PlayerItems.changed(player);
        } catch (Throwable error) {
            SccPort.LOG.warn("Restock failed for " + player.getCommandSenderName(), error);
        }
    }

    // ------------------------------------------------------------------ items

    static void fillItems(EntityPlayer player, ItemStore network, RestockConfig config) {
        if (player == null || player.inventory == null || network == null || config == null) {
            return;
        }
        int kinds = 0;
        for (RestockConfig.Entry entry : config.items()) {
            if (kinds >= KINDS_PER_PASS) {
                return;
            }
            if (entry.key() == null || entry.want() <= 0) {
                continue;
            }
            int have = countIn(player.inventory, entry.key());
            int missing = entry.want() - have;
            if (missing <= 0) {
                continue;
            }
            int take = Math.min(missing, maxStackSize(entry.key()));
            ItemStack taken = extract(network, entry.key(), take);
            if (isEmpty(taken) && loose(entry.key())) {
                ItemKey variant = bestVariant(network, entry.key());
                if (variant != null) {
                    taken = extract(network, variant, take);
                }
            }
            if (isEmpty(taken)) {
                continue;
            }
            kinds++;
            giveOrReturn(player, network, taken);
        }
    }

    private static ItemStack extract(ItemStore network, ItemKey key, int amount) {
        if (key == null || amount <= 0 || network == null) {
            return null;
        }
        try {
            return network.extract(key, amount, false);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void giveOrReturn(EntityPlayer player, ItemStore network, ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) {
            return;
        }
        PlayerItems.give(player, stack, false);
        if (stack.stackSize <= 0) {
            return;
        }
        ItemStack left = stack;
        try {
            left = network.insert(stack, false);
        } catch (Throwable ignored) {
            // Put it down below.
        }
        if (left != null && left.stackSize > 0) {
            player.dropPlayerItemWithRandomChoice(left, false);
        }
    }

    static boolean loose(ItemKey key) {
        return key != null && key.getTag() == null && key.getDamage() == 0 && maxStackSize(key) == 1;
    }

    private static int maxStackSize(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return 64;
        }
        try {
            ItemStack probe = key.toStack(1);
            int size = probe == null ? 64 : probe.getMaxStackSize();
            return size > 0 ? size : 64;
        } catch (Throwable ignored) {
            return 64;
        }
    }

    private static ItemKey bestVariant(ItemStore network, ItemKey wanted) {
        if (network == null || wanted == null || wanted.getItem() == null) {
            return null;
        }
        ItemKey best = null;
        int bestEnergy = -1;
        for (Map.Entry<ItemKey, Long> entry : network.list()
            .entrySet()) {
            ItemKey key = entry.getKey();
            Long count = entry.getValue();
            if (key == null || key.getItem() != wanted.getItem() || count == null || count.longValue() <= 0L) {
                continue;
            }
            int energy = Rf.energyOf(key.toStack(1));
            if (energy > bestEnergy) {
                best = key;
                bestEnergy = energy;
            }
        }
        return best;
    }

    private static int countIn(IInventory inventory, ItemKey key) {
        boolean loose = loose(key);
        int total = 0;
        for (int i = 0; i < inventory.getSizeInventory(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
                continue;
            }
            boolean matches = loose ? stack.getItem() == key.getItem() : key.matches(stack);
            if (matches) {
                total += stack.stackSize;
                if (total > 9999) {
                    return 9999;
                }
            }
        }
        return total;
    }

    private static boolean isEmpty(ItemStack stack) {
        return stack == null || stack.stackSize <= 0 || stack.getItem() == null;
    }

    // ------------------------------------------------------------------ fluids

    static void fillFluids(EntityPlayer player, NetworkView view) {
        fillFluids(player, view, FluidStackFactory.FORGE);
    }

    static void fillFluids(EntityPlayer player, NetworkView view, FluidStackFactory stacks) {
        if (player == null || player.inventory == null || view == null) {
            return;
        }
        FluidStackFactory factory = stacks == null ? FluidStackFactory.FORGE : stacks;
        IInventory inventory = player.inventory;
        FluidNetwork stored = new NetworkFluids(view, factory).storedNetwork();
        if (stored == null || stored.size() == 0) {
            return;
        }
        int used = 0;
        for (int slot = 0; slot < inventory.getSizeInventory() && used < 18; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack == null || stack.stackSize != 1 || !(stack.getItem() instanceof IFluidContainerItem)) {
                continue;
            }
            IFluidContainerItem container = (IFluidContainerItem) stack.getItem();
            FluidStack current;
            try {
                current = container.getFluid(stack);
            } catch (Throwable ignored) {
                continue;
            }
            FluidKey key = current == null ? null : FluidKey.of(current);
            if (key == null) {
                Map<FluidKey, Long> fluids = stored.list();
                if (fluids.size() != 1) {
                    continue;
                }
                key = fluids.keySet()
                    .iterator()
                    .next();
            }
            if (key == null) {
                continue;
            }
            try {
                FluidContainers.ContainerResult result = FluidContainers
                    .fillContainer(stack, stored, key, FLUID_PER_PASS, false, factory);
                if (result.getMoved() > 0L) {
                    ItemStack filled = result.getContainer();
                    if (filled != null && filled.getItem() != null) {
                        filled.stackSize = 1;
                        inventory.setInventorySlotContents(slot, filled);
                        used++;
                    }
                }
            } catch (Throwable ignored) {
                // A broken tank never stops the others.
            }
        }
        if (used > 0) {
            inventory.markDirty();
        }
    }

    // ------------------------------------------------------------------ energy

    static void charge(EntityPlayer player, NetworkView view) {
        if (player == null || player.inventory == null || view == null || player.worldObj == null) {
            return;
        }
        int visited = 0;
        IInventory inventory = player.inventory;
        for (int slot = 0; slot < inventory.getSizeInventory() && visited < CONTAINERS_PER_PASS; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
                continue;
            }
            boolean gear = StellarGear.isGear(stack) || PoweredGadget.is(stack);
            boolean rf = !gear && Rf.isContainer(stack);
            if (!gear && !rf) {
                continue;
            }
            visited++;
            try {
                if (gear) {
                    chargeGear(stack, view, player.worldObj);
                } else {
                    chargeRf(stack, view, player.worldObj);
                }
            } catch (Throwable ignored) {
                // One odd item never stops the pass.
            }
        }
    }

    private static void chargeGear(ItemStack stack, NetworkView view, final World world) {
        int capacity = StellarGear.capacity(stack);
        int stored = StellarGear.energy(stack);
        int room = capacity - stored;
        if (room <= 0) {
            return;
        }
        int want = Math.min(GearEnergy.wirelessPerPass(stack), room);
        if (want <= 0) {
            return;
        }
        int canReceive = GearEnergy.receiveEnergy(stack, want, true);
        if (canReceive <= 0) {
            return;
        }
        long available = GearNetworkEnergy.draw(world, view, canReceive, true, PowerGroups.CHARGING);
        int toCharge = (int) Math.min((long) canReceive, Math.max(0L, available));
        if (toCharge <= 0) {
            return;
        }
        long drawn = GearNetworkEnergy.draw(world, view, toCharge, false, PowerGroups.CHARGING);
        if (drawn <= 0L) {
            return;
        }
        int accepted = GearEnergy.receiveEnergy(stack, (int) Math.min((long) toCharge, drawn), false);
        if (accepted < drawn) {
            GearNetworkEnergy.giveBack(world, view, drawn - accepted, PowerGroups.CHARGING);
        }
    }

    private static void chargeRf(ItemStack stack, NetworkView view, World world) {
        int capacity = Rf.capacity(stack);
        int stored = Rf.energyOf(stack);
        int room = capacity - stored;
        if (room <= 0) {
            return;
        }
        int want = Math.min(room, ENERGY_PER_PASS);
        int canReceive = Rf.receive(stack, want, true);
        if (canReceive <= 0) {
            return;
        }
        long available = GearNetworkEnergy.draw(world, view, canReceive, true, PowerGroups.CHARGING);
        int toCharge = (int) Math.min((long) canReceive, Math.max(0L, available));
        if (toCharge <= 0) {
            return;
        }
        long drawn = GearNetworkEnergy.draw(world, view, toCharge, false, PowerGroups.CHARGING);
        if (drawn <= 0L) {
            return;
        }
        int accepted = Rf.receive(stack, (int) Math.min((long) toCharge, drawn), false);
        if (accepted < drawn) {
            GearNetworkEnergy.giveBack(world, view, drawn - accepted, PowerGroups.CHARGING);
        }
    }

    /** Optional CoFH RF container bridge, reached by reflection so no hard dependency exists. */
    private static final class Rf {

        private static final Class<?> TYPE = type();
        private static final Method STORED = method("getEnergyStored");
        private static final Method CAPACITY = method("getMaxEnergyStored");
        private static final Method RECEIVE = method("receiveEnergy");

        private static Class<?> type() {
            try {
                return Class
                    .forName("cofh.api.energy.IEnergyContainerItem", false, RestockTicker.class.getClassLoader());
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static Method method(String name) {
            if (TYPE == null) {
                return null;
            }
            try {
                return TYPE.getMethod(name, ItemStack.class, int.class, boolean.class);
            } catch (Throwable ignored) {
                // getEnergyStored / getMaxEnergyStored have no int/boolean arguments.
            }
            try {
                return TYPE.getMethod(name, ItemStack.class);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static boolean isContainer(ItemStack stack) {
            return TYPE != null && stack != null && stack.getItem() != null && TYPE.isInstance(stack.getItem());
        }

        private static int energyOf(ItemStack stack) {
            if (isContainer(stack) && STORED != null) {
                try {
                    return ((Integer) STORED.invoke(stack.getItem(), stack)).intValue();
                } catch (Throwable ignored) {
                    return 0;
                }
            }
            if (StellarGear.isGear(stack) || PoweredGadget.is(stack)) {
                return GearEnergy.getEnergyStored(stack);
            }
            return 0;
        }

        private static int capacity(ItemStack stack) {
            if (!isContainer(stack) || CAPACITY == null) {
                return 0;
            }
            try {
                return ((Integer) CAPACITY.invoke(stack.getItem(), stack)).intValue();
            } catch (Throwable ignored) {
                return 0;
            }
        }

        private static int receive(ItemStack stack, int amount, boolean simulate) {
            if (!isContainer(stack) || RECEIVE == null || amount <= 0) {
                return 0;
            }
            try {
                if (RECEIVE.getParameterTypes().length == 3) {
                    return ((Integer) RECEIVE
                        .invoke(stack.getItem(), stack, Integer.valueOf(amount), Boolean.valueOf(simulate))).intValue();
                }
                return ((Integer) RECEIVE.invoke(stack.getItem(), stack, Integer.valueOf(amount))).intValue();
            } catch (Throwable ignored) {
                return 0;
            }
        }
    }

    // ------------------------------------------------------------------ feeding

    private static final Field FOOD_POTION = foodField("potionId");

    private static Field foodField(String name) {
        try {
            Field field = ItemFood.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (Throwable ignored) {
            return null;
        }
    }

    static void feed(EntityPlayer player, ItemStore network, RestockConfig config) {
        if (player == null || player.worldObj == null
            || player.worldObj.isRemote
            || player.capabilities == null
            || player.capabilities.isCreativeMode
            || player.isUsingItem()
            || network == null
            || config == null) {
            return;
        }
        int foodLevel = player.getFoodStats()
            .getFoodLevel();
        int missing = 20 - foodLevel;
        if (missing <= 0) {
            return;
        }
        int budget = missing + config.feedWaste();
        boolean whenHurt = config.feedWhenHurt() && player.getHealth() < player.getMaxHealth();
        ItemFilter filter = filterOf(config);
        FoodMemory memory = FoodMemory.get();
        ItemKey best = null;
        int bestRank = -1;
        float bestSaturation = -1.0F;
        int bestNutrition = 0;
        ItemKey over = null;
        int overNutrition = Integer.MAX_VALUE;
        for (Map.Entry<ItemKey, Long> entry : network.list()
            .entrySet()) {
            ItemKey key = entry.getKey();
            Long count = entry.getValue();
            if (key == null || count == null || count.longValue() <= 0L) {
                continue;
            }
            ItemStack stack = key.toStack(1);
            if (stack == null || !(stack.getItem() instanceof ItemFood)) {
                continue;
            }
            ItemFood food = (ItemFood) stack.getItem();
            if (!allowed(stack, food, filter, config.feedBad() && player.getHealth() > HEALTH_FOR_BAD_FOOD)) {
                continue;
            }
            float[] values = memory.values(player, stack);
            int nutrition = (int) values[0];
            if (nutrition <= 0) {
                continue;
            }
            float saturation = values[1];
            if (nutrition <= budget) {
                int rank = memory.rank(player, stack, harmful(stack, food));
                if (rank > bestRank || rank == bestRank
                    && (saturation > bestSaturation || saturation == bestSaturation && nutrition > bestNutrition)) {
                    best = key;
                    bestRank = rank;
                    bestSaturation = saturation;
                    bestNutrition = nutrition;
                }
            } else if (nutrition < overNutrition) {
                over = key;
                overNutrition = nutrition;
            }
        }
        ItemKey chosen = best != null ? best : (foodLevel > 6 && !whenHurt ? null : over);
        if (chosen == null) {
            return;
        }
        ItemStack taken;
        try {
            taken = network.extract(chosen, 1, false);
        } catch (Throwable ignored) {
            return;
        }
        if (isEmpty(taken)) {
            return;
        }
        int badBefore = badEffects(player);
        ItemStack leftover = taken.onFoodEaten(player.worldObj, player);
        if ((badEffects(player) & ~badBefore) != 0) {
            // Many mods give the effect in their own code, where it cannot be seen before.
            FOUND_BAD.add(chosen);
        }
        if (leftover != null && leftover.stackSize > 0) {
            giveOrReturn(player, network, leftover);
        }
    }

    static ItemFilter filterOf(RestockConfig config) {
        if (config.feedFilter()
            .isEmpty()) {
            return null;
        }
        ItemFilter filter = new ItemFilter();
        for (int i = 0; i < config.feedFilter()
            .size() && i < 9; i++) {
            filter.set(
                i,
                config.feedFilter()
                    .get(i));
        }
        filter.setBlacklist(config.feedBlacklist());
        return filter;
    }

    static boolean allowed(ItemStack stack, ItemFood food, ItemFilter filter, boolean bad) {
        if (filter != null && !filter.accepts(stack)) {
            return false;
        }
        if (bad || !harmful(stack, food)) {
            return true;
        }
        return filter != null && filter.prefers(stack);
    }

    private static int badEffects(EntityPlayer player) {
        int found = 0;
        for (Object each : player.getActivePotionEffects()) {
            int id = ((PotionEffect) each).getPotionID();
            if (id > 0 && id < Potion.potionTypes.length
                && Potion.potionTypes[id] != null
                && Potion.potionTypes[id].isBadEffect()) {
                found |= 1 << (id & 31);
            }
        }
        return found;
    }

    static boolean harmful(ItemStack stack, ItemFood food) {
        if (FOUND_BAD.contains(ItemKey.of(stack))) {
            return true;
        }
        if (FOOD_POTION == null || food == null) {
            return false;
        }
        try {
            int id = FOOD_POTION.getInt(food);
            if (id <= 0 || id >= Potion.potionTypes.length) {
                return false;
            }
            Potion potion = Potion.potionTypes[id];
            return potion != null && potion.isBadEffect();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Decision helper exposed for tests: returns the wanted count of a slot row for the screen. */
    public static String shortNumber(int value) {
        return ItemCountText.format(Math.max(0, Math.min(9999, value)));
    }
}
