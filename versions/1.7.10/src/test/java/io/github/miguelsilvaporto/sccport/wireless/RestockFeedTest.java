package io.github.miguelsilvaporto.sccport.wireless;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.FoodStats;
import net.minecraft.world.World;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.terminal.TerminalTestSupport;

/** Random feeding conserves every item: one food is eaten, leftovers come back, nothing duplicates. */
class RestockFeedTest {

    private static final Item BOWL = TerminalTestSupport.registeredItem(64);
    private static final ItemFood APPLE = (ItemFood) TerminalTestSupport.registeredItem(new ItemFood(4, 0.3F, false));
    private static final ItemFood BREAD = (ItemFood) TerminalTestSupport.registeredItem(new ItemFood(5, 0.6F, false));
    private static final ItemFood STEAK = (ItemFood) TerminalTestSupport.registeredItem(new ItemFood(8, 0.8F, false));
    private static final ItemFood SOUP = (ItemFood) TerminalTestSupport.registeredItem(new BowlFood(6, 0.5F, BOWL));
    private static final ItemFood HARMFUL = (ItemFood) TerminalTestSupport
        .registeredItem(new ItemFood(4, 0.2F, false).setPotionEffect(Potion.poison.id, 20, 0, 0.0F));

    private static final List<ItemFood> FOODS = Arrays.asList(APPLE, BREAD, STEAK, SOUP, HARMFUL);
    private static final List<ItemKey> KEYS = keysOf();

    private static final class Store implements ItemStore {

        final Map<ItemKey, Long> stock = new HashMap<ItemKey, Long>();

        @Override
        public Map<ItemKey, Long> list() {
            return stock;
        }

        @Override
        public long count(ItemKey key) {
            Long value = stock.get(key);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            if (input == null || input.stackSize <= 0) {
                return null;
            }
            ItemKey key = ItemKey.of(input);
            if (!simulate) {
                stock.put(key, Long.valueOf(count(key) + input.stackSize));
            }
            return null;
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            long have = count(key);
            int take = (int) Math.min(have, (long) amount);
            if (take <= 0) {
                return null;
            }
            if (!simulate) {
                long left = have - take;
                if (left <= 0L) {
                    stock.remove(key);
                } else {
                    stock.put(key, Long.valueOf(left));
                }
            }
            return key.toStack(take);
        }
    }

    private static final class BowlFood extends ItemFood {

        private final Item bowl;

        BowlFood(int nutrition, float saturation, Item bowl) {
            super(nutrition, saturation, false);
            this.bowl = bowl;
        }

        @Override
        public ItemStack onEaten(ItemStack stack, World world, EntityPlayer player) {
            super.onEaten(stack, world, player);
            return new ItemStack(bowl, 1, 0);
        }
    }

    private static List<ItemKey> keysOf() {
        List<ItemKey> result = new ArrayList<ItemKey>();
        for (ItemFood food : FOODS) {
            result.add(ItemKey.of(new ItemStack(food, 1, 0)));
        }
        result.add(ItemKey.of(new ItemStack(BOWL, 1, 0)));
        return result;
    }

    private static ItemKey keyOf(Item item) {
        return ItemKey.of(new ItemStack(item, 1, 0));
    }

    private static void setField(Class<?> owner, Object target, String name, Object value) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("field " + name, e);
        }
    }

    private static FakePlayer player(FakeWorld world, int foodLevel, float saturation, float health) {
        FakePlayer player = FakePlayer.create(world, "Feeder", "50000000-0000-0000-0000-000000000001", false);
        DataWatcher watcher = new DataWatcher(player);
        watcher.addObject(0, Byte.valueOf((byte) 0));
        watcher.addObject(1, Short.valueOf((short) 300));
        watcher.addObject(6, Float.valueOf(20.0F));
        watcher.addObject(7, Integer.valueOf(0));
        watcher.addObject(8, Byte.valueOf((byte) 0));
        watcher.addObject(9, Byte.valueOf((byte) 0));
        setField(Entity.class, player, "dataWatcher", watcher);
        setField(EntityLivingBase.class, player, "activePotionsMap", new HashMap<Integer, PotionEffect>());
        player.getAttributeMap()
            .registerAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(20.0D);
        player.setHealth(health);
        FoodStats stats = new FoodStats();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("foodLevel", foodLevel);
        tag.setFloat("foodSaturationLevel", saturation);
        stats.readNBT(tag);
        setField(EntityPlayer.class, player, "foodStats", stats);
        return player;
    }

    private static Map<ItemKey, Long> totals(Store store, FakePlayer player) {
        Map<ItemKey, Long> result = new LinkedHashMap<ItemKey, Long>();
        for (ItemKey key : KEYS) {
            long total = store.count(key);
            for (int slot = 0; slot < player.inventory.getSizeInventory(); slot++) {
                ItemStack stack = player.inventory.getStackInSlot(slot);
                if (stack != null && key.matches(stack)) {
                    total += stack.stackSize;
                }
            }
            for (int i = 0; i < player.dropped.size(); i++) {
                ItemStack stack = player.dropped.get(i);
                if (stack != null && key.matches(stack)) {
                    total += stack.stackSize;
                }
            }
            result.put(key, Long.valueOf(total));
        }
        return result;
    }

    @Test
    void randomFeedingNeverLosesOrDuplicatesAndRespectsFilters() {
        Random random = new Random(0x5ECC0F00DL);
        int ate = 0;
        int skipped = 0;
        int leftoverBowls = 0;
        for (int round = 0; round < 120; round++) {
            FakeWorld world = FakeWorld.create();
            Store store = new Store();
            for (int i = 0; i < FOODS.size(); i++) {
                if (random.nextInt(4) != 0) {
                    store.stock.put(KEYS.get(i), Long.valueOf(1 + random.nextInt(16)));
                }
            }
            if (random.nextInt(3) == 0) {
                int bowls = random.nextInt(4);
                if (bowls > 0) {
                    store.stock.put(keyOf(BOWL), Long.valueOf(bowls));
                }
            }
            int foodLevel = random.nextInt(21);
            float saturation = foodLevel == 0 ? 0.0F : random.nextFloat() * foodLevel;
            float health = 5.0F + random.nextInt(16);
            FakePlayer player = player(world, foodLevel, saturation, health);
            if (random.nextInt(3) == 0) {
                player.inventory
                    .setInventorySlotContents(random.nextInt(36), new ItemStack(BOWL, 1 + random.nextInt(31), 0));
            }
            List<String> feedFilter = Collections.emptyList();
            boolean blacklist = false;
            if (random.nextInt(4) == 0) {
                ItemFood picked = FOODS.get(random.nextInt(FOODS.size()));
                String entry = ItemFilter.itemEntry(picked);
                if (entry != null) {
                    feedFilter = Collections.singletonList(entry);
                }
            } else if (random.nextInt(8) == 0) {
                blacklist = true;
            }
            RestockConfig config = new RestockConfig(
                Collections.<RestockConfig.Entry>emptyList(),
                false,
                false,
                false,
                false,
                false,
                false,
                Collections.<String>emptyList(),
                true,
                blacklist,
                feedFilter,
                random.nextInt(RestockConfig.FEED_MODES.length));
            Map<ItemKey, Long> before = totals(store, player);
            RestockTicker.feed(player, store, config);
            Map<ItemKey, Long> after = totals(store, player);

            ItemKey eaten = null;
            List<ItemKey> gained = new ArrayList<ItemKey>();
            for (ItemKey key : KEYS) {
                long delta = after.get(key)
                    .longValue()
                    - before.get(key)
                        .longValue();
                if (delta == -1L && FOODS.contains(key.getItem())) {
                    assertTrue(eaten == null, "more than one food eaten");
                    eaten = key;
                } else if (delta == 1L) {
                    gained.add(key);
                } else {
                    assertEquals(0L, delta, "unexpected item delta for " + key.getItem());
                }
            }
            if (eaten == null) {
                skipped++;
                assertTrue(gained.isEmpty(), "something gained without eating");
                assertEquals(
                    foodLevel,
                    player.getFoodStats()
                        .getFoodLevel(),
                    "food level changed without eating");
                continue;
            }
            ate++;
            ItemFood food = (ItemFood) eaten.getItem();
            int nutrition = food.func_150905_g(eaten.toStack(1));
            assertEquals(
                Math.min(20, foodLevel + nutrition),
                player.getFoodStats()
                    .getFoodLevel(),
                "food level must gain the eaten nutrition");
            assertTrue(
                player.getFoodStats()
                    .getSaturationLevel()
                    <= player.getFoodStats()
                        .getFoodLevel() + 0.0001F);
            if (food == SOUP) {
                assertEquals(1, gained.size(), "soup must return exactly one bowl");
                assertEquals(keyOf(BOWL), gained.get(0), "soup returns the bowl item");
                leftoverBowls++;
            } else {
                assertTrue(gained.isEmpty(), "only soup returns a leftover");
            }
            for (Long stock : store.stock.values()) {
                assertTrue(stock.longValue() > 0L);
            }
        }
        assertTrue(ate > 0, "no food was eaten in the random rounds");
        assertTrue(skipped > 0, "no round was skipped in the random rounds");
        assertTrue(leftoverBowls > 0, "no soup returned a bowl in the random rounds");
    }

    private static RestockConfig feeding() {
        return new RestockConfig(
            Collections.<RestockConfig.Entry>emptyList(),
            false,
            false,
            false,
            false,
            false,
            false,
            Collections.<String>emptyList(),
            true,
            false,
            Collections.<String>emptyList(),
            0);
    }

    /** Wish from play: know what was eaten, what never was, and what the player is tired of. */
    @Test
    void newFoodComesFirstAndTiresomeFoodLast() {
        final List<Item> eaten = new ArrayList<Item>(Arrays.asList(STEAK, BREAD));
        final List<Item> tired = new ArrayList<Item>(Collections.singletonList(STEAK));
        FoodMemory.replace(new FoodMemory() {

            @Override
            boolean neverEaten(EntityPlayer player, ItemStack food) {
                return !eaten.contains(food.getItem());
            }

            @Override
            boolean tiredOf(EntityPlayer player, ItemStack food) {
                return tired.contains(food.getItem());
            }
        });
        try {
            Store store = new Store();
            for (ItemFood food : Arrays.asList(APPLE, BREAD, STEAK)) {
                store.stock.put(keyOf(food), Long.valueOf(5L));
            }
            FakeWorld world = FakeWorld.create();
            RestockTicker.feed(player(world, 5, 0.0F, 20.0F), store, feeding());
            assertEquals(4L, store.count(keyOf(APPLE)), "the apple is new, although it fills least");
            eaten.add(APPLE);
            RestockTicker.feed(player(world, 5, 0.0F, 20.0F), store, feeding());
            assertEquals(4L, store.count(keyOf(BREAD)), "the best one the player still likes");
            store.stock.remove(keyOf(APPLE));
            store.stock.remove(keyOf(BREAD));
            RestockTicker.feed(player(world, 5, 0.0F, 20.0F), store, feeding());
            assertEquals(4L, store.count(keyOf(STEAK)), "better a tiresome meal than none");
        } finally {
            FoodMemory.replace(null);
        }
    }

    /** Wish from play: food with a bad effect may be eaten when the switch is on. */
    @Test
    void harmfulFoodIsEatenOnlyWithItsSwitchAndEnoughHealth() {
        Store store = new Store();
        store.stock.put(keyOf(HARMFUL), Long.valueOf(5L));
        FakeWorld world = FakeWorld.create();
        RestockConfig on = feeding().withFeedBad(true);
        RestockTicker.feed(player(world, 5, 0.0F, 20.0F), store, feeding());
        assertEquals(5L, store.count(keyOf(HARMFUL)));
        RestockTicker.feed(player(world, 5, 0.0F, 6.0F), store, on);
        assertEquals(5L, store.count(keyOf(HARMFUL)), "not with three hearts");
        RestockTicker.feed(player(world, 5, 0.0F, 20.0F), store, on);
        assertEquals(4L, store.count(keyOf(HARMFUL)));
        store.stock.put(keyOf(APPLE), Long.valueOf(5L));
        RestockTicker.feed(player(world, 5, 0.0F, 20.0F), store, on);
        assertEquals(4L, store.count(keyOf(APPLE)), "harmless food goes first");
        assertTrue(
            RestockConfig.decode(on.encode())
                .feedBad());
        ItemStack terminal = new ItemStack(BOWL, 1);
        on.saveTo(terminal);
        assertTrue(
            RestockConfig.of(terminal)
                .feedBad());
    }

    @Test
    void theSwitchForCookingIsKeptAndSent() {
        RestockConfig on = feeding().withFeedCook(true);
        assertTrue(on.feedCook());
        assertTrue(
            RestockConfig.decode(on.encode())
                .feedCook());
        assertTrue(
            on.withFeedMode(2)
                .withFeed(true, false, Collections.<String>emptyList())
                .feedCook());
        assertTrue(
            !RestockConfig.decode(feeding().encode())
                .feedCook(),
            "off unless somebody wants it");
        ItemStack terminal = new ItemStack(BOWL, 1);
        on.saveTo(terminal);
        assertTrue(
            RestockConfig.of(terminal)
                .feedCook());
    }

    @Test
    void harmfulFoodNeedsAPreferredFilterEntryAndCreativeDoesNotEat() {
        ItemKey harmfulKey = keyOf(HARMFUL);
        FakeWorld world = FakeWorld.create();
        FakePlayer player = player(world, 10, 0.0F, 20.0F);
        Store store = new Store();
        store.stock.put(harmfulKey, Long.valueOf(5L));
        RestockConfig noFilter = new RestockConfig(
            Collections.<RestockConfig.Entry>emptyList(),
            false,
            false,
            false,
            false,
            false,
            false,
            Collections.<String>emptyList(),
            true,
            false,
            Collections.<String>emptyList(),
            0);
        RestockTicker.feed(player, store, noFilter);
        assertEquals(5L, store.count(harmfulKey), "harmful food without a whitelist is left alone");
        assertEquals(
            10,
            player.getFoodStats()
                .getFoodLevel());

        List<String> allowed = Collections.singletonList(ItemFilter.itemEntry(HARMFUL));
        RestockConfig filtered = new RestockConfig(
            Collections.<RestockConfig.Entry>emptyList(),
            false,
            false,
            false,
            false,
            false,
            false,
            Collections.<String>emptyList(),
            true,
            false,
            allowed,
            0);
        RestockTicker.feed(player, store, filtered);
        assertEquals(4L, store.count(harmfulKey), "a whitelisted harmful food can be eaten");
        assertEquals(
            14,
            player.getFoodStats()
                .getFoodLevel());

        player.capabilities.isCreativeMode = true;
        Store more = new Store();
        more.stock.put(harmfulKey, Long.valueOf(5L));
        int level = player.getFoodStats()
            .getFoodLevel();
        RestockTicker.feed(player, more, filtered);
        assertEquals(5L, more.count(harmfulKey), "creative players do not eat");
        assertEquals(
            level,
            player.getFoodStats()
                .getFoodLevel());
    }

    @Test
    void filterBlacklistBlocksFoodAndEmptyNetworkDoesNothing() {
        FakeWorld world = FakeWorld.create();
        FakePlayer player = player(world, 4, 0.0F, 20.0F);
        ItemKey appleKey = keyOf(APPLE);
        Store store = new Store();
        store.stock.put(appleKey, Long.valueOf(3L));
        List<String> entries = Collections.singletonList(ItemFilter.itemEntry(APPLE));
        RestockConfig blacklist = new RestockConfig(
            Collections.<RestockConfig.Entry>emptyList(),
            false,
            false,
            false,
            false,
            false,
            false,
            Collections.<String>emptyList(),
            true,
            true,
            entries,
            0);
        RestockTicker.feed(player, store, blacklist);
        assertEquals(3L, store.count(appleKey), "a blacklisted food is not eaten");
        assertFalse(player.dropped.size() > 0);

        Store empty = new Store();
        RestockTicker.feed(player, empty, blacklist);
        assertEquals(
            4,
            player.getFoodStats()
                .getFoodLevel());
    }
}
