/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Example plans (templates), adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/LogicTemplates.java. Item keys are the port's ItemKey; the iron route uses the
 * vanilla 1.7.10 furnace when neither raw iron nor Mekanism dust exist.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

public final class LogicTemplates {

    public static final String[] IDS = { "iron_alarm", "keep_stock", "overflow", "power_saver", "night_shift",
        "storage_display" };

    private LogicTemplates() {}

    public static String key(String itemId) {
        if (itemId == null || itemId.isEmpty()) {
            return "";
        }
        LogicItemKey key = item(itemId);
        return key == null ? "" : key.encode();
    }

    private static LogicItemKey item(String itemId) {
        if (itemId == null || itemId.isEmpty()) {
            return null;
        }
        try {
            Object object = Item.itemRegistry.getObject(itemId);
            if (!(object instanceof Item)) {
                return null;
            }
            return LogicItemKey.ofItem(ItemKey.of(new ItemStack((Item) object, 1, 0)));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static LogicPlan.Node node(LogicPlan plan, String type, int x, int y, String... params) {
        LogicPlan.Node node = new LogicPlan.Node(plan.nextId(), type, x, y);
        for (int i = 0; i + 1 < params.length; i += 2) {
            node.params.put(params[i], params[i + 1]);
        }
        plan.nodes.add(node);
        return node;
    }

    private static void link(LogicPlan plan, LogicPlan.Node from, LogicPlan.Node to, int in) {
        plan.links.add(new LogicPlan.Link(from.id, 0, to.id, in));
    }

    public static LogicPlan build(String template, Function<String, String> text) {
        LogicPlan plan = new LogicPlan();
        String note = text == null ? "" : text.apply("scc.logic.tpl." + template + ".note");
        if (note == null) {
            note = "";
        }
        switch (template == null ? "" : template) {
            case "iron_alarm": {
                node(plan, "note", 0, -86, "note", note, "w", "300", "color", "3");
                LogicPlan.Node stock = node(plan, "stock", 0, 0, "item", key("minecraft:iron_ingot"));
                LogicPlan.Node compare = node(plan, "compare", 150, 0, "op", "<", "b", "1000");
                LogicPlan.Node order = node(
                    plan,
                    "order",
                    300,
                    0,
                    "item",
                    key("minecraft:iron_ingot"),
                    "target",
                    "1000",
                    "batch",
                    "64");
                LogicPlan.Node route = node(plan, "route", 150, 96);
                LogicPlan.setRouteEntries(route, ironRoute());
                LogicPlan.Node blink = node(plan, "blink", 450, 0, "high", "5", "low", "5");
                LogicPlan.Node redstone = node(plan, "redstone_out", 600, 0, "side", "all", "mode", "switch");
                link(plan, stock, compare, 0);
                link(plan, compare, order, 0);
                link(plan, route, order, 2);
                link(plan, order, blink, 0);
                link(plan, blink, redstone, 0);
                break;
            }
            case "keep_stock": {
                node(plan, "note", 0, -76, "note", note, "w", "300", "color", "1");
                LogicPlan.Node stock = node(plan, "stock", 0, 0, "item", key("minecraft:iron_ingot"));
                LogicPlan.Node compare = node(plan, "compare", 150, 0, "op", "<", "b", "1000");
                LogicPlan.Node order = node(
                    plan,
                    "order",
                    300,
                    0,
                    "item",
                    key("minecraft:iron_ingot"),
                    "target",
                    "1000");
                LogicPlan.Node display = node(plan, "display", 150, 96);
                link(plan, stock, compare, 0);
                link(plan, compare, order, 0);
                link(plan, stock, display, 0);
                break;
            }
            case "overflow": {
                node(plan, "note", 0, -76, "note", note, "w", "300", "color", "3");
                LogicPlan.Node stock = node(plan, "stock", 0, 0, "item", key("minecraft:cobblestone"));
                LogicPlan.Node compare = node(plan, "compare", 150, 0, "op", ">", "b", "10000");
                LogicPlan.Node message = node(
                    plan,
                    "message",
                    300,
                    0,
                    "text",
                    text == null ? "" : String.valueOf(text.apply("scc.logic.tpl.overflow.msg")),
                    "cooldown",
                    "300",
                    "style",
                    "bar");
                LogicPlan.Node redstone = node(plan, "redstone_out", 300, 96, "side", "all", "mode", "switch");
                link(plan, stock, compare, 0);
                link(plan, compare, message, 0);
                link(plan, compare, redstone, 0);
                break;
            }
            case "power_saver": {
                node(plan, "note", 0, -86, "note", note, "w", "300", "color", "2");
                LogicPlan.Node power = node(plan, "power", 0, 30);
                LogicPlan.Node low = node(plan, "compare", 150, 0, "op", "<", "b", "20");
                LogicPlan.Node high = node(plan, "compare", 150, 96, "op", ">", "b", "50");
                LogicPlan.Node latch = node(plan, "latch", 300, 30);
                LogicPlan.Node redstone = node(plan, "redstone_out", 450, 30, "side", "all", "mode", "switch");
                link(plan, power, low, 0);
                link(plan, power, high, 0);
                link(plan, low, latch, 0);
                link(plan, high, latch, 1);
                link(plan, latch, redstone, 0);
                break;
            }
            case "night_shift": {
                node(plan, "note", 0, -76, "note", note, "w", "300", "color", "2");
                LogicPlan.Node daytime = node(plan, "daytime", 0, 0, "night", "1");
                LogicPlan.Node order = node(
                    plan,
                    "order",
                    150,
                    0,
                    "item",
                    key("minecraft:stone_bricks"),
                    "target",
                    "4096",
                    "batch",
                    "512",
                    "cooldown",
                    "30");
                LogicPlan.Node stock = node(plan, "stock", 0, 96, "item", key("minecraft:stone_bricks"));
                LogicPlan.Node display = node(plan, "display", 150, 120);
                link(plan, daytime, order, 0);
                link(plan, stock, display, 0);
                break;
            }
            default: {
                node(plan, "note", 0, -86, "note", note, "w", "300", "color", "1");
                LogicPlan.Node stock = node(plan, "stock", 0, 0, "item", key("minecraft:cobblestone"));
                LogicPlan.Node divide = node(plan, "math", 150, 0, "op", "/", "b", "1000");
                LogicPlan.Node min = node(plan, "math", 300, 0, "op", "min", "b", "15");
                LogicPlan.Node redstone = node(plan, "redstone_out", 450, 0, "side", "all", "mode", "level");
                LogicPlan.Node display = node(plan, "display", 150, 96);
                LogicPlan.Node compare = node(plan, "compare", 300, 96, "op", ">=", "b", "15000");
                LogicPlan.Node message = node(
                    plan,
                    "message",
                    450,
                    96,
                    "text",
                    text == null ? "" : String.valueOf(text.apply("scc.logic.tpl.storage_display.msg")),
                    "cooldown",
                    "600",
                    "style",
                    "bar");
                link(plan, stock, divide, 0);
                link(plan, divide, min, 0);
                link(plan, min, redstone, 0);
                link(plan, stock, display, 0);
                link(plan, stock, compare, 0);
                link(plan, compare, message, 0);
                break;
            }
        }
        return plan;
    }

    private static List<LogicPlan.RouteEntry> ironRoute() {
        List<LogicPlan.RouteEntry> route = new ArrayList<LogicPlan.RouteEntry>();
        LogicItemKey ingot = item("minecraft:iron_ingot");
        LogicItemKey raw = item("minecraft:raw_iron");
        if (ingot == null) {
            return route;
        }
        if (raw != null) {
            LogicItemKey dust = item("mekanism:dust_iron");
            if (dust != null) {
                route.add(
                    new LogicPlan.RouteEntry(
                        dust,
                        null,
                        "mekanism:enriching",
                        4,
                        java.util.Collections.singletonList(raw),
                        java.util.Collections.singletonList(Integer.valueOf(3))));
                route.add(
                    new LogicPlan.RouteEntry(
                        ingot,
                        null,
                        "minecraft:furnace",
                        1,
                        java.util.Collections.singletonList(dust),
                        java.util.Collections.singletonList(Integer.valueOf(1))));
                return route;
            }
            // 1.7.10 has no blasting machine type; the vanilla furnace smelts the input.
            route.add(
                new LogicPlan.RouteEntry(
                    ingot,
                    null,
                    "minecraft:furnace",
                    1,
                    java.util.Collections.singletonList(raw),
                    java.util.Collections.singletonList(Integer.valueOf(1))));
            return route;
        }
        LogicItemKey ore = item("minecraft:iron_ore");
        if (ore != null) {
            route.add(
                new LogicPlan.RouteEntry(
                    ingot,
                    null,
                    "minecraft:furnace",
                    1,
                    java.util.Collections.singletonList(ore),
                    java.util.Collections.singletonList(Integer.valueOf(1))));
        }
        return route;
    }
}
