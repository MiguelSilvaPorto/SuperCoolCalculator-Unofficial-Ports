package io.github.miguelsilvaporto.sccport.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

class LogicTemplatesTest {

    @Test
    void allSixTemplatesAreValidAndHaveTheOriginalShapes() {
        assertEquals(6, LogicTemplates.IDS.length);
        Map<String, Integer> nodeCounts = new HashMap<String, Integer>();
        Map<String, Integer> linkCounts = new HashMap<String, Integer>();
        for (String id : LogicTemplates.IDS) {
            LogicPlan plan = LogicTemplates.build(id, new java.util.function.Function<String, String>() {

                @Override
                public String apply(String key) {
                    return "T:" + key;
                }
            });
            assertNotNull(plan, id);
            assertNull(plan.validate(), id);
            assertTrue(plan.nodes.size() >= 4, id);
            assertTrue(plan.links.size() >= 2, id);
            nodeCounts.put(id, Integer.valueOf(plan.nodes.size()));
            linkCounts.put(id, Integer.valueOf(plan.links.size()));
        }
        assertEquals(Integer.valueOf(7), nodeCounts.get("iron_alarm"));
        assertEquals(Integer.valueOf(5), nodeCounts.get("keep_stock"));
        assertEquals(Integer.valueOf(5), nodeCounts.get("overflow"));
        assertEquals(Integer.valueOf(6), nodeCounts.get("power_saver"));
        assertEquals(Integer.valueOf(5), nodeCounts.get("night_shift"));
        assertEquals(Integer.valueOf(8), nodeCounts.get("storage_display"));
        assertEquals(Integer.valueOf(5), linkCounts.get("iron_alarm"));
        assertEquals(Integer.valueOf(3), linkCounts.get("keep_stock"));
        assertEquals(Integer.valueOf(3), linkCounts.get("overflow"));
        assertEquals(Integer.valueOf(5), linkCounts.get("power_saver"));
        assertEquals(Integer.valueOf(2), linkCounts.get("night_shift"));
        assertEquals(Integer.valueOf(6), linkCounts.get("storage_display"));
    }

    @Test
    void templateNodesAndParametersMatchTheOriginalPositions() {
        LogicPlan alarm = LogicTemplates.build("iron_alarm", new java.util.function.Function<String, String>() {

            @Override
            public String apply(String key) {
                return "note";
            }
        });
        LogicPlan.Node note = alarm.node(1);
        assertEquals("note", note.type);
        assertEquals(0, note.x);
        assertEquals(-86, note.y);
        assertEquals("300", note.param("w"));
        assertEquals("3", note.param("color"));
        assertEquals("note", note.param("note"));
        LogicPlan.Node stock = alarm.node(2);
        assertEquals("stock", stock.type);
        LogicPlan.Node compare = alarm.node(3);
        assertEquals("compare", compare.type);
        assertEquals("<", compare.param("op"));
        assertEquals("1000", compare.param("b"));
        LogicPlan.Node order = alarm.node(4);
        assertEquals("order", order.type);
        assertEquals("1000", order.param("target"));
        assertEquals("64", order.param("batch"));
        LogicPlan.Node route = alarm.node(5);
        assertEquals("route", route.type);
        assertEquals(150, route.x);
        assertEquals(96, route.y);
        LogicPlan.Node blink = alarm.node(6);
        assertEquals("blink", blink.type);
        assertEquals("5", blink.param("high"));
        assertEquals("5", blink.param("low"));
        LogicPlan.Node redstone = alarm.node(7);
        assertEquals("redstone_out", redstone.type);
        assertEquals("all", redstone.param("side"));
        assertEquals("switch", redstone.param("mode"));
        assertEquals(
            2,
            alarm.links.get(0)
                .from());
        assertEquals(
            3,
            alarm.links.get(0)
                .to());
        assertEquals(
            0,
            alarm.links.get(0)
                .in());
        assertEquals(
            5,
            alarm.links.get(2)
                .from());
        assertEquals(
            4,
            alarm.links.get(2)
                .to());
        assertEquals(
            2,
            alarm.links.get(2)
                .in());

        LogicPlan keep = LogicTemplates.build("keep_stock", null);
        assertEquals(0, keep.node(1).x);
        assertEquals(-76, keep.node(1).y);
        assertEquals("display", keep.node(5).type);

        LogicPlan overflow = LogicTemplates.build("overflow", new java.util.function.Function<String, String>() {

            @Override
            public String apply(String key) {
                return key.equals("scc.logic.tpl.overflow.msg") ? "Too much" : "note";
            }
        });
        assertEquals(
            ">",
            overflow.node(3)
                .param("op"));
        assertEquals(
            "10000",
            overflow.node(3)
                .param("b"));
        assertEquals(
            "Too much",
            overflow.node(4)
                .param("text"));
        assertEquals(
            "300",
            overflow.node(4)
                .param("cooldown"));
        assertEquals(
            "bar",
            overflow.node(4)
                .param("style"));

        LogicPlan saver = LogicTemplates.build("power_saver", null);
        assertEquals(0, saver.node(2).x);
        assertEquals(30, saver.node(2).y);
        assertEquals(150, saver.node(3).x);
        assertEquals(0, saver.node(3).y);
        assertEquals(150, saver.node(4).x);
        assertEquals(96, saver.node(4).y);
        assertEquals(300, saver.node(5).x);
        assertEquals(30, saver.node(5).y);
        assertEquals(
            1,
            saver.links.get(3)
                .in());

        LogicPlan night = LogicTemplates.build("night_shift", null);
        assertEquals("daytime", night.node(2).type);
        assertEquals(
            "1",
            night.node(2)
                .param("night"));
        assertEquals(
            "4096",
            night.node(3)
                .param("target"));
        assertEquals(
            "512",
            night.node(3)
                .param("batch"));
        assertEquals(
            "30",
            night.node(3)
                .param("cooldown"));

        LogicPlan gauge = LogicTemplates.build("storage_display", new java.util.function.Function<String, String>() {

            @Override
            public String apply(String key) {
                return key.equals("scc.logic.tpl.storage_display.msg") ? "Full" : "note";
            }
        });
        assertEquals(
            "/",
            gauge.node(3)
                .param("op"));
        assertEquals(
            "1000",
            gauge.node(3)
                .param("b"));
        assertEquals(
            "min",
            gauge.node(4)
                .param("op"));
        assertEquals(
            "15",
            gauge.node(4)
                .param("b"));
        assertEquals(
            "level",
            gauge.node(5)
                .param("mode"));
        assertEquals(
            "Full",
            gauge.node(8)
                .param("text"));
    }

    @Test
    void templateItemKeysResolveFromTheItemRegistry() {
        String key = LogicTemplates.key("logic_test:ruby");
        assertEquals("logic_test:ruby", key);
        assertEquals("", LogicTemplates.key("missingmod:nothing"));
        assertEquals("", LogicTemplates.key(""));
        assertEquals("", LogicTemplates.key(null));
    }
}
