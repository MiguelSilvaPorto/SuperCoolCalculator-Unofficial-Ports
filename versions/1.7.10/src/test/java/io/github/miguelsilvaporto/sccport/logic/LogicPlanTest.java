package io.github.miguelsilvaporto.sccport.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class LogicPlanTest {

    private static LogicPlan.Node node(LogicPlan plan, String type, int id) {
        LogicPlan.Node node = new LogicPlan.Node(id, type, 0, 0);
        plan.nodes.add(node);
        return node;
    }

    private static LogicPlan.Link link(LogicPlan plan, int from, int to, int in) {
        LogicPlan.Link link = new LogicPlan.Link(from, 0, to, in);
        plan.links.add(link);
        return link;
    }

    @Test
    void constantsAndTypesMatchTheOriginalNumbers() {
        assertEquals("SCCLOGIC1", LogicPlan.HEADER);
        assertEquals("SCC-LOGIC:", LogicPlan.SHARE_PREFIX);
        assertEquals(96, LogicPlan.MAX_NODES);
        assertEquals(256, LogicPlan.MAX_LINKS);
        assertEquals(98304, LogicPlan.MAX_TEXT);
        assertEquals(16, LogicPlan.MAX_ROUTE_ENTRIES);
        assertEquals(9, LogicPlan.MAX_OWN_INPUTS);
        assertEquals(120, LogicPlan.MAX_MESSAGE);
        assertEquals(20000, LogicPlan.MAX_COORD);
        assertEquals(300, LogicPlan.MAX_NOTE);
        assertEquals(32, LogicPlan.MAX_CHANNEL);
        assertEquals(1200, LogicPlan.MAX_BLINK);
        assertEquals(64, LogicPlan.MAX_RANGE);
        assertEquals(1024, LogicPlan.MAX_RATE);
        assertEquals(
            32,
            LogicPlan.types()
                .size());
        assertNotNull(LogicPlan.type("stock"));
        assertNotNull(LogicPlan.type("radio_tx"));
        assertNotNull(LogicPlan.type("route"));
        assertNull(LogicPlan.type("unknown"));
        assertEquals("bool", LogicPlan.portKind("order", "out", true));
        assertEquals("num", LogicPlan.portKind("stock", "out", true));
        assertEquals("route", LogicPlan.portKind("order", "route", false));
        assertEquals("bool", LogicPlan.portKind("latch", "set", false));
        assertEquals("num", LogicPlan.portKind("compare", "b", false));
        assertEquals(42L, LogicPlan.parseNum("42"));
        assertEquals(-5L, LogicPlan.parseNum(" -5 "));
        assertEquals(0L, LogicPlan.parseNum("x"));
        assertEquals(0L, LogicPlan.parseNum(null));
    }

    @Test
    void encodeDecodeRoundTripEscapingAndLimits() {
        LogicPlan plan = new LogicPlan();
        LogicPlan.Node stock = node(plan, "stock", 1);
        stock.params.put("item", "logic_test:ruby");
        LogicPlan.Node note = node(plan, "note", 2);
        note.x = -123;
        note.y = 456;
        note.params.put("note", "a b=c;d%e\nf\tg");
        note.params.put("w", "300");
        LogicPlan.Link l = link(plan, 1, 2, 0);
        LogicPlan.Node display = node(plan, "display", 3);
        plan.links.clear();
        link(plan, 1, 3, 0);
        assertEquals("a b=c;d%e\nf\tg", LogicPlan.unesc(LogicPlan.esc(note.param("note"))));
        assertNull(plan.validate());
        String encoded = plan.encode();
        assertTrue(encoded.startsWith(LogicPlan.HEADER + "\n"));
        LogicPlan decoded = LogicPlan.decode(encoded);
        assertNotNull(decoded);
        assertNull(decoded.validate());
        assertEquals(encoded, decoded.encode());
        assertEquals(
            note.param("note"),
            decoded.node(2)
                .param("note"));
        assertEquals(-123, decoded.node(2).x);
        assertEquals(456, decoded.node(2).y);
        assertEquals(1, decoded.links.size());
        // comments and CRLF are accepted
        assertNotNull(LogicPlan.decode("# comment\r\nSCCLOGIC1\r\n# x\r\nN 1 stock 0 0 item=logic_test:ruby\r\n"));
        assertNull(LogicPlan.decode("not a plan"));
        assertNull(LogicPlan.decode(null));
        assertNull(LogicPlan.decode(new String(new char[LogicPlan.MAX_TEXT + 1])));
        LogicPlan dangling = LogicPlan.decode("SCCLOGIC1\nN 1 stock 0 0\nL 1 0 2 0\n");
        assertNotNull(dangling);
        assertEquals("link", dangling.validate());
        StringBuilder tooManyNodes = new StringBuilder("SCCLOGIC1\n");
        for (int i = 1; i <= 97; i++) {
            tooManyNodes.append("N ")
                .append(i)
                .append(" const 0 0 value=1\n");
        }
        assertNull(LogicPlan.decode(tooManyNodes.toString()));
        StringBuilder tooManyLinks = new StringBuilder("SCCLOGIC1\nN 1 stock 0 0\nN 2 display 0 0\n");
        for (int i = 0; i <= 256; i++) {
            tooManyLinks.append("L 1 0 2 0\n");
        }
        assertNull(LogicPlan.decode(tooManyLinks.toString()));
        // the escape function keeps normal chars and escapes controls
        assertEquals("abc", LogicPlan.esc("abc"));
        assertEquals("%20%3D%3B%25%0A%09", LogicPlan.esc(" =;%\n\t"));
    }

    @Test
    void validationRejectsEveryMalformedRule() {
        LogicPlan plan = new LogicPlan();
        LogicPlan.Node stock = node(plan, "stock", 1);
        LogicPlan.Node compare = node(plan, "compare", 2);
        link(plan, 1, 2, 0);
        assertNull(plan.validate());

        LogicPlan unknown = new LogicPlan();
        node(unknown, "does_not_exist", 1);
        assertEquals("type", unknown.validate());

        LogicPlan badId = new LogicPlan();
        node(badId, "const", 0);
        assertEquals("id", badId.validate());
        LogicPlan duplicateId = new LogicPlan();
        node(duplicateId, "const", 1);
        node(duplicateId, "const", 1);
        assertEquals("id", duplicateId.validate());

        LogicPlan far = new LogicPlan();
        LogicPlan.Node farNode = node(far, "const", 1);
        farNode.x = 20001;
        assertEquals("coord", far.validate());
        farNode.x = 0;
        farNode.y = -20001;
        assertEquals("coord", far.validate());
        farNode.y = 0;
        farNode.params.put("value", new String(new char[2049]).replace('\0', '1'));
        assertEquals("params", far.validate());
        LogicPlan message = new LogicPlan();
        LogicPlan.Node msg = node(message, "message", 1);
        msg.params.put("text", new String(new char[121]).replace('\0', 'x'));
        assertEquals("params", message.validate());
        LogicPlan note = new LogicPlan();
        LogicPlan.Node noteNode = node(note, "note", 1);
        noteNode.params.put("note", new String(new char[301]).replace('\0', 'x'));
        assertEquals("params", note.validate());
        LogicPlan channel = new LogicPlan();
        LogicPlan.Node radio = node(channel, "radio_rx", 1);
        radio.params.put("channel", new String(new char[33]).replace('\0', 'c'));
        assertEquals("params", channel.validate());
        LogicPlan pos = new LogicPlan();
        LogicPlan.Node machine = node(pos, "machine", 1);
        machine.params.put("pos", "1,2");
        assertEquals("params", pos.validate());
        machine.params.put("pos", "1,2,3");
        assertNull(pos.validate());

        LogicPlan routeCap = new LogicPlan();
        LogicPlan.Node route = node(routeCap, "route", 1);
        route.params.put("n", "17");
        assertEquals("params", routeCap.validate());
        route.params.put("n", "16");
        for (int i = 0; i < 16; i++) {
            route.params.put("e" + i, "R\tlogic_test:ruby\trecipe");
        }
        assertNull(routeCap.validate());

        assertEquals("nodes", planWithNodes(97).validate());
        LogicPlan manyLinks = new LogicPlan();
        for (int i = 1; i <= 97; i++) {
            node(manyLinks, "const", i);
        }
        assertEquals("nodes", manyLinks.validate());

        LogicPlan badLink = new LogicPlan();
        node(badLink, "const", 1);
        badLink.links.add(new LogicPlan.Link(1, 0, 2, 0));
        assertEquals("link", badLink.validate());
        LogicPlan self = new LogicPlan();
        node(self, "display", 1);
        self.links.add(new LogicPlan.Link(1, 0, 1, 0));
        assertEquals("link", self.validate());
        LogicPlan outOfPort = new LogicPlan();
        node(outOfPort, "display", 1);
        outOfPort.links.add(new LogicPlan.Link(1, 5, 1, 0));
        assertEquals("link", outOfPort.validate());

        LogicPlan routeMismatch = new LogicPlan();
        node(routeMismatch, "route", 1);
        node(routeMismatch, "display", 2);
        routeMismatch.links.add(new LogicPlan.Link(1, 0, 2, 0));
        assertEquals("routelink", routeMismatch.validate());
        LogicPlan routeExpected = new LogicPlan();
        LogicPlan.Node order2 = node(routeExpected, "order", 1);
        LogicPlan.Node stock2 = node(routeExpected, "stock", 2);
        routeExpected.links.add(new LogicPlan.Link(2, 0, 1, 2));
        assertEquals("routelink", routeExpected.validate());

        LogicPlan doubleIn = new LogicPlan();
        LogicPlan.Node c1 = node(doubleIn, "const", 1);
        LogicPlan.Node c2 = node(doubleIn, "const", 2);
        LogicPlan.Node display = node(doubleIn, "display", 3);
        doubleIn.links.add(new LogicPlan.Link(1, 0, 3, 0));
        doubleIn.links.add(new LogicPlan.Link(2, 0, 3, 0));
        assertEquals("double", doubleIn.validate());

        LogicPlan cycle = new LogicPlan();
        LogicPlan.Node not1 = node(cycle, "not", 1);
        LogicPlan.Node not2 = node(cycle, "not", 2);
        cycle.links.add(new LogicPlan.Link(1, 0, 2, 0));
        cycle.links.add(new LogicPlan.Link(2, 0, 1, 0));
        assertEquals("cycle", cycle.validate());

        LogicPlan latchLoop = new LogicPlan();
        LogicPlan.Node latch = node(latchLoop, "latch", 1);
        LogicPlan.Node not = node(latchLoop, "not", 2);
        latchLoop.links.add(new LogicPlan.Link(1, 0, 2, 0));
        latchLoop.links.add(new LogicPlan.Link(2, 0, 1, 1));
        assertNull(latchLoop.validate());
        assertNotNull(latchLoop.order());
    }

    private static LogicPlan planWithNodes(int count) {
        LogicPlan plan = new LogicPlan();
        for (int i = 1; i <= count; i++) {
            node(plan, "const", i);
        }
        return plan;
    }

    @Test
    void orderNeedsTicksAndLoopsEndThroughMemoryNodes() {
        LogicPlan plan = new LogicPlan();
        LogicPlan.Node a = node(plan, "const", 1);
        LogicPlan.Node delay = node(plan, "latch", 5);
        LogicPlan.Node b = node(plan, "display", 6);
        plan.links.add(new LogicPlan.Link(1, 0, 6, 0));
        plan.links.add(new LogicPlan.Link(5, 0, 1, 0));
        plan.links.add(new LogicPlan.Link(1, 0, 5, 0));
        assertNotNull(plan.order());
        assertEquals(
            3,
            plan.order()
                .size());
        assertFalse(plan.needsTicks());
        node(plan, "blink", 9);
        assertTrue(plan.needsTicks());
        // delayed feedback is also allowed
        LogicPlan delayPlan = new LogicPlan();
        LogicPlan.Node d = node(delayPlan, "delay", 1);
        LogicPlan.Node n = node(delayPlan, "not", 2);
        delayPlan.links.add(new LogicPlan.Link(2, 0, 1, 0));
        delayPlan.links.add(new LogicPlan.Link(1, 0, 2, 0));
        assertNull(delayPlan.validate());
    }

    @Test
    void shareCodesRoundTripAndRejectDamageAndJunk() {
        LogicPlan plan = new LogicPlan();
        node(plan, "note", 1).params.put("note", "hello share " + "\u00E3\u00E7\u00E3o");
        String text = plan.encode();
        String code = LogicPlan.shareCode(text);
        assertTrue(code.startsWith(LogicPlan.SHARE_PREFIX));
        LogicPlan.Unpacked unpacked = LogicPlan.unpack("prefix " + code + " suffix");
        assertNull(unpacked.error());
        assertEquals(text, unpacked.text());
        assertEquals(
            null,
            LogicPlan.unpack("   ")
                .error() == null ? "bad" : null);
        assertEquals(
            "empty",
            LogicPlan.unpack("")
                .error());
        assertEquals(
            "notcode",
            LogicPlan.unpack("hello world")
                .error());
        assertNull(
            LogicPlan.unpack(LogicPlan.HEADER + "\n")
                .error());
        String damaged = code.substring(0, code.length() - 3) + "!!!";
        assertEquals(
            "damaged",
            LogicPlan.unpack(damaged)
                .error());
        String flipped = code.substring(0, code.length() - 1) + (code.endsWith("A") ? "B" : "A");
        assertEquals(
            "damaged",
            LogicPlan.unpack(flipped)
                .error());
        assertEquals(
            "toolarge",
            LogicPlan.unpack(LogicPlan.HEADER + "\n" + new String(new char[LogicPlan.MAX_TEXT]).replace('\0', 'x'))
                .error());
        assertNull(
            LogicPlan.unpack(rawPlanText())
                .error());
    }

    private static String rawPlanText() {
        return LogicPlan.HEADER + "\nN 1 const 0 0 value=1\n";
    }

    @Test
    void parsePosBoundsAndText() {
        LogicPlan.Vec3i pos = LogicPlan.parsePos(" 1, -2, 3 ");
        assertNotNull(pos);
        assertEquals(1, pos.x);
        assertEquals(-2, pos.y);
        assertEquals(3, pos.z);
        assertEquals("1,-2,3", LogicPlan.posText(pos));
        assertNull(LogicPlan.parsePos(null));
        assertNull(LogicPlan.parsePos(""));
        assertNull(LogicPlan.parsePos("1,2"));
        assertNull(LogicPlan.parsePos("a,2,3"));
        assertNull(LogicPlan.parsePos("30000001,0,0"));
        assertNull(LogicPlan.parsePos("0,4097,0"));
    }

    @Test
    void routeEntriesEncodeDecodeClampAndComments() {
        LogicItemKey ruby = LogicItemKey.ofStack(LogicTestSupport.stack(LogicTestSupport.RUBY, 1));
        LogicItemKey gem = LogicItemKey.ofStack(LogicTestSupport.stack(LogicTestSupport.EMERALD_TEST, 1));
        assertNotNull(ruby);
        LogicPlan.RouteEntry own = new LogicPlan.RouteEntry(
            ruby,
            null,
            "minecraft:furnace",
            4,
            java.util.Collections.singletonList(gem),
            java.util.Collections.singletonList(Integer.valueOf(3)));
        String ownText = own.encode();
        LogicPlan.RouteEntry back = LogicPlan.RouteEntry.decode(ownText);
        assertNotNull(back);
        assertTrue(back.own());
        assertEquals("minecraft:furnace", back.category());
        assertEquals(4, back.count());
        assertEquals(
            1,
            back.inputs()
                .size());
        assertEquals(
            gem,
            back.inputs()
                .get(0));
        assertEquals(
            3,
            back.counts()
                .get(0)
                .intValue());
        assertNull(LogicPlan.RouteEntry.decode("O\tminecraft:crafting\t" + ruby.encode() + "\t1\t"));
        LogicPlan.RouteEntry clamped = LogicPlan.RouteEntry
            .decode("O\tminecraft:furnace\t" + ruby.encode() + "\t9999\t" + gem.encode() + "\t0");
        assertNotNull(clamped);
        assertEquals(4096, clamped.count());
        assertEquals(
            1,
            clamped.counts()
                .get(0)
                .intValue());
        LogicPlan.RouteEntry known = new LogicPlan.RouteEntry(ruby, "minecraft:crafting/1", null, 0, null, null);
        LogicPlan.RouteEntry knownBack = LogicPlan.RouteEntry.decode(known.encode());
        assertNotNull(knownBack);
        assertFalse(knownBack.own());
        assertEquals("minecraft:crafting/1", knownBack.recipeId());
        assertNull(LogicPlan.RouteEntry.decode("R\tmissing\tid"));
        assertNull(LogicPlan.RouteEntry.decode("X"));

        LogicPlan.Node node = new LogicPlan.Node(7, "route", 0, 0);
        List<LogicPlan.RouteEntry> entries = new ArrayList<LogicPlan.RouteEntry>();
        entries.add(own);
        entries.add(known);
        LogicPlan.setRouteEntries(node, entries);
        assertEquals(
            2,
            LogicPlan.routeEntries(node)
                .size());
        assertEquals("2", node.param("n"));
        assertFalse(
            LogicPlan.routeText(node)
                .isEmpty());
        assertTrue(LogicPlan.isOwnRecipeId("scc:logic/7/0"));
        LogicPlan.setRouteEntries(node, null);
        assertTrue(
            LogicPlan.routeEntries(node)
                .isEmpty());
    }

    @Test
    void ownCategoryRulesRejectPluginInternalAndBadNames() {
        assertTrue(LogicPlan.ownCategoryAllowed("minecraft:furnace"));
        assertTrue(LogicPlan.ownCategoryAllowed("gregtech:blast_furnace"));
        assertFalse(LogicPlan.ownCategoryAllowed(null));
        assertFalse(LogicPlan.ownCategoryAllowed(""));
        assertFalse(LogicPlan.ownCategoryAllowed("no_namespace"));
        assertFalse(LogicPlan.ownCategoryAllowed("minecraft:crafting"));
        assertFalse(LogicPlan.ownCategoryAllowed("scc:extra"));
        assertFalse(LogicPlan.ownCategoryAllowed("scc:custom"));
        assertFalse(LogicPlan.ownCategoryAllowed("scc:logic/x"));
        assertFalse(LogicPlan.ownCategoryAllowed("bad name"));
        assertFalse(LogicPlan.ownCategoryAllowed("ns:"));
    }

    @Test
    void missingModsCountsUnknownItemsAndFluids() {
        LogicPlan plan = new LogicPlan();
        LogicPlan.Node stock = node(plan, "stock", 1);
        stock.params.put("item", "missingmod:thing");
        LogicPlan.Node route = node(plan, "route", 2);
        route.params.put("n", "1");
        route.params.put("e0", "R\tothermod:item\tid");
        LogicPlan.Node stock2 = node(plan, "stock", 3);
        stock2.params.put("item", "logic_test:ruby");
        java.util.Map<String, Integer> missing = LogicPlan.missingMods(plan);
        assertEquals(Integer.valueOf(1), missing.get("missingmod"));
        assertEquals(Integer.valueOf(1), missing.get("othermod"));
        assertFalse(missing.containsKey("logic_test"));
    }
}
