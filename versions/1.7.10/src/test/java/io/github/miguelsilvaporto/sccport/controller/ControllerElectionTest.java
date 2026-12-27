package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class ControllerElectionTest {

    @Test
    void firstControllerByDimensionThenPositionLeadsAndOthersRest() {
        ControllerElection.Node overworldFar = new ControllerElection.Node("minecraft:overworld", 900L, "far");
        ControllerElection.Node nether = new ControllerElection.Node("minecraft:the_nether", 1L, "nether");
        ControllerElection.Node overworldNear = new ControllerElection.Node("minecraft:overworld", 100L, "near");
        List<ControllerElection.Node> nodes = Arrays.asList(overworldFar, nether, overworldNear);

        ControllerElection.Result result = ControllerElection.elect(nodes);
        assertTrue(result.hasLeader());
        assertEquals(overworldNear, result.leader());
        assertEquals(
            2,
            result.resting()
                .size());
        assertTrue(
            result.resting()
                .contains(overworldFar));
        assertTrue(
            result.resting()
                .contains(nether));

        List<ControllerElection.Node> reversed = new ArrayList<ControllerElection.Node>();
        reversed.add(overworldNear);
        reversed.add(nether);
        reversed.add(overworldFar);
        assertEquals(
            overworldNear,
            ControllerElection.elect(reversed)
                .leader());
        assertTrue(ControllerElection.isLeader(overworldNear, reversed));
        assertFalse(ControllerElection.isLeader(nether, reversed));
    }

    @Test
    void removingTheLeaderLetsTheNextControllerLead() {
        ControllerElection.Node a = new ControllerElection.Node("minecraft:overworld", 10L, "a");
        ControllerElection.Node b = new ControllerElection.Node("minecraft:overworld", 20L, "b");
        ControllerElection.Node c = new ControllerElection.Node("minecraft:overworld", 30L, "c");
        List<ControllerElection.Node> nodes = new ArrayList<ControllerElection.Node>();
        nodes.add(c);
        nodes.add(a);
        nodes.add(b);
        assertEquals(
            a,
            ControllerElection.elect(nodes)
                .leader());
        nodes.remove(a);
        assertEquals(
            b,
            ControllerElection.elect(nodes)
                .leader());
        nodes.remove(b);
        assertEquals(
            c,
            ControllerElection.elect(nodes)
                .leader());
        assertEquals(
            0,
            ControllerElection.elect(nodes)
                .resting()
                .size());
    }

    @Test
    void noControllersMeansNoLeader() {
        ControllerElection.Result empty = ControllerElection.elect(null);
        assertFalse(empty.hasLeader());
        assertNull(empty.leader());
        assertTrue(
            empty.resting()
                .isEmpty());
        assertNull(ControllerElection.leader(new ArrayList<ControllerElection.Node>()));
    }
}
