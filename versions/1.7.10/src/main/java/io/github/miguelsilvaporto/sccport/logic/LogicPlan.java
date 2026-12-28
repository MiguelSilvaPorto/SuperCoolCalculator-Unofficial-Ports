/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Logic Calculator plan model, text format, validation, routes, share codes and missing-mod
 * scan, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/LogicPlan.java.
 * 1.7.10 uses ItemKey/LogicItemKey instead of StackKey and plain strings for route items.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

import net.minecraft.item.Item;
import net.minecraftforge.fluids.FluidRegistry;

/**
 * One plan: up to 96 nodes and 256 links. All parsing limits the original enforced are kept:
 * 96 nodes, 256 links, 98,304 text characters, 16 route entries, 9 own-recipe inputs, 120
 * message characters, 20,000 coordinate units, 300 note characters, 32 channel/player-name
 * characters, 1200 blink ticks, 64 player range, 1024 surplus rate per half second.
 */
public final class LogicPlan {

    public static final String HEADER = "SCCLOGIC1";
    public static final int MAX_NODES = 96;
    public static final int MAX_LINKS = 256;
    public static final int MAX_TEXT = 98304;
    public static final int MAX_ROUTE_ENTRIES = 16;
    public static final int MAX_OWN_INPUTS = 9;
    public static final int MAX_MESSAGE = 120;
    public static final int MAX_COORD = 20000;
    public static final int MAX_NOTE = 300;
    public static final int MAX_CHANNEL = 32;
    public static final int MAX_BLINK = 1200;
    public static final int MAX_RANGE = 64;
    public static final int MAX_RATE = 1024;
    public static final String SHARE_PREFIX = "SCC-LOGIC:";
    private static final String[] NONE = new String[0];
    private static final Map<String, Type> TYPES = new LinkedHashMap<String, Type>();
    public static final String[] COMPARE_OPS = { "<", "<=", "=", ">=", ">", "!=" };
    public static final String[] MATH_OPS = { "+", "-", "*", "/", "min", "max" };
    public static final String[] SIDES = { "all", "down", "up", "north", "south", "west", "east" };
    public static final String[] TARGET_SIDES = { "down", "up", "north", "south", "west", "east" };
    public final List<Node> nodes = new ArrayList<Node>();
    public final List<Link> links = new ArrayList<Link>();

    private static void type(String id, Kind kind, String[] ins, String[] outs, boolean memory, String... params) {
        TYPES.put(id, new Type(id, kind, ins, outs, params, memory));
    }

    private static String[] p(String... values) {
        return values;
    }

    public static Collection<Type> types() {
        return TYPES.values();
    }

    public static Type type(String id) {
        return id == null ? null : TYPES.get(id);
    }

    public static String portKind(String type, String port, boolean out) {
        if ("route".equals(port)) {
            return "route";
        }
        if (out) {
            switch (type == null ? "" : type) {
                case "compare":
                case "and":
                case "or":
                case "xor":
                case "not":
                case "edge":
                case "latch":
                case "blink":
                case "daytime":
                case "clock":
                case "jobend":
                case "order":
                case "calc":
                    return "bool";
                default:
                    return "num";
            }
        }
        switch (port == null ? "" : port) {
            case "on":
            case "set":
            case "reset":
                return "bool";
            case "a":
            case "b":
                if ("and".equals(type) || "or".equals(type) || "xor".equals(type)) {
                    return "bool";
                }
                return "num";
            case "in":
                if ("not".equals(type) || "edge".equals(type) || "counter".equals(type)) {
                    return "bool";
                }
                return "num";
            default:
                return "num";
        }
    }

    public static boolean boolOut(Node node) {
        if (node == null) {
            return false;
        }
        if ("machine".equals(node.type)) {
            return !"fill".equals(node.param("what"));
        }
        if ("player".equals(node.type)) {
            return !node.param("name")
                .trim()
                .isEmpty();
        }
        return "bool".equals(portKind(node.type, "out", true));
    }

    public Node node(int id) {
        for (Node node : nodes) {
            if (node.id == id) {
                return node;
            }
        }
        return null;
    }

    public Link into(int nodeId, int in) {
        for (Link link : links) {
            if (link.to() == nodeId && link.in() == in) {
                return link;
            }
        }
        return null;
    }

    public int nextId() {
        int max = 0;
        for (Node node : nodes) {
            max = Math.max(max, node.id);
        }
        return max + 1;
    }

    public LogicPlan copy() {
        LogicPlan copy = new LogicPlan();
        for (Node node : nodes) {
            copy.nodes.add(node.copy());
        }
        copy.links.addAll(links);
        return copy;
    }

    public static long parseNum(String text) {
        if (text == null || text.trim()
            .isEmpty()) {
            return 0L;
        }
        try {
            return Long.parseLong(text.trim());
        } catch (NumberFormatException exception) {
            return 0L;
        }
    }

    public String encode() {
        StringBuilder out = new StringBuilder(64 + nodes.size() * 48);
        out.append(HEADER)
            .append('\n');
        for (Node node : nodes) {
            out.append("N ")
                .append(node.id)
                .append(' ')
                .append(node.type)
                .append(' ')
                .append(node.x)
                .append(' ')
                .append(node.y)
                .append(' ');
            boolean first = true;
            for (Map.Entry<String, String> entry : node.params.entrySet()) {
                if (!first) {
                    out.append(';');
                }
                first = false;
                out.append(esc(entry.getKey()))
                    .append('=')
                    .append(esc(entry.getValue()));
            }
            out.append('\n');
        }
        for (Link link : links) {
            out.append("L ")
                .append(link.from())
                .append(' ')
                .append(link.out())
                .append(' ')
                .append(link.to())
                .append(' ')
                .append(link.in())
                .append('\n');
        }
        return out.toString();
    }

    public static LogicPlan decode(String text) {
        if (text == null || text.length() > MAX_TEXT) {
            return null;
        }
        String[] lines = text.replace("\r", "")
            .split("\n", -1);
        int start = 0;
        while (start < lines.length && (lines[start].trim()
            .isEmpty()
            || lines[start].trim()
                .startsWith("#"))) {
            start++;
        }
        if (start >= lines.length || !lines[start].trim()
            .equals(HEADER)) {
            return null;
        }
        LogicPlan plan = new LogicPlan();
        try {
            for (int i = start + 1; i < lines.length; i++) {
                String line = lines[i].trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                if (line.startsWith("N ")) {
                    String[] fields = line.split(" ", 6);
                    if (fields.length < 5) {
                        return null;
                    }
                    Node node = new Node(
                        Integer.parseInt(fields[1]),
                        fields[2],
                        Integer.parseInt(fields[3]),
                        Integer.parseInt(fields[4]));
                    if (fields.length == 6 && !fields[5].isEmpty()) {
                        for (String pair : fields[5].split(";")) {
                            int eq = pair.indexOf('=');
                            if (eq > 0) {
                                node.params.put(unesc(pair.substring(0, eq)), unesc(pair.substring(eq + 1)));
                            }
                        }
                    }
                    plan.nodes.add(node);
                    if (plan.nodes.size() > MAX_NODES) {
                        return null;
                    }
                } else if (line.startsWith("L ")) {
                    String[] fields = line.split(" ");
                    if (fields.length < 5) {
                        return null;
                    }
                    plan.links.add(
                        new Link(
                            Integer.parseInt(fields[1]),
                            Integer.parseInt(fields[2]),
                            Integer.parseInt(fields[3]),
                            Integer.parseInt(fields[4])));
                    if (plan.links.size() > MAX_LINKS) {
                        return null;
                    }
                }
            }
            return plan;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    public static String esc(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(text.length() + 8);
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch != '%' && ch != ';'
                && ch != '='
                && ch != ' '
                && ch != '\n'
                && ch != '\r'
                && ch != '\t'
                && ch >= ' ') {
                out.append(ch);
            } else {
                String hex = Integer.toHexString(ch & 255)
                    .toUpperCase();
                out.append('%');
                if (hex.length() < 2) {
                    out.append('0');
                }
                out.append(hex);
            }
        }
        return out.toString();
    }

    public static String unesc(String text) {
        if (text == null || text.indexOf('%') < 0) {
            return text == null ? "" : text;
        }
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '%' && i + 2 < text.length()) {
                try {
                    out.append((char) Integer.parseInt(text.substring(i + 1, i + 3), 16));
                    i += 2;
                    continue;
                } catch (RuntimeException ignored) {
                    // Not an escape: keep the percent sign.
                }
            }
            out.append(ch);
        }
        return out.toString();
    }

    public String validate() {
        if (nodes.size() > MAX_NODES) {
            return "nodes";
        }
        if (links.size() > MAX_LINKS) {
            return "links";
        }
        HashMap<Integer, Node> byId = new HashMap<Integer, Node>();
        for (Node node : nodes) {
            if (node.kind() == null) {
                return "type";
            }
            if (node.id <= 0 || node.id > 100000 || byId.put(Integer.valueOf(node.id), node) != null) {
                return "id";
            }
            if (node.x > MAX_COORD || node.x < -MAX_COORD || node.y > MAX_COORD || node.y < -MAX_COORD) {
                return "coord";
            }
            if (node.params.size() > 48) {
                return "params";
            }
            for (Map.Entry<String, String> entry : node.params.entrySet()) {
                String key = entry.getKey();
                String value = entry.getValue();
                if (key == null || value == null || key.length() > 16 || value.length() > 2048) {
                    return "params";
                }
            }
            if (node.param("text")
                .length() > MAX_MESSAGE) {
                return "params";
            }
            if (node.param("note")
                .length() > MAX_NOTE) {
                return "params";
            }
            if (node.param("channel")
                .length() > MAX_CHANNEL
                || node.param("name")
                    .length() > MAX_CHANNEL) {
                return "params";
            }
            if (!node.param("pos")
                .isEmpty() && parsePos(node.param("pos")) == null) {
                return "params";
            }
            if ("route".equals(node.type)) {
                long declared = node.num("n");
                if (declared < 0 || declared > MAX_ROUTE_ENTRIES || routeEntries(node).size() > MAX_ROUTE_ENTRIES) {
                    return "params";
                }
            }
        }
        HashSet<Long> inputs = new HashSet<Long>();
        for (Link link : links) {
            Node from = byId.get(Integer.valueOf(link.from()));
            Node to = byId.get(Integer.valueOf(link.to()));
            if (from == null || to == null || link.from() == link.to()) {
                return "link";
            }
            if (link.out() < 0 || link.out() >= from.kind()
                .outs().length) {
                return "link";
            }
            if (link.in() < 0 || link.in() >= to.kind()
                .ins().length) {
                return "link";
            }
            boolean fromRoute = from.kind()
                .kind() == Kind.ROUTE;
            boolean toRoute = "route".equals(
                to.kind()
                    .ins()[link.in()]);
            if (fromRoute != toRoute) {
                return "routelink";
            }
            long key = (long) link.to() << 8 | link.in();
            if (!inputs.add(Long.valueOf(key))) {
                return "double";
            }
        }
        return order() == null ? "cycle" : null;
    }

    public List<Node> order() {
        Map<Integer, Integer> indegree = new HashMap<Integer, Integer>();
        Map<Integer, List<Integer>> edges = new HashMap<Integer, List<Integer>>();
        for (Node node : nodes) {
            indegree.put(Integer.valueOf(node.id), Integer.valueOf(0));
        }
        for (Link link : links) {
            Node target = node(link.to());
            if (target != null && target.kind() != null
                && !target.kind()
                    .memory()
                && indegree.containsKey(Integer.valueOf(link.from()))) {
                Integer current = indegree.get(Integer.valueOf(link.to()));
                indegree
                    .put(Integer.valueOf(link.to()), Integer.valueOf((current == null ? 0 : current.intValue()) + 1));
                List<Integer> list = edges.get(Integer.valueOf(link.from()));
                if (list == null) {
                    list = new ArrayList<Integer>();
                    edges.put(Integer.valueOf(link.from()), list);
                }
                list.add(Integer.valueOf(link.to()));
            }
        }
        ArrayDeque<Integer> queue = new ArrayDeque<Integer>();
        for (Node node : nodes) {
            Integer degree = indegree.get(Integer.valueOf(node.id));
            if (degree != null && degree.intValue() == 0) {
                queue.add(Integer.valueOf(node.id));
            }
        }
        List<Node> result = new ArrayList<Node>(nodes.size());
        while (!queue.isEmpty()) {
            int id = queue.poll()
                .intValue();
            result.add(node(id));
            List<Integer> next = edges.get(Integer.valueOf(id));
            if (next == null) {
                continue;
            }
            for (Integer target : next) {
                Integer degree = indegree.get(target);
                int nextDegree = (degree == null ? 0 : degree.intValue()) - 1;
                indegree.put(target, Integer.valueOf(nextDegree));
                if (nextDegree == 0) {
                    queue.add(target);
                }
            }
        }
        return result.size() == nodes.size() ? result : null;
    }

    public boolean needsTicks() {
        for (Node node : nodes) {
            if ("blink".equals(node.type)) {
                return true;
            }
        }
        return false;
    }

    public static Vec3i parsePos(String text) {
        if (text == null || text.trim()
            .isEmpty()) {
            return null;
        }
        String[] parts = text.trim()
            .split(",");
        if (parts.length != 3) {
            return null;
        }
        try {
            int x = Integer.parseInt(parts[0].trim());
            int y = Integer.parseInt(parts[1].trim());
            int z = Integer.parseInt(parts[2].trim());
            if (Math.abs(x) > 30000000 || Math.abs(z) > 30000000 || Math.abs(y) > 4096) {
                return null;
            }
            return new Vec3i(x, y, z);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    public static String posText(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    public static String posText(Vec3i pos) {
        return pos == null ? "" : posText(pos.x, pos.y, pos.z);
    }

    /** Tiny immutable coordinate triple so common code does not depend on BlockPos. */
    public static final class Vec3i {

        public final int x;
        public final int y;
        public final int z;

        public Vec3i(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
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

        @Override
        public boolean equals(Object obj) {
            if (!(obj instanceof Vec3i)) {
                return false;
            }
            Vec3i other = (Vec3i) obj;
            return x == other.x && y == other.y && z == other.z;
        }

        @Override
        public int hashCode() {
            return (x * 31 + y) * 31 + z;
        }

        @Override
        public String toString() {
            return posText(x, y, z);
        }
    }

    public static String shareCode(String text) {
        byte[] data = (text == null ? "" : text).getBytes(StandardCharsets.UTF_8);
        Deflater deflater = new Deflater(9);
        deflater.setInput(data);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length / 2 + 16);
        CRC32 crc = new CRC32();
        crc.update(data);
        long value = crc.getValue();
        out.write((int) (value >>> 24) & 0xFF);
        out.write((int) (value >>> 16) & 0xFF);
        out.write((int) (value >>> 8) & 0xFF);
        out.write((int) value & 0xFF);
        byte[] buffer = new byte[4096];
        while (!deflater.finished()) {
            out.write(buffer, 0, deflater.deflate(buffer));
        }
        deflater.end();
        return SHARE_PREFIX + Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(out.toByteArray());
    }

    public static Unpacked unpack(String raw) {
        if (raw == null || raw.trim()
            .isEmpty()) {
            return new Unpacked(null, "empty");
        }
        String text = raw.trim();
        int start = text.indexOf(SHARE_PREFIX);
        if (start >= 0) {
            StringBuilder token = new StringBuilder();
            int from = start + SHARE_PREFIX.length();
            for (int i = from; i < text.length(); i++) {
                char ch = text.charAt(i);
                if (Character.isWhitespace(ch)) {
                    if (token.length() > 0) {
                        break;
                    }
                    continue;
                }
                if (ch >= 128 || !(Character.isLetterOrDigit(ch) || ch == '-' || ch == '_')) {
                    break;
                }
                token.append(ch);
            }
            if (token.length() > 196608) {
                return new Unpacked(null, "toolarge");
            }
            byte[] payload;
            try {
                payload = Base64.getUrlDecoder()
                    .decode(token.toString());
            } catch (IllegalArgumentException exception) {
                return new Unpacked(null, "damaged");
            }
            if (payload.length < 5) {
                return new Unpacked(null, "damaged");
            }
            long expected = (payload[0] & 255L) << 24 | (payload[1] & 255L) << 16
                | (payload[2] & 255L) << 8
                | payload[3] & 255L;
            Inflater inflater = new Inflater();
            inflater.setInput(payload, 4, payload.length - 4);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            try {
                while (!inflater.finished()) {
                    int read = inflater.inflate(buffer);
                    if (read == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
                        return new Unpacked(null, "damaged");
                    }
                    out.write(buffer, 0, read);
                    if (out.size() > MAX_TEXT) {
                        return new Unpacked(null, "toolarge");
                    }
                }
            } catch (DataFormatException exception) {
                return new Unpacked(null, "damaged");
            } finally {
                inflater.end();
            }
            byte[] decoded = out.toByteArray();
            CRC32 crc = new CRC32();
            crc.update(decoded);
            if (crc.getValue() != expected) {
                return new Unpacked(null, "damaged");
            }
            return new Unpacked(new String(decoded, StandardCharsets.UTF_8), null);
        }
        if (text.contains(HEADER)) {
            return text.length() > MAX_TEXT ? new Unpacked(null, "toolarge") : new Unpacked(text, null);
        }
        return new Unpacked(null, "notcode");
    }

    public static Map<String, Integer> missingMods(LogicPlan plan) {
        TreeMap<String, Integer> missing = new TreeMap<String, Integer>();
        if (plan == null) {
            return missing;
        }
        for (Node node : plan.nodes) {
            for (Map.Entry<String, String> entry : node.params.entrySet()) {
                String key = entry.getKey();
                String value = entry.getValue();
                if ("item".equals(key)) {
                    checkItem(value, missing);
                } else if (key.length() > 1 && key.charAt(0) == 'e' && Character.isDigit(key.charAt(1))) {
                    RouteEntry route = RouteEntry.decode(value);
                    if (route == null) {
                        for (String part : value.split("\t")) {
                            if (part.indexOf(':') > 0 && !part.startsWith("scc:logic") && !part.startsWith("fluid:")) {
                                checkItem(part, missing);
                            } else if (part.startsWith("fluid:")) {
                                checkFluid(part.substring("fluid:".length()), missing);
                            }
                        }
                    }
                }
            }
        }
        return missing;
    }

    private static void checkItem(String text, Map<String, Integer> missing) {
        if (text == null || text.isEmpty()) {
            return;
        }
        if (text.startsWith(LogicItemKey.FLUID_PREFIX)) {
            checkFluid(text.substring(LogicItemKey.FLUID_PREFIX.length()), missing);
            return;
        }
        int end = 0;
        while (end < text.length()) {
            char ch = text.charAt(end);
            if (ch >= 128
                || !(Character.isLetterOrDigit(ch) || ch == '_' || ch == ':' || ch == '.' || ch == '-' || ch == '/')) {
                break;
            }
            end++;
        }
        String name = text.substring(0, end);
        int colon = name.indexOf(':');
        if (colon <= 0) {
            return;
        }
        if (existsItem(name)) {
            return;
        }
        try {
            if (FluidRegistry.getFluid(name) != null) {
                return;
            }
        } catch (Throwable ignored) {
            // fall through
        }
        missing.merge(name.substring(0, colon), Integer.valueOf(1), (a, b) -> Integer.valueOf(a + b));
    }

    private static void checkFluid(String raw, Map<String, Integer> missing) {
        String name = raw;
        int pipe = name.indexOf('|');
        if (pipe >= 0) {
            name = name.substring(0, pipe);
        }
        if (name.isEmpty()) {
            return;
        }
        try {
            if (FluidRegistry.getFluid(name) != null) {
                return;
            }
        } catch (Throwable ignored) {
            // fall through
        }
        int colon = name.indexOf(':');
        if (colon > 0) {
            missing.merge(name.substring(0, colon), Integer.valueOf(1), (a, b) -> Integer.valueOf(a + b));
        }
    }

    private static boolean existsItem(String name) {
        try {
            Object object = Item.itemRegistry.getObject(name);
            return object instanceof Item;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Category checks of an own route entry in the 1.7.10 port. */
    public static boolean ownCategoryAllowed(String category) {
        if (category == null || category.isEmpty()) {
            return false;
        }
        if ("minecraft:crafting".equals(category) || category.startsWith("scc:extra")
            || category.startsWith("scc:custom")
            || category.startsWith("scc:logic")) {
            return false;
        }
        int colon = category.indexOf(':');
        if (colon <= 0 || colon == category.length() - 1) {
            return false;
        }
        for (int i = 0; i < category.length(); i++) {
            char ch = category.charAt(i);
            if (!(Character.isLetterOrDigit(ch) || ch == '_' || ch == ':' || ch == '.' || ch == '-' || ch == '/')) {
                return false;
            }
        }
        return true;
    }

    public static List<RouteEntry> routeEntries(Node node) {
        List<RouteEntry> result = new ArrayList<RouteEntry>();
        if (node == null) {
            return result;
        }
        int count = (int) Math.max(0L, Math.min(17L, node.num("n")));
        for (int i = 0; i < count; i++) {
            RouteEntry entry = RouteEntry.decode(node.params.get("e" + i));
            if (entry != null) {
                result.add(entry);
            }
        }
        return result;
    }

    public static void setRouteEntries(Node node, List<RouteEntry> entries) {
        if (node == null) {
            return;
        }
        List<String> remove = new ArrayList<String>();
        for (String key : node.params.keySet()) {
            if (key != null && key.startsWith("e") && key.length() > 1 && Character.isDigit(key.charAt(1))) {
                remove.add(key);
            }
        }
        node.params.keySet()
            .removeAll(remove);
        int count = Math.min(MAX_ROUTE_ENTRIES, entries == null ? 0 : entries.size());
        for (int i = 0; i < count; i++) {
            RouteEntry entry = entries.get(i);
            String encoded = entry == null ? null : entry.encode();
            if (encoded != null) {
                node.params.put("e" + i, encoded);
            }
        }
        node.params.put("n", Integer.toString(count));
    }

    public static String routeText(Node node) {
        StringBuilder out = new StringBuilder();
        int index = 0;
        for (RouteEntry entry : routeEntries(node)) {
            String text = entry.encode();
            if (entry.own() && text.startsWith("O\t")) {
                text = "O\tscc:logic/" + node.id + "/" + index + text.substring(1);
            }
            out.append(text)
                .append('\n');
            index++;
        }
        return out.toString();
    }

    public static boolean isOwnRecipeId(String id) {
        return id != null && id.startsWith("scc:logic/");
    }

    static {
        type("stock", Kind.SOURCE, NONE, p("out"), false, "item", "");
        type("onorder", Kind.SOURCE, NONE, p("out"), false, "item", "");
        type("power", Kind.SOURCE, NONE, p("out"), false);
        type("redstone", Kind.SOURCE, NONE, p("out"), false);
        type("clock", Kind.SOURCE, NONE, p("out"), false, "secs", "10");
        type("daytime", Kind.SOURCE, NONE, p("out"), false, "night", "0");
        type("const", Kind.SOURCE, NONE, p("out"), false, "value", "1");
        type("jobs", Kind.SOURCE, NONE, p("out"), false);
        type("machine", Kind.SOURCE, NONE, p("out"), false, "pos", "", "what", "idle");
        type("jobend", Kind.SOURCE, NONE, p("out"), false, "item", "", "what", "done");
        type("radio_rx", Kind.SOURCE, NONE, p("out"), false, "channel", "");
        type("player", Kind.SOURCE, NONE, p("out"), false, "name", "", "what", "online", "range", "16");
        type("compare", Kind.LOGIC, p("a", "b"), p("out"), false, "op", "<", "a", "0", "b", "1000");
        type("and", Kind.LOGIC, p("a", "b"), p("out"), false, "a", "1", "b", "1");
        type("or", Kind.LOGIC, p("a", "b"), p("out"), false, "a", "0", "b", "0");
        type("xor", Kind.LOGIC, p("a", "b"), p("out"), false, "a", "0", "b", "0");
        type("not", Kind.LOGIC, p("a"), p("out"), false, "a", "0");
        type("math", Kind.LOGIC, p("a", "b"), p("out"), false, "op", "+", "a", "0", "b", "0");
        type("delay", Kind.LOGIC, p("in"), p("out"), true, "secs", "5", "in", "0");
        type("edge", Kind.LOGIC, p("in"), p("out"), false, "in", "0");
        type("latch", Kind.LOGIC, p("set", "reset"), p("out"), true, "set", "0", "reset", "0");
        type("counter", Kind.LOGIC, p("in", "reset"), p("out"), true, "in", "0", "reset", "0");
        type("blink", Kind.LOGIC, p("on"), p("out"), false, "on", "1", "high", "5", "low", "5");
        type(
            "order",
            Kind.ACTION,
            p("on", "target", "route"),
            p("busy"),
            false,
            "item",
            "",
            "mode",
            "fill",
            "on",
            "1",
            "target",
            "1000",
            "amount",
            "64",
            "batch",
            "0",
            "cooldown",
            "10");
        type("redstone_out", Kind.ACTION, p("in"), NONE, false, "side", "all", "mode", "switch", "in", "0");
        type(
            "message",
            Kind.ACTION,
            p("on"),
            NONE,
            false,
            "text",
            "",
            "to",
            "owner",
            "style",
            "chat",
            "cooldown",
            "30",
            "on",
            "0");
        type("display", Kind.ACTION, p("in"), NONE, false, "in", "0");
        type("radio_tx", Kind.ACTION, p("in"), NONE, false, "channel", "", "in", "0");
        type("calc", Kind.ACTION, p("on"), p("out"), false, "pos", "", "on", "1");
        type(
            "surplus",
            Kind.ACTION,
            p("on"),
            p("out"),
            false,
            "item",
            "",
            "keep",
            "1000",
            "side",
            "down",
            "rate",
            "64",
            "destroy",
            "0",
            "on",
            "1");
        type("route", Kind.ROUTE, NONE, p("route"), false, "n", "0");
        type("note", Kind.NOTE, NONE, NONE, false, "note", "", "color", "0", "w", "180");
    }

    public enum Kind {
        SOURCE,
        LOGIC,
        ACTION,
        ROUTE,
        NOTE
    }

    public static final class Link {

        private final int from;
        private final int out;
        private final int to;
        private final int in;

        public Link(int from, int out, int to, int in) {
            this.from = from;
            this.out = out;
            this.to = to;
            this.in = in;
        }

        public int from() {
            return from;
        }

        public int out() {
            return out;
        }

        public int to() {
            return to;
        }

        public int in() {
            return in;
        }

        @Override
        public boolean equals(Object obj) {
            if (!(obj instanceof Link)) {
                return false;
            }
            Link other = (Link) obj;
            return from == other.from && out == other.out && to == other.to && in == other.in;
        }

        @Override
        public int hashCode() {
            return ((from * 31 + out) * 31 + to) * 31 + in;
        }

        @Override
        public String toString() {
            return from + ":" + out + "->" + to + ":" + in;
        }
    }

    public static final class Node {

        public int id;
        public String type;
        public int x;
        public int y;
        public final LinkedHashMap<String, String> params = new LinkedHashMap<String, String>();

        public Node(int id, String type, int x, int y) {
            this.id = id;
            this.type = type == null ? "" : type;
            this.x = x;
            this.y = y;
        }

        public Type kind() {
            return TYPES.get(type);
        }

        public String param(String name) {
            String value = params.get(name);
            if (value != null) {
                return value;
            }
            Type kind = kind();
            String fallback = kind == null ? null : kind.paramDefault(name);
            return fallback == null ? "" : fallback;
        }

        public long num(String name) {
            return parseNum(param(name));
        }

        public Node copy() {
            Node copy = new Node(id, type, x, y);
            copy.params.putAll(params);
            return copy;
        }

        @Override
        public String toString() {
            return "#" + id + " " + type + "@" + x + "," + y;
        }
    }

    public static final class RouteEntry {

        private final LogicItemKey item;
        private final String recipeId;
        private final String category;
        private final int count;
        private final List<LogicItemKey> inputs;
        private final List<Integer> counts;

        public RouteEntry(LogicItemKey item, String recipeId, String category, int count, List<LogicItemKey> inputs,
            List<Integer> counts) {
            this.item = item;
            this.recipeId = recipeId;
            this.category = category;
            this.count = count;
            this.inputs = inputs == null ? new ArrayList<LogicItemKey>() : new ArrayList<LogicItemKey>(inputs);
            this.counts = counts == null ? new ArrayList<Integer>() : new ArrayList<Integer>(counts);
        }

        public boolean own() {
            return recipeId == null;
        }

        public LogicItemKey item() {
            return item;
        }

        public String recipeId() {
            return recipeId;
        }

        public String category() {
            return category;
        }

        public int count() {
            return count;
        }

        public List<LogicItemKey> inputs() {
            return inputs;
        }

        public List<Integer> counts() {
            return counts;
        }

        public String encode() {
            if (!own()) {
                return "R\t" + (item == null ? "" : item.encode()) + "\t" + recipeId;
            }
            StringBuilder out = new StringBuilder();
            out.append("O\t")
                .append(category == null ? "" : category)
                .append('\t')
                .append(item == null ? "" : item.encode())
                .append('\t')
                .append(count);
            for (int i = 0; i < inputs.size() && i < counts.size(); i++) {
                LogicItemKey input = inputs.get(i);
                if (input == null) {
                    continue;
                }
                out.append('\t')
                    .append(input.encode())
                    .append('\t')
                    .append(counts.get(i));
            }
            return out.toString();
        }

        public static RouteEntry decode(String text) {
            if (text == null || text.isEmpty()) {
                return null;
            }
            String[] parts = text.split("\t", -1);
            try {
                if ("R".equals(parts[0]) && parts.length >= 3) {
                    LogicItemKey item = LogicItemKey.decode(parts[1]);
                    if (item == null || parts[2].trim()
                        .isEmpty() || parts[2].length() > 256) {
                        return null;
                    }
                    return new RouteEntry(item, parts[2], null, 0, null, null);
                }
                if ("O".equals(parts[0]) && parts.length >= 4) {
                    LogicItemKey item = LogicItemKey.decode(parts[2]);
                    String category = parts[1];
                    if (item == null || !ownCategoryAllowed(category)) {
                        return null;
                    }
                    int count = clampCount(Integer.parseInt(parts[3]));
                    List<LogicItemKey> inputs = new ArrayList<LogicItemKey>();
                    List<Integer> counts = new ArrayList<Integer>();
                    for (int i = 4; i + 1 < parts.length && inputs.size() < MAX_OWN_INPUTS; i += 2) {
                        if (parts[i].isEmpty()) {
                            continue;
                        }
                        LogicItemKey input = LogicItemKey.decode(parts[i]);
                        if (input == null) {
                            continue;
                        }
                        inputs.add(input);
                        counts.add(Integer.valueOf(clampCount(Integer.parseInt(parts[i + 1]))));
                    }
                    return new RouteEntry(item, null, category, count, inputs, counts);
                }
                return null;
            } catch (RuntimeException exception) {
                return null;
            }
        }

        private static int clampCount(int value) {
            return Math.max(1, Math.min(4096, value));
        }
    }

    public static final class Type {

        private final String id;
        private final Kind kind;
        private final String[] ins;
        private final String[] outs;
        private final String[] params;
        private final boolean memory;

        public Type(String id, Kind kind, String[] ins, String[] outs, String[] params, boolean memory) {
            this.id = id;
            this.kind = kind;
            this.ins = ins == null ? NONE : ins;
            this.outs = outs == null ? NONE : outs;
            this.params = params == null ? NONE : params;
            this.memory = memory;
        }

        public String id() {
            return id;
        }

        public Kind kind() {
            return kind;
        }

        public String[] ins() {
            return ins;
        }

        public String[] outs() {
            return outs;
        }

        public String[] params() {
            return params;
        }

        public boolean memory() {
            return memory;
        }

        public int in(String name) {
            for (int i = 0; i < ins.length; i++) {
                if (ins[i].equals(name)) {
                    return i;
                }
            }
            return -1;
        }

        public String paramDefault(String name) {
            for (int i = 0; i + 1 < params.length; i += 2) {
                if (params[i].equals(name)) {
                    return params[i + 1];
                }
            }
            return null;
        }
    }

    public static final class Unpacked {

        private final String text;
        private final String error;

        public Unpacked(String text, String error) {
            this.text = text;
            this.error = error;
        }

        public String text() {
            return text;
        }

        public String error() {
            return error;
        }
    }
}
