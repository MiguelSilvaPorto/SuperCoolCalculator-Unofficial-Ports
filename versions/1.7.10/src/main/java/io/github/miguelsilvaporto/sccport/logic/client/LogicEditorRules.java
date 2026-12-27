/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure layout, zoom, hit-test and link rules of the Logic Calculator editor, ported from the
 * numbers of Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/LogicEditorScreen.java. Kept free of Minecraft classes for tests.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic.client;

import java.util.List;

import io.github.miguelsilvaporto.sccport.logic.LogicPlan;

/** Window constants and pure canvas rules of the node editor. */
public final class LogicEditorRules {

    public static final int PAL_W = 120;
    public static final int INS_W = 168;
    public static final int RAIL = 12;
    public static final int STATUS_H = 13;
    public static final int NODE_W = 112;
    public static final int HEAD = 14;
    public static final int ROW = 11;
    public static final int ITEM_H = 21;
    public static final int BIG_H = 18;
    public static final int GRID = 24;
    public static final int PAL_ROW = 15;
    public static final int PAL_TOP = 19;
    public static final int TPL_ROW = 30;
    public static final int LIB_ROW = 24;
    public static final int CHAIN_CELL = 84;
    public static final int CHAIN_H = 52;
    public static final double MIN_ZOOM = 0.3D;
    public static final double MAX_ZOOM = 2.0D;
    public static final double ZOOM_IN = 1.15D;
    public static final double ZOOM_OUT = 1.0D / 1.15D;
    public static final long SAVE_DELAY_MS = 450L;
    public static final int HELP_OVERLAY_W = 470;
    public static final int HELP_OVERLAY_H = 300;
    public static final int LIST_OVERLAY_W = 540;
    public static final int LIST_OVERLAY_H = 310;
    public static final int PICK_CALC_W = 300;
    public static final int ROUTE_W = 560;
    public static final int ROUTE_H = 310;
    public static final int[] NOTE_RGB = { 13220234, 6281464, 11832575, 15909198, 8118415 };

    public static final int TEXT = -1511947;
    public static final int MUTED = -7497813;
    public static final int ACCENT = -10499592;
    public static final int GOOD = -8660849;
    public static final int WARN = -868018;
    public static final int BAD = -1019528;
    public static final int OFF_TEXT = -4668714;
    public static final int ON_TEXT = -4589882;

    public static final int SOURCE_RGB = 6281464;
    public static final int LOGIC_RGB = 11832575;
    public static final int ACTION_RGB = 15909198;
    public static final int ROUTE_RGB = 8118415;
    public static final int NOTE_DEFAULT_RGB = 13220234;

    private LogicEditorRules() {}

    public static int kindRgb(LogicPlan.Kind kind) {
        if (kind == null) {
            return NOTE_DEFAULT_RGB;
        }
        switch (kind) {
            case SOURCE:
                return SOURCE_RGB;
            case LOGIC:
                return LOGIC_RGB;
            case ACTION:
                return ACTION_RGB;
            case ROUTE:
                return ROUTE_RGB;
            case NOTE:
            default:
                return NOTE_DEFAULT_RGB;
        }
    }

    public static int noteRgb(LogicPlan.Node node) {
        long color = node == null ? 0L : node.num("color");
        int index = (int) color;
        if (index < 0 || index >= NOTE_RGB.length) {
            return NOTE_RGB[0];
        }
        return NOTE_RGB[index];
    }

    public static boolean hasItem(LogicPlan.Node node) {
        LogicPlan.Type type = node == null ? null : node.kind();
        return type != null && type.paramDefault("item") != null;
    }

    public static boolean hasSummary(LogicPlan.Node node) {
        if (node == null) {
            return false;
        }
        switch (node.type) {
            case "clock":
            case "daytime":
            case "const":
            case "compare":
            case "math":
            case "delay":
            case "order":
            case "redstone_out":
            case "message":
            case "machine":
            case "jobend":
            case "radio_rx":
            case "radio_tx":
            case "player":
            case "blink":
            case "calc":
            case "surplus":
                return true;
            default:
                return false;
        }
    }

    public static int routeLines(LogicPlan.Node node) {
        if (node == null || !"route".equals(node.type)) {
            return 0;
        }
        int entries = LogicPlan.routeEntries(node)
            .size();
        return Math.max(1, Math.min(5, entries));
    }

    public static int bodyTop(LogicPlan.Node node) {
        int top = 17;
        if (hasItem(node)) {
            top += ITEM_H;
        }
        if (hasSummary(node)) {
            top += ROW;
        }
        if (node != null && "display".equals(node.type)) {
            top += BIG_H;
        }
        return top + routeLines(node) * ROW;
    }

    public static int nodeWidth(LogicPlan.Node node) {
        if (node == null) {
            return NODE_W;
        }
        if ("note".equals(node.type)) {
            return (int) Math.max(96L, Math.min(360L, node.num("w")));
        }
        return NODE_W;
    }

    public static int noteHeight(int lines) {
        return Math.max(24, Math.max(1, lines) * 10 + 10);
    }

    public static int nodeHeight(LogicPlan.Node node, int noteLines) {
        if (node == null) {
            return 24;
        }
        if ("note".equals(node.type)) {
            return noteHeight(noteLines);
        }
        LogicPlan.Type type = node.kind();
        int ports = type == null ? 1 : Math.max(1, Math.max(type.ins().length, type.outs().length));
        return bodyTop(node) + ports * ROW + 3;
    }

    public static int portY(LogicPlan.Node node, int index) {
        return node.y + bodyTop(node) + index * ROW + 5;
    }

    public static int snap(double world) {
        return (int) Math.round(world / 4.0D) * 4;
    }

    public static int clampCoord(int value) {
        return Math.max(-20000, Math.min(20000, value));
    }

    public static double clampZoom(double zoom) {
        if (Double.isNaN(zoom)) {
            return 1.0D;
        }
        return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom));
    }

    public static double zoomStep(double zoom, double wheel) {
        if (wheel == 0.0D) {
            return clampZoom(zoom);
        }
        double factor = wheel > 0.0D ? ZOOM_IN : ZOOM_OUT;
        return clampZoom(zoom * factor);
    }

    public static double portHitRadius(double zoom) {
        double safe = zoom <= 0.0D ? 1.0D : zoom;
        return Math.max(5.0D, 6.0D / safe);
    }

    /** A port hit: {nodeId, index, 1 for output / 0 for input}, or null. */
    public static int[] portAt(List<LogicPlan.Node> nodes, double worldX, double worldY, double zoom,
        java.util.function.ToIntFunction<LogicPlan.Node> noteLines) {
        double radius = portHitRadius(zoom);
        for (int i = nodes.size() - 1; i >= 0; i--) {
            LogicPlan.Node node = nodes.get(i);
            LogicPlan.Type type = node.kind();
            if (type == null) {
                continue;
            }
            for (int out = 0; out < type.outs().length; out++) {
                if (Math.abs(worldX - (node.x + nodeWidth(node))) <= radius
                    && Math.abs(worldY - portY(node, out)) <= radius) {
                    return new int[] { node.id, out, 1 };
                }
            }
            for (int in = 0; in < type.ins().length; in++) {
                if (Math.abs(worldX - node.x) <= radius && Math.abs(worldY - portY(node, in)) <= radius) {
                    return new int[] { node.id, in, 0 };
                }
            }
        }
        return null;
    }

    public static LogicPlan.Node nodeAt(List<LogicPlan.Node> nodes, double worldX, double worldY,
        java.util.function.ToIntFunction<LogicPlan.Node> noteLines) {
        for (int i = nodes.size() - 1; i >= 0; i--) {
            LogicPlan.Node node = nodes.get(i);
            int width = nodeWidth(node);
            int height = nodeHeight(node, noteLines.applyAsInt(node));
            if (worldX >= node.x && worldX < node.x + width && worldY >= node.y && worldY < node.y + height) {
                return node;
            }
        }
        return null;
    }

    /**
     * Checks linking an output to an input; the new link replaces an existing link at the same
     * input. Returns null when valid, otherwise the plan validation error key.
     */
    public static String linkError(LogicPlan plan, LogicPlan.Node from, int out, LogicPlan.Node to, int in) {
        if (plan == null || from == null || to == null || from.kind() == null || to.kind() == null) {
            return "link";
        }
        if (from.id == to.id) {
            return "link";
        }
        LogicPlan.Type fromType = from.kind();
        LogicPlan.Type toType = to.kind();
        if (out < 0 || out >= fromType.outs().length) {
            return "link";
        }
        if (in < 0 || in >= toType.ins().length) {
            return "link";
        }
        boolean fromRoute = fromType.kind() == LogicPlan.Kind.ROUTE;
        boolean toRoute = "route".equals(toType.ins()[in]);
        if (fromRoute != toRoute) {
            return "routelink";
        }
        LogicPlan copy = plan.copy();
        java.util.Iterator<LogicPlan.Link> iterator = copy.links.iterator();
        while (iterator.hasNext()) {
            LogicPlan.Link link = iterator.next();
            if (link.to() == to.id && link.in() == in) {
                iterator.remove();
            }
        }
        copy.links.add(new LogicPlan.Link(from.id, out, to.id, in));
        return copy.validate();
    }

    /** 3x3 CSS-style fit: returns {zoom, panX, panY} for a plan inside a canvas of cw x ch. */
    public static double[] fit(List<LogicPlan.Node> nodes, double canvasWidth, double canvasHeight, double maxZoom,
        java.util.function.ToIntFunction<LogicPlan.Node> noteLines) {
        if (nodes == null || nodes.isEmpty()) {
            return new double[] { 1.0D, 0.0D, 0.0D };
        }
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (LogicPlan.Node node : nodes) {
            minX = Math.min(minX, node.x);
            minY = Math.min(minY, node.y);
            maxX = Math.max(maxX, node.x + nodeWidth(node));
            maxY = Math.max(maxY, node.y + nodeHeight(node, noteLines.applyAsInt(node)));
        }
        double width = Math.max(1.0D, maxX - minX + 40.0D);
        double height = Math.max(1.0D, maxY - minY + 40.0D);
        double zoom = Math.max(MIN_ZOOM, Math.min(maxZoom, Math.min(canvasWidth / width, canvasHeight / height)));
        double panX = -((minX + maxX) / 2.0D) * zoom;
        double panY = -((minY + maxY) / 2.0D) * zoom;
        return new double[] { zoom, panX, panY };
    }

    /** Keeps the world point under the cursor fixed while zoom changes. */
    public static double[] zoomAround(double zoom, double panX, double panY, double canvasCenterX, double canvasCenterY,
        double mouseX, double mouseY, double wheel) {
        double next = zoomStep(zoom, wheel);
        if (next == zoom) {
            return new double[] { zoom, panX, panY };
        }
        double worldX = (mouseX - canvasCenterX - panX) / zoom;
        double worldY = (mouseY - canvasCenterY - panY) / zoom;
        double nextPanX = mouseX - canvasCenterX - worldX * next;
        double nextPanY = mouseY - canvasCenterY - worldY * next;
        return new double[] { next, nextPanX, nextPanY };
    }

    /** True when two world-space rectangles intersect. */
    public static boolean intersects(int ax, int ay, int aw, int ah, int bx, int by, int bw, int bh) {
        return ax < bx + bw && ax + aw > bx && ay < by + bh && ay + ah > by;
    }
}
