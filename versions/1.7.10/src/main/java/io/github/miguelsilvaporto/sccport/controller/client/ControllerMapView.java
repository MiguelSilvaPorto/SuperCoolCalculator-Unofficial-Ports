/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Top-down / angled live network map view adapted from the original ConstellationView: sites,
 * links, pan, zoom, fit, top view, selection and tooltips. No chunk loading is involved.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.controller.client;

import java.util.ArrayList;
import java.util.List;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.SccGui;
import io.github.miguelsilvaporto.sccport.controller.ControllerSyncData;

/** Pure projection and hit testing of the controller Map tab. */
@SideOnly(Side.CLIENT)
public final class ControllerMapView {

    public static final class Link {

        public final int a;
        public final int b;

        Link(int a, int b) {
            this.a = a;
            this.b = b;
        }
    }

    private ControllerSyncData data;
    private int controllerX;
    private int controllerY;
    private int controllerZ;
    private int left;
    private int top;
    private int width;
    private int height;
    private int centerX;
    private int centerY;
    private float zoom = 1.0F;
    private float panX;
    private float panY;
    private boolean topView = true;
    private int selected = -1;
    private double[] screenX = new double[0];
    private double[] screenY = new double[0];
    private final List<Link> links = new ArrayList<Link>();
    private boolean dragging;
    private boolean turning;
    private double turnStartX;
    private float turnStartYaw;
    private float yaw;
    private double dragStartX;
    private double dragStartY;
    private float dragPanX;
    private float dragPanY;
    private boolean movedWhileDragging;

    public void open(ControllerSyncData data, int controllerX, int controllerY, int controllerZ, int left, int top,
        int width, int height, boolean fit) {
        boolean firstOpen = this.data == null;
        this.data = data;
        this.controllerX = controllerX;
        this.controllerY = controllerY;
        this.controllerZ = controllerZ;
        this.left = left;
        this.top = top;
        this.width = Math.max(20, width);
        this.height = Math.max(20, height);
        this.centerX = controllerX;
        this.centerY = controllerZ;
        this.selected = -1;
        rebuildLinks();
        if (fit || firstOpen) {
            fit();
        } else {
            layout();
        }
    }

    public void resize(int left, int top, int width, int height) {
        this.left = left;
        this.top = top;
        this.width = Math.max(20, width);
        this.height = Math.max(20, height);
        layout();
    }

    public ControllerSyncData data() {
        return data;
    }

    public List<ControllerSyncData.MapSite> sites() {
        return data == null ? java.util.Collections.<ControllerSyncData.MapSite>emptyList() : data.getMapSites();
    }

    public List<Link> links() {
        return links;
    }

    public int selected() {
        return selected;
    }

    public boolean topView() {
        return topView;
    }

    public float zoom() {
        return zoom;
    }

    public void fit() {
        List<ControllerSyncData.MapSite> list = sites();
        if (list.isEmpty()) {
            centerX = controllerX;
            centerY = controllerZ;
            zoom = 1.0F;
            panX = 0.0F;
            panY = 0.0F;
            layout();
            return;
        }
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (ControllerSyncData.MapSite site : list) {
            minX = Math.min(minX, site.x());
            maxX = Math.max(maxX, site.x());
            minZ = Math.min(minZ, site.z());
            maxZ = Math.max(maxZ, site.z());
        }
        centerX = (minX + maxX) / 2;
        centerY = (minZ + maxZ) / 2;
        float spanX = Math.max(2.0F, (maxX - minX) * (topView ? 1.0F : 1.5F));
        float spanZ = Math.max(2.0F, (maxZ - minZ) * (topView ? 1.0F : 1.2F) + Math.abs(maxZ - minZ) * 0.25F);
        float base = baseScale();
        float fitScale = Math.min((width - 16.0F) / spanX, (height - 16.0F) / spanZ);
        zoom = Math.max(1.0F, Math.min(8.0F, fitScale / Math.max(0.0001F, base)));
        panX = 0.0F;
        panY = 0.0F;
        layout();
    }

    public void resetToController() {
        centerX = controllerX;
        centerY = controllerZ;
        zoom = 1.0F;
        panX = 0.0F;
        panY = 0.0F;
        layout();
    }

    public void toggleTopView() {
        topView = !topView;
        layout();
    }

    private float baseScale() {
        return Math.max(1.0F, Math.min(8.0F, Math.min(width, height) / 42.0F));
    }

    private void rebuildLinks() {
        links.clear();
        List<ControllerSyncData.MapSite> list = sites();
        for (int i = 0; i < list.size() && links.size() < 600; i++) {
            ControllerSyncData.MapSite a = list.get(i);
            for (int j = i + 1; j < list.size() && links.size() < 600; j++) {
                ControllerSyncData.MapSite b = list.get(j);
                int dx = Math.abs(a.x() - b.x());
                int dy = Math.abs(a.y() - b.y());
                int dz = Math.abs(a.z() - b.z());
                int sum = dx + dy + dz;
                if (sum == 1 || (dx == 0 && dz == 0 && dy <= 2)) {
                    links.add(new Link(i, j));
                }
            }
        }
    }

    private void layout() {
        if (data == null) {
            screenX = new double[0];
            screenY = new double[0];
            return;
        }
        List<ControllerSyncData.MapSite> list = data.getMapSites();
        screenX = new double[list.size()];
        screenY = new double[list.size()];
        float scale = baseScale() * zoom;
        double cx = left + width / 2.0D + panX;
        double cy = top + height / 2.0D + panY;
        for (int i = 0; i < list.size(); i++) {
            ControllerSyncData.MapSite site = list.get(i);
            double dx = site.x() - centerX;
            double dy = site.y() - controllerY;
            double dz = site.z() - centerY;
            double px;
            double py;
            if (topView) {
                px = dx * scale;
                py = dz * scale;
            } else {
                double cos = Math.cos(yaw);
                double sin = Math.sin(yaw);
                double rx = dx * cos - dz * sin;
                double rz = dx * sin + dz * cos;
                px = (rx - rz * 0.55D) * scale;
                py = (rz * 0.55D - dy * 0.35D) * scale;
            }
            screenX[i] = cx + px;
            screenY[i] = cy + py;
        }
    }

    public double nodeX(int index) {
        return index >= 0 && index < screenX.length ? screenX[index] : 0.0D;
    }

    public double nodeY(int index) {
        return index >= 0 && index < screenY.length ? screenY[index] : 0.0D;
    }

    public boolean inside(double mouseX, double mouseY) {
        return mouseX >= left && mouseX < left + width && mouseY >= top && mouseY < top + height;
    }

    public int hit(double mouseX, double mouseY) {
        int best = -1;
        double bestDistance = 7.0D * 7.0D;
        for (int i = 0; i < screenX.length; i++) {
            double dx = mouseX - screenX[i];
            double dy = mouseY - screenY[i];
            double distance = dx * dx + dy * dy;
            if (distance <= bestDistance) {
                best = i;
                bestDistance = distance;
            }
        }
        return best;
    }

    public boolean mousePressed(double mouseX, double mouseY, int button) {
        if (!inside(mouseX, mouseY)) {
            return false;
        }
        if (button == 2) {
            turning = true;
            turnStartX = mouseX;
            turnStartYaw = yaw;
            return true;
        }
        if (button == 0) {
            int hit = hit(mouseX, mouseY);
            if (hit >= 0) {
                selected = hit;
                return true;
            }
            dragging = true;
            dragStartX = mouseX;
            dragStartY = mouseY;
            dragPanX = panX;
            dragPanY = panY;
            movedWhileDragging = false;
        }
        return true;
    }

    public void mouseDragged(double mouseX, double mouseY) {
        if (turning) {
            yaw = turnStartYaw + (float) (mouseX - turnStartX) * 0.012F;
            layout();
            return;
        }
        if (!dragging) {
            return;
        }
        double dx = mouseX - dragStartX;
        double dy = mouseY - dragStartY;
        if (Math.abs(dx) + Math.abs(dy) > 1.5D) {
            movedWhileDragging = true;
        }
        panX = dragPanX + (float) dx;
        panY = dragPanY + (float) dy;
        layout();
    }

    public void mouseReleased() {
        dragging = false;
        turning = false;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, int wheel) {
        if (wheel == 0 || !inside(mouseX, mouseY)) {
            return false;
        }
        float old = zoom;
        zoom = Math.max(0.5F, Math.min(12.0F, zoom * (wheel > 0 ? 1.18F : 1.0F / 1.18F)));
        if (zoom != old) {
            layout();
        }
        return true;
    }

    public static String kindKey(String kind) {
        if ("bus".equals(kind)) {
            return "scc.constellation.kind.bus";
        }
        if ("cable".equals(kind)) {
            return "scc.constellation.kind.cable";
        }
        if ("storage".equals(kind)) {
            return "scc.constellation.kind.storage";
        }
        if ("terminal".equals(kind)) {
            return "scc.constellation.kind.terminal";
        }
        if ("controller".equals(kind)) {
            return "scc.constellation.kind.controller";
        }
        if ("wireless".equals(kind)) {
            return "scc.constellation.kind.wireless";
        }
        if ("star".equals(kind)) {
            return "scc.constellation.kind.star";
        }
        if ("gate".equals(kind)) {
            return "scc.constellation.kind.gate";
        }
        return "scc.constellation.kind.machine";
    }

    public static String kindName(String kind) {
        return ControllerUi.tr(kindKey(kind), kind == null ? "Machine" : kind);
    }

    public static int kindColour(String kind) {
        if ("cable".equals(kind) || "bus".equals(kind)) {
            return SccGui.ACCENT;
        }
        if ("storage".equals(kind)) {
            return SccGui.GOOD;
        }
        if ("terminal".equals(kind) || "controller".equals(kind)) {
            return SccGui.WARN;
        }
        if ("star".equals(kind)) {
            return 0xFFE07BF0;
        }
        if ("wireless".equals(kind)) {
            return 0xFF7CE38B;
        }
        return SccGui.TEXT;
    }

    public List<String> tooltip(double mouseX, double mouseY) {
        int index = hit(mouseX, mouseY);
        if (index < 0) {
            return null;
        }
        return tooltipFor(index);
    }

    public List<String> tooltipFor(int index) {
        List<ControllerSyncData.MapSite> list = sites();
        if (index < 0 || index >= list.size()) {
            return null;
        }
        ControllerSyncData.MapSite site = list.get(index);
        List<String> lines = new ArrayList<String>();
        lines.add(
            "\u00a7f" + (site.name()
                .isEmpty() ? kindName(site.kind()) : site.name()));
        lines.add("\u00a77" + kindName(site.kind()));
        lines.add(
            "\u00a77" + ControllerUi.tr(
                "scc.constellation.pos",
                "At %s, %s, %s",
                Integer.valueOf(site.x()),
                Integer.valueOf(site.y()),
                Integer.valueOf(site.z())));
        lines.add("\u00a78" + ControllerUi.tr("scc.constellation.help", "Drag: move - Wheel: zoom - Right-drag: turn"));
        return lines;
    }

    public boolean isMovedWhileDragging() {
        return movedWhileDragging;
    }

    public int left() {
        return left;
    }

    public int top() {
        return top;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }
}
