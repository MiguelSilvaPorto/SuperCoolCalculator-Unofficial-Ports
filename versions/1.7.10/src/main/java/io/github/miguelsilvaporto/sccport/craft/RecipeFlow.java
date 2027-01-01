/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Per-recipe flow options of the own-recipe editor, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/CustomRecipe.java (CustomRecipe.Options and CustomRecipe.Route)
 * and network/CustomRouting.java limits. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.craft;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Flow and target options of one recipe: destination/slot/wave of each ingredient, fluid
 * destinations, wave timing, redstone gates, minimum energy, per-recipe batch, priority,
 * cycle time, display name and icon. All values are clamped on construction and on decode, so
 * a forged payload can never set anything outside the original limits.
 */
public final class RecipeFlow {

    public static final int MAX_INPUTS = 18;
    public static final int MAX_FLUIDS = 2;
    public static final int MAX_PORTS = 16;
    public static final int MAX_WAVES = 4;
    public static final int MAX_SLOT = 255;
    public static final int MAX_DELAY = 12000;
    public static final int MAX_MAX_WAIT = 3600;
    public static final int MAX_ENERGY = 2000000000;
    public static final int MAX_BATCH = 64;
    public static final int MAX_PRIORITY = 9;
    public static final int MAX_NAME = 32;

    public static final int TARGET_MACHINE = 0;
    public static final int TARGET_SPREAD = -1;

    public static final int RS_OUT_NONE = 0;
    public static final int RS_OUT_PULSE = 1;
    public static final int RS_OUT_HOLD = 2;
    public static final int RS_IN_IGNORE = 0;
    public static final int RS_IN_HIGH = 1;
    public static final int RS_IN_LOW = 2;

    /** One ingredient route: target 0 = machine, -1 = spread, 1..16 = linked port. */
    public static final class Route {

        public static final Route DEFAULT = new Route(0, -1, 0);

        private final int target;
        private final int slot;
        private final int wave;

        public Route(int target, int slot, int wave) {
            this.target = target < TARGET_SPREAD ? TARGET_MACHINE : Math.min(target, MAX_PORTS);
            this.slot = Math.max(-1, Math.min(MAX_SLOT, slot));
            this.wave = Math.max(0, Math.min(MAX_WAVES - 1, wave));
        }

        public int target() {
            return target;
        }

        public int slot() {
            return slot;
        }

        public int wave() {
            return wave;
        }

        public boolean isDefault() {
            return target == TARGET_MACHINE && slot < 0 && wave == 0;
        }

        public Route withTarget(int value) {
            return new Route(value, slot, wave);
        }

        public Route withSlot(int value) {
            return new Route(target, value, wave);
        }

        public Route withWave(int value) {
            return new Route(target, slot, value);
        }

        public String encode() {
            return (target == TARGET_SPREAD ? "s" : String.valueOf(target)) + ":"
                + (slot < 0 ? "" : String.valueOf(slot))
                + ":"
                + wave;
        }

        public static Route decode(String text) {
            String[] parts = text == null ? new String[0] : text.split(":", -1);
            int target = parts.length > 0 && "s".equals(parts[0]) ? TARGET_SPREAD
                : (parts.length > 0 ? parseInt(parts[0]) : 0);
            int slot = parts.length > 1 && !parts[1].isEmpty() ? parseInt(parts[1]) : -1;
            int wave = parts.length > 2 ? parseInt(parts[2]) : 0;
            return new Route(target, slot, wave);
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Route)) {
                return false;
            }
            Route route = (Route) other;
            return target == route.target && slot == route.slot && wave == route.wave;
        }

        @Override
        public int hashCode() {
            return (target * 31 + slot) * 31 + wave;
        }

        @Override
        public String toString() {
            return encode();
        }
    }

    public static final RecipeFlow NONE = new RecipeFlow(
        Collections.<Route>emptyList(),
        Collections.<Integer>emptyList(),
        0,
        false,
        0,
        0,
        RS_OUT_NONE,
        RS_IN_IGNORE,
        0,
        0,
        0,
        0,
        "",
        null);

    private final List<Route> routes;
    private final List<Integer> fluidTargets;
    private final int waveDelay;
    private final boolean waitEmpty;
    private final int maxWait;
    private final int resultFrom;
    private final int redstoneOut;
    private final int redstoneIn;
    private final int energy;
    private final int batch;
    private final int priority;
    private final int cycle;
    private final String name;
    private final ItemKey icon;

    public RecipeFlow(List<Route> routes, List<Integer> fluidTargets, int waveDelay, boolean waitEmpty, int maxWait,
        int resultFrom, int redstoneOut, int redstoneIn, int energy, int batch, int priority, int cycle, String name,
        ItemKey icon) {
        List<Route> routeCopy = new ArrayList<Route>();
        if (routes != null) {
            for (Route route : routes) {
                if (routeCopy.size() >= MAX_INPUTS) {
                    break;
                }
                routeCopy.add(route == null ? Route.DEFAULT : route);
            }
        }
        while (!routeCopy.isEmpty() && routeCopy.get(routeCopy.size() - 1)
            .isDefault()) {
            routeCopy.remove(routeCopy.size() - 1);
        }
        this.routes = Collections.unmodifiableList(routeCopy);
        List<Integer> fluidCopy = new ArrayList<Integer>();
        if (fluidTargets != null) {
            for (Integer value : fluidTargets) {
                if (fluidCopy.size() >= MAX_FLUIDS) {
                    break;
                }
                fluidCopy.add(Integer.valueOf(value == null ? 0 : Math.max(0, Math.min(MAX_PORTS, value.intValue()))));
            }
        }
        while (!fluidCopy.isEmpty() && fluidCopy.get(fluidCopy.size() - 1)
            .intValue() == 0) {
            fluidCopy.remove(fluidCopy.size() - 1);
        }
        this.fluidTargets = Collections.unmodifiableList(fluidCopy);
        this.waveDelay = clamp(waveDelay, 0, MAX_DELAY);
        this.waitEmpty = waitEmpty;
        this.maxWait = clamp(maxWait, 0, MAX_MAX_WAIT);
        this.resultFrom = clamp(resultFrom, 0, MAX_PORTS);
        this.redstoneOut = clamp(redstoneOut, RS_OUT_NONE, RS_OUT_HOLD);
        this.redstoneIn = clamp(redstoneIn, RS_IN_IGNORE, RS_IN_LOW);
        this.energy = clamp(energy, 0, MAX_ENERGY);
        this.batch = clamp(batch, 0, MAX_BATCH);
        this.priority = clamp(priority, -MAX_PRIORITY, MAX_PRIORITY);
        this.cycle = clamp(cycle, 0, MAX_DELAY);
        this.name = cleanName(name);
        this.icon = icon;
    }

    private static String cleanName(String value) {
        if (value == null) {
            return "";
        }
        String cleaned = value.replace('\t', ' ')
            .replace('\n', ' ')
            .replace('\r', ' ');
        return cleaned.length() > MAX_NAME ? cleaned.substring(0, MAX_NAME) : cleaned;
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }

    public Route route(int index) {
        return index >= 0 && index < routes.size() ? routes.get(index) : Route.DEFAULT;
    }

    public int fluidTarget(int index) {
        return index >= 0 && index < fluidTargets.size() ? fluidTargets.get(index)
            .intValue() : 0;
    }

    public List<Route> routes() {
        return routes;
    }

    public List<Integer> fluidTargets() {
        return fluidTargets;
    }

    public int waveDelay() {
        return waveDelay;
    }

    public boolean waitEmpty() {
        return waitEmpty;
    }

    public int maxWait() {
        return maxWait;
    }

    public int resultFrom() {
        return resultFrom;
    }

    public int redstoneOut() {
        return redstoneOut;
    }

    public int redstoneIn() {
        return redstoneIn;
    }

    public int energy() {
        return energy;
    }

    public int batch() {
        return batch;
    }

    public int priority() {
        return priority;
    }

    public int cycle() {
        return cycle;
    }

    public String name() {
        return name;
    }

    public ItemKey icon() {
        return icon;
    }

    public boolean waves() {
        for (Route route : routes) {
            if (route.wave() > 0) {
                return true;
            }
        }
        return false;
    }

    public int lastWave() {
        int last = 0;
        for (Route route : routes) {
            last = Math.max(last, route.wave());
        }
        return last;
    }

    public boolean hasSpread() {
        for (Route route : routes) {
            if (route.target() == TARGET_SPREAD) {
                return true;
            }
        }
        return false;
    }

    /** True when any option changes what the calculator does when it places ingredients. */
    public boolean routed() {
        if (!routes.isEmpty() || !fluidTargets.isEmpty()) {
            return true;
        }
        return resultFrom != 0 || redstoneOut != 0
            || redstoneIn != 0
            || energy != 0
            || batch != 0
            || cycle != 0
            || waveDelay != 0
            || waitEmpty;
    }

    public boolean isDefault() {
        return !routed() && priority == 0 && name.isEmpty() && icon == null && maxWait == 0;
    }

    /** True when only one set at a time may run (spread, waves, redstone out or cycle). */
    public boolean locks() {
        return routed() && (hasSpread() || waves() || redstoneOut != 0 || cycle > 0);
    }

    /**
     * Batch this recipe asks for: its own batch when set, otherwise 1 when the flow needs one
     * set at a time, otherwise 0 meaning the calculator's batch setting.
     */
    public int batchCap() {
        if (batch > 0) {
            return batch;
        }
        if (waves() || hasSpread() || redstoneOut != 0 || cycle > 0) {
            return 1;
        }
        return 0;
    }

    /** Keeps only the routes of the inputs that remain after decoding, as the original remap does. */
    public RecipeFlow remap(List<Integer> inputIndices, List<Integer> fluidIndices) {
        List<Route> newRoutes = new ArrayList<Route>();
        if (inputIndices != null) {
            for (Integer index : inputIndices) {
                newRoutes.add(index == null ? Route.DEFAULT : route(index.intValue()));
            }
        }
        List<Integer> newFluidTargets = new ArrayList<Integer>();
        if (fluidIndices != null) {
            for (Integer index : fluidIndices) {
                newFluidTargets.add(Integer.valueOf(index == null ? 0 : fluidTarget(index.intValue())));
            }
        }
        return new RecipeFlow(
            newRoutes,
            newFluidTargets,
            waveDelay,
            waitEmpty,
            maxWait,
            resultFrom,
            redstoneOut,
            redstoneIn,
            energy,
            batch,
            priority,
            cycle,
            name,
            icon);
    }

    // ---------------------------------------------------------------------------------------------
    // Text encoding (identity and compact storage)
    // ---------------------------------------------------------------------------------------------

    public String encode() {
        if (isDefault()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        if (!routes.isEmpty()) {
            StringBuilder routesText = new StringBuilder();
            for (int i = 0; i < routes.size(); i++) {
                if (i > 0) {
                    routesText.append('/');
                }
                routesText.append(
                    routes.get(i)
                        .encode());
            }
            put(out, "t", routesText.toString());
        }
        if (!fluidTargets.isEmpty()) {
            StringBuilder fluidText = new StringBuilder();
            for (int i = 0; i < fluidTargets.size(); i++) {
                if (i > 0) {
                    fluidText.append('/');
                }
                fluidText.append(fluidTargets.get(i));
            }
            put(out, "f", fluidText.toString());
        }
        if (waveDelay != 0) {
            put(out, "d", String.valueOf(waveDelay));
        }
        if (waitEmpty) {
            put(out, "e", "1");
        }
        if (maxWait != 0) {
            put(out, "m", String.valueOf(maxWait));
        }
        if (resultFrom != 0) {
            put(out, "o", String.valueOf(resultFrom));
        }
        if (redstoneOut != 0) {
            put(out, "ro", String.valueOf(redstoneOut));
        }
        if (redstoneIn != 0) {
            put(out, "ri", String.valueOf(redstoneIn));
        }
        if (energy != 0) {
            put(out, "en", String.valueOf(energy));
        }
        if (batch != 0) {
            put(out, "b", String.valueOf(batch));
        }
        if (priority != 0) {
            put(out, "p", String.valueOf(priority));
        }
        if (cycle != 0) {
            put(out, "c", String.valueOf(cycle));
        }
        if (!name.isEmpty()) {
            put(out, "n", escape(name));
        }
        if (icon != null) {
            put(out, "i", escape(encodeIcon(icon)));
        }
        return out.toString();
    }

    public static RecipeFlow decode(String text) {
        if (text == null || text.trim()
            .isEmpty()) {
            return NONE;
        }
        List<Route> routes = new ArrayList<Route>();
        List<Integer> fluidTargets = new ArrayList<Integer>();
        int waveDelay = 0;
        boolean waitEmpty = false;
        int maxWait = 0;
        int resultFrom = 0;
        int redstoneOut = 0;
        int redstoneIn = 0;
        int energy = 0;
        int batch = 0;
        int priority = 0;
        int cycle = 0;
        String name = "";
        ItemKey icon = null;
        for (String entry : text.split(";")) {
            int equals = entry.indexOf('=');
            if (equals <= 0) {
                continue;
            }
            String key = entry.substring(0, equals);
            String value = entry.substring(equals + 1);
            if ("t".equals(key)) {
                for (String one : value.split("/")) {
                    if (routes.size() >= MAX_INPUTS) {
                        break;
                    }
                    routes.add(Route.decode(one));
                }
            } else if ("f".equals(key)) {
                for (String one : value.split("/")) {
                    if (fluidTargets.size() >= MAX_FLUIDS) {
                        break;
                    }
                    fluidTargets.add(Integer.valueOf(parseInt(one)));
                }
            } else if ("d".equals(key)) {
                waveDelay = parseInt(value);
            } else if ("e".equals(key)) {
                waitEmpty = "1".equals(value);
            } else if ("m".equals(key)) {
                maxWait = parseInt(value);
            } else if ("o".equals(key)) {
                resultFrom = parseInt(value);
            } else if ("ro".equals(key)) {
                redstoneOut = parseInt(value);
            } else if ("ri".equals(key)) {
                redstoneIn = parseInt(value);
            } else if ("en".equals(key)) {
                energy = parseInt(value);
            } else if ("b".equals(key)) {
                batch = parseInt(value);
            } else if ("p".equals(key)) {
                priority = parseInt(value);
            } else if ("c".equals(key)) {
                cycle = parseInt(value);
            } else if ("n".equals(key)) {
                name = unescape(value);
            } else if ("i".equals(key)) {
                icon = decodeIcon(unescape(value));
            }
        }
        return new RecipeFlow(
            routes,
            fluidTargets,
            waveDelay,
            waitEmpty,
            maxWait,
            resultFrom,
            redstoneOut,
            redstoneIn,
            energy,
            batch,
            priority,
            cycle,
            name,
            icon);
    }

    private static void put(StringBuilder out, String key, String value) {
        if (out.length() > 0) {
            out.append(';');
        }
        out.append(key)
            .append('=')
            .append(value);
    }

    private static int parseInt(String text) {
        if (text == null) {
            return 0;
        }
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static String escape(String text) {
        try {
            return URLEncoder.encode(text == null ? "" : text, "UTF-8");
        } catch (UnsupportedEncodingException impossible) {
            return text == null ? "" : text;
        }
    }

    private static String unescape(String text) {
        try {
            return URLDecoder.decode(text == null ? "" : text, "UTF-8");
        } catch (IllegalArgumentException bad) {
            return "";
        } catch (UnsupportedEncodingException impossible) {
            return text == null ? "" : text;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // NBT
    // ---------------------------------------------------------------------------------------------

    public NBTTagCompound writeToNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        if (isDefault()) {
            return tag;
        }
        NBTTagList routeList = new NBTTagList();
        for (Route route : routes) {
            NBTTagCompound one = new NBTTagCompound();
            one.setInteger("t", route.target());
            one.setInteger("s", route.slot());
            one.setInteger("w", route.wave());
            routeList.appendTag(one);
        }
        if (routeList.tagCount() > 0) {
            tag.setTag("routes", routeList);
        }
        if (!fluidTargets.isEmpty()) {
            NBTTagList fluidList = new NBTTagList();
            for (Integer value : fluidTargets) {
                NBTTagCompound one = new NBTTagCompound();
                one.setInteger("v", value == null ? 0 : value.intValue());
                fluidList.appendTag(one);
            }
            tag.setTag("fluidTargets", fluidList);
        }
        if (waveDelay != 0) {
            tag.setInteger("waveDelay", waveDelay);
        }
        if (waitEmpty) {
            tag.setBoolean("waitEmpty", true);
        }
        if (maxWait != 0) {
            tag.setInteger("maxWait", maxWait);
        }
        if (resultFrom != 0) {
            tag.setInteger("resultFrom", resultFrom);
        }
        if (redstoneOut != 0) {
            tag.setInteger("redstoneOut", redstoneOut);
        }
        if (redstoneIn != 0) {
            tag.setInteger("redstoneIn", redstoneIn);
        }
        if (energy != 0) {
            tag.setInteger("energy", energy);
        }
        if (batch != 0) {
            tag.setInteger("batch", batch);
        }
        if (priority != 0) {
            tag.setInteger("priority", priority);
        }
        if (cycle != 0) {
            tag.setInteger("cycle", cycle);
        }
        if (!name.isEmpty()) {
            tag.setString("name", name);
        }
        if (icon != null) {
            tag.setString("icon", encodeIcon(icon));
        }
        return tag;
    }

    public static RecipeFlow readFromNBT(NBTTagCompound tag) {
        if (tag == null || tag.hasNoTags()) {
            return NONE;
        }
        List<Route> routes = new ArrayList<Route>();
        if (tag.hasKey("routes", 9)) {
            NBTTagList list = tag.getTagList("routes", 10);
            for (int i = 0; i < list.tagCount() && routes.size() < MAX_INPUTS; i++) {
                NBTTagCompound one = list.getCompoundTagAt(i);
                if (one == null) {
                    routes.add(Route.DEFAULT);
                    continue;
                }
                routes.add(new Route(one.getInteger("t"), one.getInteger("s"), one.getInteger("w")));
            }
        }
        List<Integer> fluidTargets = new ArrayList<Integer>();
        if (tag.hasKey("fluidTargets", 9)) {
            NBTTagList list = tag.getTagList("fluidTargets", 10);
            for (int i = 0; i < list.tagCount() && fluidTargets.size() < MAX_FLUIDS; i++) {
                NBTTagCompound one = list.getCompoundTagAt(i);
                fluidTargets.add(Integer.valueOf(one == null ? 0 : one.getInteger("v")));
            }
        }
        return new RecipeFlow(
            routes,
            fluidTargets,
            tag.getInteger("waveDelay"),
            tag.getBoolean("waitEmpty"),
            tag.getInteger("maxWait"),
            tag.getInteger("resultFrom"),
            tag.getInteger("redstoneOut"),
            tag.getInteger("redstoneIn"),
            tag.getInteger("energy"),
            tag.getInteger("batch"),
            tag.getInteger("priority"),
            tag.getInteger("cycle"),
            tag.getString("name"),
            tag.hasKey("icon", 8) ? decodeIcon(tag.getString("icon")) : null);
    }

    private static String encodeIcon(ItemKey key) {
        if (key == null) {
            return "";
        }
        try {
            ItemStack stack = key.toStack(1);
            if (stack != null) {
                stack.stackSize = 1;
                String name = itemName(key.getItem());
                return (name == null ? "" : name) + ":" + key.getDamage() + ":" + encodeTag(stack);
            }
        } catch (Throwable ignored) {
            // fall through to the plain item name
        }
        return "";
    }

    private static String itemName(Item item) {
        if (item == null || Item.itemRegistry == null) {
            return null;
        }
        String name = Item.itemRegistry.getNameForObject(item);
        if (name != null) {
            return name;
        }
        try {
            for (Object key : Item.itemRegistry.getKeys()) {
                if (Item.itemRegistry.getObject(String.valueOf(key)) == item) {
                    return String.valueOf(key);
                }
            }
        } catch (Throwable ignored) {
            // unregistered test item without a name map
        }
        return null;
    }

    private static String encodeTag(ItemStack stack) {
        if (stack.stackTagCompound == null) {
            return "";
        }
        try {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            net.minecraft.nbt.CompressedStreamTools.writeCompressed(stack.stackTagCompound, bytes);
            return java.util.Base64.getEncoder()
                .encodeToString(bytes.toByteArray());
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static ItemKey decodeIcon(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        int last = text.lastIndexOf(':');
        if (last <= 0) {
            return null;
        }
        int previous = text.lastIndexOf(':', last - 1);
        String name;
        int damage;
        String tagText = "";
        try {
            if (previous > 0) {
                name = text.substring(0, previous);
                damage = Integer.parseInt(text.substring(previous + 1, last));
                tagText = text.substring(last + 1);
            } else {
                name = text.substring(0, last);
                damage = Integer.parseInt(text.substring(last + 1));
            }
        } catch (NumberFormatException ignored) {
            return null;
        }
        if (name.isEmpty()) {
            return null;
        }
        try {
            Object item = Item.itemRegistry == null ? null : Item.itemRegistry.getObject(name);
            if (!(item instanceof Item)) {
                return null;
            }
            ItemStack stack = new ItemStack((Item) item, 1, Math.max(0, damage));
            if (!tagText.isEmpty()) {
                byte[] bytes = java.util.Base64.getDecoder()
                    .decode(tagText);
                if (bytes != null && bytes.length > 0 && bytes.length <= 8192) {
                    stack.stackTagCompound = net.minecraft.nbt.CompressedStreamTools
                        .readCompressed(new java.io.ByteArrayInputStream(bytes));
                }
            }
            return ItemKey.of(stack);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof RecipeFlow)) {
            return false;
        }
        RecipeFlow flow = (RecipeFlow) other;
        return waveDelay == flow.waveDelay && waitEmpty == flow.waitEmpty
            && maxWait == flow.maxWait
            && resultFrom == flow.resultFrom
            && redstoneOut == flow.redstoneOut
            && redstoneIn == flow.redstoneIn
            && energy == flow.energy
            && batch == flow.batch
            && priority == flow.priority
            && cycle == flow.cycle
            && routes.equals(flow.routes)
            && fluidTargets.equals(flow.fluidTargets)
            && name.equals(flow.name)
            && (icon == null ? flow.icon == null : icon.equals(flow.icon));
    }

    @Override
    public int hashCode() {
        int result = routes.hashCode();
        result = 31 * result + fluidTargets.hashCode();
        result = 31 * result + waveDelay;
        result = 31 * result + (waitEmpty ? 1 : 0);
        result = 31 * result + maxWait;
        result = 31 * result + resultFrom;
        result = 31 * result + redstoneOut;
        result = 31 * result + redstoneIn;
        result = 31 * result + energy;
        result = 31 * result + batch;
        result = 31 * result + priority;
        result = 31 * result + cycle;
        result = 31 * result + name.hashCode();
        result = 31 * result + (icon == null ? 0 : icon.hashCode());
        return result;
    }

    @Override
    public String toString() {
        return encode();
    }
}
