package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import appeng.api.config.Actionable;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;

/** The rules of an ME network as a storage, with a small stand-in for AE2. */
class Ae2NetworkStorageTest {

    private final Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
    private final Map<ItemKey, Long> bus = new HashMap<ItemKey, Long>();
    private final ItemKey iron = ItemKey.of(new ItemStack(new Item(), 1));
    private final ItemKey gold = ItemKey.of(new ItemStack(new Item(), 1));
    private final Object grid = new Object();
    private long limit = Long.MAX_VALUE;
    private long now = 100L;
    private boolean on = true;
    private Runnable whileAsked;
    private final IMEMonitor<IAEItemStack> monitor = monitor();
    private final Ae2NetworkStorage storage = new Ae2NetworkStorage(new Ae2NetworkStorage.Link() {

        @Override
        public IMEMonitor<IAEItemStack> items() {
            return on ? monitor : null;
        }

        @Override
        public IAEItemStack stackOf(ItemKey key, long amount) {
            return stack(key, amount);
        }

        @Override
        public Map<ItemKey, Long> sharedWith(Set<Object> direct) {
            return bus;
        }

        @Override
        public long now() {
            return now;
        }

        @Override
        public void check() {}
    }, grid);

    @Test
    void readsPutsAndTakes() {
        stock.put(iron, 5_000_000_000L);
        assertEquals(Collections.singletonMap(iron, 5_000_000_000L), read());
        assertEquals(10L, storage.insertKey(gold, 10L, true));
        assertEquals(0L, storage.countKey(gold));
        assertEquals(10L, storage.insertKey(gold, 10L, false));
        assertEquals(10L, storage.countKey(gold));
        assertEquals(10L, storage.extractKey(gold, 64L, false));
        assertEquals(0L, storage.extractKey(gold, 1L, false));
    }

    @Test
    void takesOnlyWhatFits() {
        limit = 7L;
        assertEquals(7L, storage.roomKey(iron));
        assertEquals(7L, storage.insertKey(iron, 64L, false));
        assertEquals(7L, stock.get(iron));
    }

    @Test
    void everyOwnMoveCountsAsExactlyOneChange() {
        long before = storage.contentVersion();
        storage.insertKey(iron, 3L, false);
        assertEquals(before + 1L, storage.contentVersion());
        storage.extractKey(iron, 1L, false);
        assertEquals(before + 2L, storage.contentVersion());
        storage.extractKey(iron, 1L, true);
        assertEquals(before + 2L, storage.contentVersion());
    }

    @Test
    void aChangeOfAe2IsSeenSoonButNotOnEveryTick() {
        long before = storage.contentVersion();
        storage.postChange(null, null, null);
        assertEquals(before, storage.contentVersion());
        now += Ae2NetworkStorage.READ_TICKS;
        assertEquals(before + 1L, storage.contentVersion());
        now += Ae2NetworkStorage.READ_TICKS;
        assertEquals(before + 1L, storage.contentVersion());
    }

    @Test
    void aNetworkWithoutPowerIsEmptyAndTakesNothing() {
        stock.put(iron, 9L);
        long before = storage.contentVersion();
        on = false;
        assertTrue(storage.contentVersion() > before);
        assertTrue(read().isEmpty());
        assertEquals(0L, storage.insertKey(iron, 1L, false));
        assertEquals(0L, storage.extractKey(iron, 1L, false));
        assertEquals(9L, stock.get(iron));
    }

    @Test
    void ae2ReachingBackFindsNothing() {
        stock.put(iron, 9L);
        final long[] seen = { -1L, -1L };
        whileAsked = new Runnable() {

            @Override
            public void run() {
                seen[0] = storage.countKey(iron);
                seen[1] = storage.insertKey(iron, 5L, false);
            }
        };
        assertEquals(2L, storage.insertKey(iron, 2L, false));
        assertEquals(0L, seen[0]);
        assertEquals(0L, seen[1]);
        assertEquals(11L, stock.get(iron));
        assertFalse(Ae2NetworkStorage.busy());
    }

    @Test
    void anErrorOfAe2LeavesTheStorageUsable() {
        whileAsked = new Runnable() {

            @Override
            public void run() {
                whileAsked = null;
                throw new IllegalStateException("other mod");
            }
        };
        try {
            storage.insertKey(iron, 2L, false);
        } catch (IllegalStateException expected) {
            // The caller logs it.
        }
        assertFalse(Ae2NetworkStorage.busy());
        assertEquals(2L, storage.insertKey(iron, 2L, false));
    }

    @Test
    void whatAStorageBusSharesIsCountedOnce() {
        stock.put(iron, 100L);
        bus.put(iron, 60L);
        assertEquals(100L, read().get(iron));
        storage.readDirectly(Collections.<Object>singleton(new Object()));
        assertEquals(40L, read().get(iron));
        assertEquals(40L, storage.countKey(iron));
        assertEquals(40L, storage.extractKey(iron, 100L, true));
    }

    @Test
    void theSlotViewAgreesWithTheKeys() {
        stock.put(iron, 70L);
        read();
        assertEquals(2, storage.getSlotCount());
        assertEquals(70L, storage.getCount(0));
        assertEquals(0L, storage.insert(1, iron.toStack(1), 5L, false));
        assertEquals(5L, storage.insert(1, gold.toStack(1), 5L, false));
        assertEquals(0L, storage.extract(0, gold.toStack(1), 5L, false));
        assertEquals(6L, storage.extract(0, iron.toStack(1), 6L, false));
        assertEquals(64L, stock.get(iron));
    }

    private Map<ItemKey, Long> read() {
        final Map<ItemKey, Long> all = new HashMap<ItemKey, Long>();
        storage.visitKeys(new BulkStorage.KeyVisitor() {

            @Override
            public boolean accept(ItemKey key, long count) {
                all.put(key, count);
                return true;
            }
        });
        return all;
    }

    @SuppressWarnings("unchecked")
    private static <T> T fake(Class<?> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, handler);
    }

    private static final Map<Object, Object[]> STACKS = new java.util.IdentityHashMap<Object, Object[]>();

    private static IAEItemStack stack(final ItemKey key, final long amount) {
        final Object[] state = { key, amount };
        IAEItemStack made = fake(IAEItemStack.class, new InvocationHandler() {

            @Override
            public Object invoke(Object self, Method method, Object[] args) {
                if ("getStackSize".equals(method.getName())) {
                    return state[1];
                }
                if ("getItemStack".equals(method.getName())) {
                    return ((ItemKey) state[0]).toStack(1);
                }
                throw new UnsupportedOperationException(method.getName());
            }
        });
        STACKS.put(made, state);
        return made;
    }

    private IMEMonitor<IAEItemStack> monitor() {
        final IItemList<IAEItemStack> list = fake(IItemList.class, new InvocationHandler() {

            @Override
            public Object invoke(Object self, Method method, Object[] args) {
                if ("iterator".equals(method.getName())) {
                    java.util.List<IAEItemStack> all = new java.util.ArrayList<IAEItemStack>();
                    for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
                        all.add(stack(entry.getKey(), entry.getValue()));
                    }
                    return all.iterator();
                }
                if ("findPrecise".equals(method.getName())) {
                    ItemKey key = (ItemKey) STACKS.get(args[0])[0];
                    return stock.containsKey(key) ? stack(key, stock.get(key)) : null;
                }
                throw new UnsupportedOperationException(method.getName());
            }
        });
        return fake(IMEMonitor.class, new InvocationHandler() {

            @Override
            public Object invoke(Object self, Method method, Object[] args) {
                String name = method.getName();
                if ("getStorageList".equals(name)) {
                    return list;
                }
                if ("addListener".equals(name)) {
                    return null;
                }
                if ("equals".equals(name)) {
                    return self == args[0];
                }
                if (whileAsked != null) {
                    whileAsked.run();
                }
                ItemKey key = (ItemKey) STACKS.get(args[0])[0];
                long amount = (Long) STACKS.get(args[0])[1];
                long old = stock.containsKey(key) ? stock.get(key) : 0L;
                boolean real = args[1] == Actionable.MODULATE;
                if ("injectItems".equals(name)) {
                    long moved = Math.min(amount, limit);
                    if (real) {
                        stock.put(key, old + moved);
                        storage.postChange(null, null, null);
                    }
                    return moved == amount ? null : stack(key, amount - moved);
                }
                if ("extractItems".equals(name)) {
                    long moved = Math.min(amount, old);
                    if (real) {
                        stock.put(key, old - moved);
                        storage.postChange(null, null, null);
                    }
                    return moved == 0L ? null : stack(key, moved);
                }
                throw new UnsupportedOperationException(name);
            }
        });
    }
}
