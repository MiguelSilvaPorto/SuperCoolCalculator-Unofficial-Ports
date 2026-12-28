package io.github.miguelsilvaporto.sccport.controller.client;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerSyncData;

class ControllerMapFitTest {

    @Test
    void smallNetworkIsSpreadWhenTheMapTabOpensWithoutExplicitFit() {
        List<ControllerSyncData.MapSite> sites = new ArrayList<ControllerSyncData.MapSite>();
        sites.add(new ControllerSyncData.MapSite(0, 64, 0, "controller", "Controller"));
        sites.add(new ControllerSyncData.MapSite(1, 64, 0, "cable", "Cable"));
        sites.add(new ControllerSyncData.MapSite(2, 64, 0, "storage", "Chest"));
        sites.add(new ControllerSyncData.MapSite(2, 64, 2, "terminal", "Terminal"));
        sites.add(new ControllerSyncData.MapSite(3, 64, 2, "machine", "Furnace"));
        ControllerSyncData data = new ControllerSyncData(
            "",
            "",
            0,
            0,
            Collections.<String>emptyList(),
            sites,
            0,
            false);
        ControllerMapView view = new ControllerMapView();
        view.open(data, 0, 64, 0, 0, 0, 214, 142, false);
        double spanX = Math.abs(view.nodeX(4) - view.nodeX(0));
        double spanY = Math.abs(view.nodeY(3) - view.nodeY(0));
        assertTrue(spanX > 60.0D, "small network is a blot: x span " + spanX);
        assertTrue(spanY > 40.0D, "small network is a blot: y span " + spanY);
        for (int i = 0; i < sites.size(); i++) {
            assertTrue(view.nodeX(i) >= 0 && view.nodeX(i) <= 214, "node outside map: x " + view.nodeX(i));
            assertTrue(view.nodeY(i) >= 0 && view.nodeY(i) <= 142, "node outside map: y " + view.nodeY(i));
        }
    }
}
