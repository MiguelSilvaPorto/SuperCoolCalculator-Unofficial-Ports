package io.github.miguelsilvaporto.sccport.terminal.client;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.item.ItemStack;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.order.OrderRecentLine;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Client-side bridge to NEI's hidden item list. Entries with zero stock that
 * {@code codechicken.nei.api.ItemInfo.isHidden(ItemStack)} hides are left out of the terminal's
 * craftable list, recent row and pins; stored items always stay visible. NEI is only touched by
 * reflection after {@link NeiSearch#available()} says that it is loaded. Answers are cached once
 * per item and NEI state and asked again after NEI has finished loading its item list or its
 * settings changed. When NEI is missing or throws, nothing is left out.
 */
@SideOnly(Side.CLIENT)
public final class NeiHidden {

    private static final String ITEM_INFO_CLASS = "codechicken.nei.api.ItemInfo";
    private static final String ITEM_LIST_CLASS = "codechicken.nei.ItemList";
    private static final String CLIENT_CONFIG_CLASS = "codechicken.nei.NEIClientConfig";
    private static final String HIDDEN_ITEMS_FILE = "hiddenitems.cfg";
    private static final Object MISSING = new Object();

    private static final Map<String, Object> CLASSES = new ConcurrentHashMap<String, Object>();
    private static final Map<String, Object> FIELDS = new ConcurrentHashMap<String, Object>();
    private static final Map<ItemKey, Boolean> CACHE = new HashMap<ItemKey, Boolean>();

    private static final class State {

        final boolean loaded;
        final boolean listFinished;
        final Object list;
        final int listSize;
        final int hiddenSize;
        final int ruleSize;
        final long configStamp;

        State(boolean loaded, boolean listFinished, Object list, int listSize, int hiddenSize, int ruleSize,
            long configStamp) {
            this.loaded = loaded;
            this.listFinished = listFinished;
            this.list = list;
            this.listSize = listSize;
            this.hiddenSize = hiddenSize;
            this.ruleSize = ruleSize;
            this.configStamp = configStamp;
        }

        boolean sameAs(State other) {
            return other != null && loaded == other.loaded
                && listFinished == other.listFinished
                && list == other.list
                && listSize == other.listSize
                && hiddenSize == other.hiddenSize
                && ruleSize == other.ruleSize
                && configStamp == other.configStamp;
        }
    }

    private static State lastState;
    private static boolean failed;
    private static boolean warned;
    private static int revision;
    private static Method hiddenMethod;
    private static boolean methodSearched;
    private static Boolean availableOverride;

    private NeiHidden() {}

    /** State revision of NEI: it changes when cached hidden-item answers must be asked again. */
    public static int revision() {
        refreshState();
        return revision;
    }

    /** Whether NEI hides this stack; false when NEI is missing, not loaded or fails. */
    public static boolean isHidden(ItemKey key) {
        if (key == null) {
            return false;
        }
        refreshState();
        return hiddenNow(key);
    }

    /** Drops zero-stock entries NEI hides from merged terminal entries; stored entries always stay. */
    public static Map<ItemKey, Long> filterEntries(Map<ItemKey, Long> entries) {
        Map<ItemKey, Long> result = new LinkedHashMap<ItemKey, Long>();
        if (entries == null || entries.isEmpty()) {
            return result;
        }
        refreshState();
        for (Map.Entry<ItemKey, Long> entry : entries.entrySet()) {
            if (entry == null) {
                continue;
            }
            ItemKey key = entry.getKey();
            if (key == null) {
                continue;
            }
            Long value = entry.getValue();
            long count = value == null ? 0L : value.longValue();
            if (count <= 0L && hiddenNow(key)) {
                continue;
            }
            result.put(key, value);
        }
        return result;
    }

    /** Recent orders without unstored entries NEI hides. */
    public static List<OrderRecentLine> filterRecent(List<OrderRecentLine> lines, Map<ItemKey, Long> stock) {
        if (lines == null || lines.isEmpty()) {
            return Collections.emptyList();
        }
        refreshState();
        List<OrderRecentLine> result = new ArrayList<OrderRecentLine>(lines.size());
        for (OrderRecentLine line : lines) {
            if (line != null && isShownNow(line.getKey(), stock)) {
                result.add(line);
            }
        }
        return result;
    }

    /** Pinned keys without unstored entries NEI hides, keeping their order. */
    public static List<ItemKey> filterPins(List<ItemKey> keys, Map<ItemKey, Long> stock) {
        if (keys == null || keys.isEmpty()) {
            return Collections.emptyList();
        }
        refreshState();
        List<ItemKey> result = new ArrayList<ItemKey>(keys.size());
        for (ItemKey key : keys) {
            if (key != null && isShownNow(key, stock)) {
                result.add(key);
            }
        }
        return result;
    }

    private static boolean isShownNow(ItemKey key, Map<ItemKey, Long> stock) {
        if (key == null) {
            return false;
        }
        if (isStored(stock, key)) {
            return true;
        }
        return !hiddenNow(key);
    }

    private static boolean isStored(Map<ItemKey, Long> stock, ItemKey key) {
        if (stock == null || key == null) {
            return false;
        }
        Long count = stock.get(key);
        return count != null && count.longValue() > 0L;
    }

    private static boolean hiddenNow(ItemKey key) {
        State state = lastState;
        if (state == null || !state.loaded || failed) {
            return false;
        }
        Boolean cached = CACHE.get(key);
        if (cached != null) {
            return cached.booleanValue();
        }
        boolean result;
        try {
            result = askNei(key);
        } catch (Throwable error) {
            failed = true;
            CACHE.clear();
            if (!warned) {
                warned = true;
                SccPort.LOG.warn("Could not check whether NEI hides an item; showing everything", error);
            }
            return false;
        }
        CACHE.put(key, Boolean.valueOf(result));
        return result;
    }

    private static boolean askNei(ItemKey key) throws Throwable {
        Method method = hiddenMethod();
        Object answer;
        try {
            answer = method.invoke(null, key.toStack(1));
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            throw cause == null ? e : cause;
        }
        if (!(answer instanceof Boolean)) {
            throw new IllegalStateException("ItemInfo.isHidden returned " + answer);
        }
        return ((Boolean) answer).booleanValue();
    }

    private static Method hiddenMethod() throws Exception {
        if (methodSearched) {
            if (hiddenMethod == null) {
                throw new NoSuchMethodException(ITEM_INFO_CLASS + ".isHidden(ItemStack)");
            }
            return hiddenMethod;
        }
        methodSearched = true;
        Class<?> info = Class.forName(ITEM_INFO_CLASS, true, NeiHidden.class.getClassLoader());
        Method method = info.getMethod("isHidden", ItemStack.class);
        if (!Modifier.isStatic(method.getModifiers())) {
            throw new NoSuchMethodException(ITEM_INFO_CLASS + ".isHidden is not static");
        }
        hiddenMethod = method;
        return method;
    }

    private static void refreshState() {
        State next = currentState();
        if (next.sameAs(lastState)) {
            return;
        }
        lastState = next;
        CACHE.clear();
        failed = false;
        revision++;
    }

    private static State currentState() {
        boolean loaded = neiLoaded();
        if (!loaded) {
            return new State(false, false, null, -1, -1, -1, 0L);
        }
        boolean listFinished = false;
        Object list = null;
        int listSize = -1;
        Class<?> itemList = classFor(ITEM_LIST_CLASS);
        if (itemList != null) {
            Object finished = readStatic(itemList, "loadFinished");
            if (finished == null) {
                finished = readStatic(itemList, "loaded");
            }
            listFinished = Boolean.TRUE.equals(finished);
            list = readStatic(itemList, "items");
            listSize = sizeOf(list);
        }
        int hiddenSize = -1;
        int ruleSize = -1;
        Class<?> itemInfo = classFor(ITEM_INFO_CLASS);
        if (itemInfo != null) {
            hiddenSize = sizeOf(readStatic(itemInfo, "hiddenItems"));
            Object rules = readStatic(itemInfo, "hiddenItemsRules");
            if (rules != null) {
                ruleSize = sizeOf(readField(rules, "filters"));
            }
        }
        return new State(true, listFinished, list, listSize, hiddenSize, ruleSize, configStamp());
    }

    private static boolean neiLoaded() {
        Boolean override = availableOverride;
        if (override != null) {
            return override.booleanValue();
        }
        try {
            return NeiSearch.available();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static long configStamp() {
        long stamp = 1L;
        try {
            Class<?> configClass = classFor(CLIENT_CONFIG_CLASS);
            if (configClass == null) {
                return stamp;
            }
            Object global = readStatic(configClass, "global");
            Object config = readField(global, "config");
            Object file = readField(config, "file");
            File configFile = file instanceof File ? (File) file : null;
            Object dir = readStatic(configClass, "configDir");
            if (configFile == null && dir instanceof File) {
                configFile = new File((File) dir, "client.cfg");
            }
            stamp = mix(stamp, fileStamp(configFile));
            if (dir instanceof File) {
                stamp = mix(stamp, fileStamp(new File((File) dir, HIDDEN_ITEMS_FILE)));
            }
        } catch (Throwable ignored) {
            // An unknown NEI layout only loses the extra settings-change signal.
        }
        return stamp;
    }

    private static long fileStamp(File file) {
        if (file == null) {
            return 0L;
        }
        try {
            long modified = file.lastModified();
            long length = file.isFile() ? file.length() : -1L;
            return mix(mix(17L, modified), length);
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static long mix(long current, long value) {
        return current * 1099511628211L + value;
    }

    private static Class<?> classFor(String name) {
        Object cached = CLASSES.get(name);
        if (cached == null) {
            Class<?> found = null;
            try {
                found = Class.forName(name, false, NeiHidden.class.getClassLoader());
            } catch (Throwable ignored) {
                // NEI is not present on this class path.
            }
            Object value = found == null ? MISSING : found;
            Object raced = CLASSES.putIfAbsent(name, value);
            cached = raced == null ? value : raced;
        }
        return cached instanceof Class ? (Class<?>) cached : null;
    }

    private static Field fieldFor(Class<?> type, String name) {
        String key = type.getName() + '#' + name;
        Object cached = FIELDS.get(key);
        if (cached == null) {
            Field found = null;
            try {
                found = type.getDeclaredField(name);
                try {
                    found.setAccessible(true);
                } catch (Throwable ignored) {
                    // Public fields still work without overriding access.
                }
            } catch (Throwable declaredMissing) {
                try {
                    found = type.getField(name);
                } catch (Throwable ignored) {
                    found = null;
                }
            }
            Object value = found == null ? MISSING : found;
            Object raced = FIELDS.putIfAbsent(key, value);
            cached = raced == null ? value : raced;
        }
        return cached instanceof Field ? (Field) cached : null;
    }

    private static Object readStatic(Class<?> type, String name) {
        Field field = fieldFor(type, name);
        if (field == null) {
            return null;
        }
        try {
            return field.get(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object readField(Object target, String name) {
        if (target == null) {
            return null;
        }
        Field field = fieldFor(target.getClass(), name);
        if (field == null) {
            return null;
        }
        try {
            return field.get(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int sizeOf(Object value) {
        try {
            if (value instanceof Collection) {
                return ((Collection<?>) value).size();
            }
            if (value instanceof Map) {
                return ((Map<?, ?>) value).size();
            }
        } catch (Throwable ignored) {
            // A broken NEI collection counts as unknown.
        }
        return -1;
    }

    /** Clears cached answers and resolution state; used by tests. */
    static void clear() {
        CACHE.clear();
        CLASSES.clear();
        FIELDS.clear();
        lastState = null;
        failed = false;
        warned = false;
        revision = 0;
        hiddenMethod = null;
        methodSearched = false;
    }

    /** Test seam to exercise the NEI bridge without a running mod loader. */
    static void setAvailableForTesting(Boolean loaded) {
        availableOverride = loaded;
        clear();
    }
}
