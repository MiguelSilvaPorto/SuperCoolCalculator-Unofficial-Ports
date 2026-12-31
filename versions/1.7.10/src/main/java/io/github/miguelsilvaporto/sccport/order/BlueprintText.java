/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Material list text parsing adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/BlueprintText.java, with 1.7.10 item registry names and display names.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** Reads material lists from text: tables, CSV and simple "amount name" lines. */
public final class BlueprintText {

    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Pattern LEAD = Pattern.compile("^(\\d[\\d,._' ]*)\\s*[x\u00d7*]?\\s+(.+)$");
    private static final Pattern LEAD_X = Pattern.compile("^(\\d+)[x\u00d7*](.+)$");
    private static final Pattern TRAIL = Pattern.compile("^(.+?)\\s*[x\u00d7*:=,;\\t-]?\\s*(\\d[\\d,._']*)$");

    private BlueprintText() {}

    private static final class Pick {

        final Item item;
        final int damage;

        Pick(Item item, int damage) {
            this.item = item;
            this.damage = damage;
        }
    }

    public static BlueprintMaterials.Result parse(String text, String name) {
        BlueprintMaterials.Builder builder = new BlueprintMaterials.Builder();
        Names names = new Names();
        int amountColumn = -1;
        if (text == null) {
            return builder.build(name);
        }
        String[] lines = text.split("\\R");
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("+") || line.matches("[-=_ ]+")) {
                continue;
            }
            List<String> cells = cells(line);
            if (cells.size() >= 2) {
                if (cells.get(0)
                    .equalsIgnoreCase("item")
                    || cells.get(0)
                        .equalsIgnoreCase("name")) {
                    int found = indexOf(cells, "missing");
                    if (found < 0) {
                        found = indexOf(cells, "total");
                    }
                    if (found < 0) {
                        found = indexOf(cells, "count");
                    }
                    if (found < 0) {
                        found = indexOf(cells, "amount");
                    }
                    if (found >= 0) {
                        amountColumn = found;
                    }
                    continue;
                }
                long amount = -1L;
                String itemText = cells.get(0);
                if (amountColumn > 0 && amountColumn < cells.size()) {
                    amount = number(cells.get(amountColumn));
                } else {
                    long first = number(cells.get(0));
                    long second = number(cells.get(1));
                    if (second >= 0L) {
                        amount = second;
                    } else if (first >= 0L) {
                        amount = first;
                        itemText = cells.get(1);
                    }
                }
                if (amount > 0L) {
                    add(builder, names, itemText, amount);
                }
                continue;
            }
            Matcher matcher = LEAD_X.matcher(line);
            if (!matcher.matches()) {
                matcher = LEAD.matcher(line);
            }
            if (matcher.matches()) {
                long amount = number(matcher.group(1));
                if (amount > 0L) {
                    add(builder, names, matcher.group(2), amount);
                }
                continue;
            }
            matcher = TRAIL.matcher(line);
            if (matcher.matches()) {
                long amount = number(matcher.group(2));
                if (amount > 0L) {
                    add(builder, names, matcher.group(1), amount);
                }
                continue;
            }
            if (resolve(names, line) != null) {
                add(builder, names, line, 1L);
            } else {
                builder.unknown(line);
            }
        }
        return builder.build(name);
    }

    private static void add(BlueprintMaterials.Builder builder, Names names, String text, long amount) {
        if (amount <= 0L) {
            return;
        }
        String cleaned = text == null ? "" : text.trim();
        Pick pick = resolve(names, cleaned);
        if (pick == null) {
            builder.unknown(cleaned);
        } else {
            builder.item(pick.item, pick.damage, amount);
        }
    }

    private static List<String> cells(String line) {
        List<String> result = new ArrayList<String>();
        if (line.startsWith("|")) {
            for (String part : line.split("\\|")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    result.add(trimmed);
                }
            }
            return result;
        }
        char separator = line.indexOf('\t') >= 0 ? '\t' : (line.indexOf(';') >= 0 ? ';' : ',');
        if (line.indexOf(separator) < 0) {
            return result;
        }
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (c == separator && !quoted) {
                String value = cell.toString()
                    .trim();
                if (!value.isEmpty()) {
                    result.add(value);
                }
                cell.setLength(0);
            } else {
                cell.append(c);
            }
        }
        String value = cell.toString()
            .trim();
        if (!value.isEmpty()) {
            result.add(value);
        }
        return result;
    }

    private static int indexOf(List<String> cells, String wanted) {
        for (int i = 0; i < cells.size(); i++) {
            if (cells.get(i)
                .equalsIgnoreCase(wanted)) {
                return i;
            }
        }
        return -1;
    }

    /** Parses a leading positive number; trailing text not starting with "(" makes it invalid. */
    public static long number(String text) {
        if (text == null) {
            return -1L;
        }
        String value = text.trim();
        int at = 0;
        while (at < value.length()) {
            char c = value.charAt(at);
            if (Character.isDigit(c) || c == ',' || c == '.' || c == '_' || c == '\'' || c == ' ') {
                at++;
            } else {
                break;
            }
        }
        String digits = value.substring(0, at)
            .replaceAll("[^0-9]", "");
        if (digits.isEmpty() || digits.length() > 12) {
            return -1L;
        }
        String rest = value.substring(at)
            .trim();
        if (!rest.isEmpty() && !rest.startsWith("(")) {
            return -1L;
        }
        try {
            return Long.parseLong(digits);
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    private static Pick resolve(Names names, String text) {
        if (text == null) {
            return null;
        }
        String value = text.trim();
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            value = value.substring(1, value.length() - 1)
                .trim();
        }
        if (value.isEmpty()) {
            return null;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        // Numeric item id with optional damage: "1" or "1:3".
        if (lower.matches("\\d+(\\.\\d+)?")) {
            try {
                Item item = Item.getItemById(Integer.parseInt(lower));
                if (item != null) {
                    return new Pick(item, 0);
                }
            } catch (NumberFormatException ignored) {
                // fall through
            }
        }
        if (lower.matches("\\d+:\\d+")) {
            String[] parts = lower.split(":");
            try {
                Item item = Item.getItemById(Integer.parseInt(parts[0]));
                int damage = Integer.parseInt(parts[1]);
                if (item != null) {
                    return new Pick(item, damage);
                }
            } catch (NumberFormatException ignored) {
                // fall through
            }
        }
        if (ID.matcher(lower)
            .matches()) {
            Pick item = byRegistry(lower);
            if (item != null) {
                return item;
            }
            int colon = lower.lastIndexOf(':');
            if (colon > 0 && lower.substring(colon + 1)
                .matches("\\d+")) {
                Pick base = byRegistry(lower.substring(0, colon));
                if (base != null) {
                    try {
                        return new Pick(base.item, Integer.parseInt(lower.substring(colon + 1)));
                    } catch (NumberFormatException ignored) {
                        // fall through
                    }
                }
            }
        }
        return names.find(lower);
    }

    private static Pick byRegistry(String id) {
        try {
            Object item = Item.itemRegistry.getObject(id);
            if (item instanceof Item) {
                return new Pick((Item) item, 0);
            }
            Object block = Block.blockRegistry.getObject(id);
            if (block instanceof Block) {
                Item blockItem = Item.getItemFromBlock((Block) block);
                if (blockItem != null) {
                    return new Pick(blockItem, 0);
                }
            }
        } catch (Throwable ignored) {
            // Registry not ready or malformed id.
        }
        return null;
    }

    private static final class Names {

        private Map<String, Pick> byName;
        private Map<String, Pick> byPath;

        Pick find(String lower) {
            if (byName == null) {
                build();
            }
            Pick pick = byName.get(lower);
            if (pick == null) {
                pick = byPath.get(lower.replace(' ', '_'));
            }
            return pick;
        }

        private void build() {
            byName = new HashMap<String, Pick>();
            byPath = new HashMap<String, Pick>();
            try {
                for (Object each : Item.itemRegistry) {
                    if (!(each instanceof Item)) {
                        continue;
                    }
                    Item item = (Item) each;
                    String id;
                    try {
                        Object name = Item.itemRegistry.getNameForObject(item);
                        id = name == null ? "" : String.valueOf(name);
                    } catch (Throwable ignored) {
                        id = "";
                    }
                    if (id.isEmpty()) {
                        continue;
                    }
                    int colon = id.indexOf(':');
                    String namespace = colon < 0 ? "" : id.substring(0, colon);
                    String path = colon < 0 ? id : id.substring(colon + 1);
                    boolean minecraft = "minecraft".equals(namespace);
                    String display = "";
                    try {
                        display = new ItemStack(item, 1, 0).getDisplayName()
                            .toLowerCase(Locale.ROOT)
                            .trim();
                    } catch (Throwable ignored) {
                        display = "";
                    }
                    if (display.isEmpty()) {
                        try {
                            display = item.getUnlocalizedName()
                                .replace("tile.", "")
                                .replace("item.", "")
                                .replace('_', ' ')
                                .trim();
                        } catch (Throwable ignored) {
                            display = "";
                        }
                    }
                    Pick pick = new Pick(item, 0);
                    if (!display.isEmpty() && !display.equals(id) && (minecraft || !byName.containsKey(display))) {
                        byName.put(display, pick);
                    }
                    if (!path.isEmpty() && (minecraft || !byPath.containsKey(path))) {
                        byPath.put(path, pick);
                    }
                }
            } catch (Throwable ignored) {
                // A broken registry entry must not stop parsing the rest.
            }
        }
    }
}
