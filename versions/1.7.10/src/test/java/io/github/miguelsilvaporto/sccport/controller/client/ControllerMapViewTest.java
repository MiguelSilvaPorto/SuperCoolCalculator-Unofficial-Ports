package io.github.miguelsilvaporto.sccport.controller.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerSyncData;

class ControllerMapViewTest {

    private static ControllerSyncData data(ControllerSyncData.MapSite... extra) {
        List<ControllerSyncData.MapSite> sites = new java.util.ArrayList<ControllerSyncData.MapSite>();
        sites.add(new ControllerSyncData.MapSite(0, 64, 0, "controller", "Controller"));
        sites.add(new ControllerSyncData.MapSite(1, 64, 0, "cable", "Cable"));
        sites.add(new ControllerSyncData.MapSite(2, 64, 0, "storage", "Chest"));
        sites.add(new ControllerSyncData.MapSite(2, 64, 2, "terminal", "Terminal"));
        sites.add(new ControllerSyncData.MapSite(3, 64, 2, "machine", "Furnace"));
        sites.addAll(Arrays.asList(extra));
        return new ControllerSyncData("", "", 0, 0, Collections.<String>emptyList(), sites, 0, false);
    }

    @Test
    void linksProjectionHitTestingPanZoomFitAndTopViewWork() {
        ControllerMapView view = new ControllerMapView();
        ControllerSyncData data = data();
        view.open(data, 0, 64, 0, 0, 0, 220, 160, true);
        assertEquals(data, view.data());
        assertEquals(
            5,
            view.sites()
                .size());
        assertEquals(
            3,
            view.links()
                .size(),
            "adjacent horizontal sites and the vertical two-rung pair");
        for (ControllerMapView.Link link : view.links()) {
            ControllerSyncData.MapSite a = data.getMapSites()
                .get(link.a);
            ControllerSyncData.MapSite b = data.getMapSites()
                .get(link.b);
            int dx = Math.abs(a.x() - b.x());
            int dy = Math.abs(a.y() - b.y());
            int dz = Math.abs(a.z() - b.z());
            assertTrue(dx + dy + dz == 1 || dx == 0 && dz == 0 && dy <= 2);
        }
        for (int i = 0; i < 5; i++) {
            assertTrue(view.nodeX(i) >= 0 && view.nodeX(i) <= 220, "node x inside the panel");
            assertTrue(view.nodeY(i) >= 0 && view.nodeY(i) <= 160, "node y inside the panel");
        }
        view.fit();
        assertTrue(view.topView());
        int hit = view.hit(view.nodeX(0), view.nodeY(0));
        assertEquals(0, hit);
        assertTrue(view.mousePressed(view.nodeX(0), view.nodeY(0), 0));
        assertEquals(0, view.selected());
        assertNotNull(view.tooltip(view.nodeX(0), view.nodeY(0)));
        assertEquals(
            4,
            view.tooltipFor(0)
                .size());

        // Dragging empty space pans every node by the same delta.
        double beforeX = view.nodeX(1);
        double beforeY = view.nodeY(1);
        assertTrue(view.mousePressed(200, 150, 0));
        view.mouseDragged(212, 165);
        assertTrue(view.isMovedWhileDragging());
        assertEquals(beforeX + 12.0D, view.nodeX(1), 0.001D);
        assertEquals(beforeY + 15.0D, view.nodeY(1), 0.001D);
        view.mouseReleased();
        assertTrue(view.mousePressed(0, 0, 0));
        assertFalse(view.isMovedWhileDragging());
        view.mouseReleased();

        // Wheel zoom changes scale only inside the map.
        float zoom = view.zoom();
        assertFalse(view.mouseScrolled(-10, -10, 1));
        assertTrue(view.mouseScrolled(100, 80, 1));
        assertTrue(view.zoom() > zoom);
        assertTrue(view.mouseScrolled(100, 80, -1));

        // Right-drag rotates in angled mode; Top view switches immediately.
        view.toggleTopView();
        assertFalse(view.topView());
        view.mousePressed(100, 80, 2);
        view.mouseDragged(140, 80);
        view.mouseReleased();
        view.toggleTopView();
        assertTrue(view.topView());
        assertTrue(view.mousePressed(100, 80, 0));
        view.mouseReleased();
        assertFalse(view.mousePressed(-1, -1, 0));

        // Resize keeps the view valid and empty data never crashes.
        view.resize(5, 5, 120, 90);
        assertEquals(5, view.left());
        assertEquals(120, view.width());
        assertEquals(
            3,
            view.links()
                .size());
        ControllerMapView empty = new ControllerMapView();
        empty.open(
            new ControllerSyncData(
                "",
                "",
                0,
                0,
                Collections.<String>emptyList(),
                Collections.<ControllerSyncData.MapSite>emptyList(),
                0,
                false),
            0,
            64,
            0,
            0,
            0,
            80,
            60,
            true);
        assertEquals(1.0F, empty.zoom());
        assertNull(empty.tooltip(10, 10));
        assertEquals(-1, empty.hit(10, 10));

        // Long vertical links up to two blocks count; wider gaps do not.
        ControllerMapView far = new ControllerMapView();
        far.open(
            data(
                new ControllerSyncData.MapSite(9, 64, 0, "cable", "Far"),
                new ControllerSyncData.MapSite(0, 62, 0, "wireless", "Two up"),
                new ControllerSyncData.MapSite(0, 59, 0, "wireless", "Too far")),
            0,
            64,
            0,
            0,
            0,
            220,
            160,
            true);
        assertEquals(
            4,
            far.links()
                .size());
    }

    @Test
    void kindKeysAreStableAndUnknownKindsFallBack() {
        assertEquals("scc.constellation.kind.bus", ControllerMapView.kindKey("bus"));
        assertEquals("scc.constellation.kind.cable", ControllerMapView.kindKey("cable"));
        assertEquals("scc.constellation.kind.storage", ControllerMapView.kindKey("storage"));
        assertEquals("scc.constellation.kind.terminal", ControllerMapView.kindKey("terminal"));
        assertEquals("scc.constellation.kind.controller", ControllerMapView.kindKey("controller"));
        assertEquals("scc.constellation.kind.wireless", ControllerMapView.kindKey("wireless"));
        assertEquals("scc.constellation.kind.star", ControllerMapView.kindKey("star"));
        assertEquals("scc.constellation.kind.gate", ControllerMapView.kindKey("gate"));
        assertEquals("scc.constellation.kind.machine", ControllerMapView.kindKey("anything"));
    }
}
