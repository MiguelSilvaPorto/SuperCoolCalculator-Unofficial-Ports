/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recipe flow window with sequence, target map, redstone/energy/look chips and templates,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/CustomFlowScreen.java and CustomFlowDraft.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.block.Block;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.StatCollector;
import net.minecraftforge.fluids.Fluid;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.RecipeFlow;
import io.github.miguelsilvaporto.sccport.processing.CustomFlowDraft;
import io.github.miguelsilvaporto.sccport.processing.ProcessingActionMessage;
import io.github.miguelsilvaporto.sccport.processing.ProcessingClientState;
import io.github.miguelsilvaporto.sccport.processing.ProcessingNetwork;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;

/** Client window of the recipe flow and targets. */
@SideOnly(Side.CLIENT)
public final class CustomFlowScreen extends GuiScreen {

    private static final String[] TABS = { "flow", "targets", "time", "energy", "look" };

    private final CustomRecipeScreen parent;
    private final CustomFlowDraft d;
    private int selected = -1;
    private boolean linkMode;
    private int rotation;
    private boolean templatesOpen;
    private boolean editingName;
    private String typed = "";
    private int tab;
    private int panelW;
    private int panelH;
    private int left;
    private int top;
    private int seqX;
    private int seqY;
    private int seqW;
    private int seqH;
    private int mapX;
    private int mapY;
    private int mapW;
    private int mapH;
    private int insY;
    private int chipsY;
    private int tabsY;
    private int dragField = -1;
    private int dragStartX;
    private int dragStartY;
    private int lastMouseX;
    private int lastMouseY;
    private CustomFlowDraft undo;
    private String notice = "";
    private long noticeAt;

    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private final List<Chip> allChips = new ArrayList<Chip>();
    private final List<Chip> chips = new ArrayList<Chip>();
    private final List<Chip> inspector = new ArrayList<Chip>();
    private final List<Hit> tabHits = new ArrayList<Hit>();
    private final List<Hit> nodeHits = new ArrayList<Hit>();
    private final List<Hit> waveHits = new ArrayList<Hit>();
    private final List<Hit> templateHits = new ArrayList<Hit>();
    private final List<MapHit> mapHits = new ArrayList<MapHit>();
    private final List<int[]> candidates = new ArrayList<int[]>();

    private static final class Chip {

        final String icon;
        final String titleKey;
        final Value value;
        final Step step;
        final On on;
        int x;
        int y;
        int w;
        int h;
        int group;

        Chip(String icon, String titleKey, Value value, Step step, On on) {
            this.icon = icon;
            this.titleKey = titleKey;
            this.value = value;
            this.step = step;
            this.on = on;
        }

        boolean over(int mouseX, int mouseY) {
            return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        }
    }

    private interface Value {

        String get();
    }

    private interface On {

        boolean get();
    }

    private interface Step {

        void run(int direction, boolean shift);
    }

    private static final class Hit {

        final int id;
        final int x;
        final int y;
        final int w;
        final int h;

        Hit(int id, int x, int y, int w, int h) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        boolean over(int mouseX, int mouseY) {
            return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        }
    }

    private static final class MapHit {

        final int id;
        final int x;
        final int y;

        MapHit(int id, int x, int y) {
            this.id = id;
            this.x = x;
            this.y = y;
        }
    }

    public CustomFlowScreen(CustomRecipeScreen parent) {
        this.parent = parent;
        this.d = parent.flowDraft();
    }

    private static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }

    private static String tr(String key, Object... args) {
        return StatCollector.translateToLocalFormatted(key, args);
    }

    @Override
    public void initGui() {
        panelW = Math.max(280, Math.min(width - 12, 440));
        panelH = Math.max(196, Math.min(height - 12, 262));
        panelW = Math.min(panelW, width);
        panelH = Math.min(panelH, height);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        tabsY = top + panelH - 46;
        chipsY = tabsY + 19;
        insY = tabsY - 27;
        int paneStart = left + 6;
        int split = left + 6 + (int) ((panelW - 12) * 0.56);
        seqX = paneStart;
        seqY = top + 20;
        seqW = split - seqX - 2;
        seqH = insY - 4 - seqY;
        mapX = split + 2;
        mapY = top + 20;
        mapW = left + panelW - 6 - mapX;
        mapH = seqH;
        buildButtons();
        buildChips();
        layoutChips();
    }

    private void buildButtons() {
        buttons.clear();
        SccButton done = new SccButton("", new Runnable() {

            @Override
            public void run() {
                close();
            }
        }).icon("check");
        done.bounds(left + panelW - 20, top + 3, 16, 14);
        done.describe(tr("scc_processing.gui.flow.done"), null, tr("scc_processing.gui.flow.done.tip"));
        buttons.add(done);
        SccButton tpl = new SccButton("", new Runnable() {

            @Override
            public void run() {
                templatesOpen = !templatesOpen;
            }
        }).icon("pattern");
        tpl.bounds(left + panelW - 38, top + 3, 16, 14);
        tpl.describe(tr("scc_processing.gui.flow.templates"), null, tr("scc_processing.gui.flow.templates.tip"));
        buttons.add(tpl);
        int rowY = mapY + mapH - 19;
        SccButton link = new SccButton("", new Runnable() {

            @Override
            public void run() {
                linkMode = !linkMode;
            }
        }).icon("link", linkMode);
        link.bounds(mapX + 3, rowY, 18, 16);
        link.selected(linkMode);
        link.describe(tr("scc_processing.gui.flow.linkmode"), null, tr("scc_processing.gui.flow.linkmode.tip"));
        buttons.add(link);
        SccButton rotate = new SccButton("", new Runnable() {

            @Override
            public void run() {
                rotation = (rotation + 1) & 3;
            }
        }).icon("cycle");
        rotate.bounds(mapX + 23, rowY, 18, 16);
        rotate.describe(tr("scc_processing.gui.flow.rotate"), null, tr("scc_processing.gui.flow.rotate.tip"));
        buttons.add(rotate);
        SccButton spread = new SccButton("", new Runnable() {

            @Override
            public void run() {
                setTarget(RecipeFlow.TARGET_SPREAD);
            }
        }).icon("area");
        spread.bounds(mapX + 43, rowY, 18, 16);
        spread.describe(tr("scc_processing.gui.flow.spread"), null, tr("scc_processing.gui.flow.spread.tip"));
        buttons.add(spread);
        SccButton machine = new SccButton("", new Runnable() {

            @Override
            public void run() {
                setTarget(RecipeFlow.TARGET_MACHINE);
            }
        }).icon("place");
        machine.bounds(mapX + 63, rowY, 18, 16);
        machine.describe(tr("scc_processing.gui.flow.tomachine"), null, tr("scc_processing.gui.flow.tomachine.tip"));
        buttons.add(machine);
    }

    private void buildChips() {
        allChips.clear();
        allChips.add(new Chip("clock", "scc_processing.gui.flow.opt.delay", new Value() {

            @Override
            public String get() {
                return seconds(d.waveDelay);
            }
        }, new Step() {

            @Override
            public void run(int direction, boolean shift) {
                d.waveDelay = clamp(d.waveDelay + direction * (shift ? 100 : 10), 0, RecipeFlow.MAX_DELAY);
            }
        }, new On() {

            @Override
            public boolean get() {
                return d.waveDelay > 0;
            }
        }));
        allChips.add(new Chip("lock_empty", "scc_processing.gui.flow.opt.empty", new Value() {

            @Override
            public String get() {
                return onOff(d.waitEmpty);
            }
        }, new Step() {

            @Override
            public void run(int direction, boolean shift) {
                d.waitEmpty = !d.waitEmpty;
            }
        }, new On() {

            @Override
            public boolean get() {
                return d.waitEmpty;
            }
        }));
        allChips.add(new Chip("lock_result", "scc_processing.gui.flow.opt.maxwait", new Value() {

            @Override
            public String get() {
                return d.maxWait == 0 ? tr("scc_processing.gui.flow.unlimited") : d.maxWait + " s";
            }
        }, new Step() {

            @Override
            public void run(int direction, boolean shift) {
                d.maxWait = clamp(d.maxWait + direction * (shift ? 60 : 5), 0, RecipeFlow.MAX_MAX_WAIT);
            }
        }, new On() {

            @Override
            public boolean get() {
                return d.maxWait > 0;
            }
        }));
        allChips.add(new Chip("dir_out", "scc_processing.gui.flow.opt.from", new Value() {

            @Override
            public String get() {
                return d.resultFrom == 0 ? tr("scc_processing.gui.flow.target.machine")
                    : "#" + d.resultFrom;
            }
        }, new Step() {

            @Override
            public void run(int direction, boolean shift) {
                d.resultFrom = wrap(d.resultFrom + direction, 0, Math.max(0, portCount()));
            }
        }, new On() {

            @Override
            public boolean get() {
                return d.resultFrom > 0;
            }
        }));
        allChips.add(new Chip("rs_high", "scc_processing.gui.flow.opt.rsout", new Value() {

            @Override
            public String get() {
                return tr("scc_processing.gui.flow.rsout." + d.redstoneOut);
            }
        }, new Step() {

            @Override
            public void run(int direction, boolean shift) {
                d.redstoneOut = wrap(d.redstoneOut + direction, 0, 2);
            }
        }, new On() {

            @Override
            public boolean get() {
                return d.redstoneOut > 0;
            }
        }));
        allChips.add(new Chip("rs_ignore", "scc_processing.gui.flow.opt.rsin", new Value() {

            @Override
            public String get() {
                return tr("scc_processing.gui.flow.rsin." + d.redstoneIn);
            }
        }, new Step() {

            @Override
            public void run(int direction, boolean shift) {
                d.redstoneIn = wrap(d.redstoneIn + direction, 0, 2);
            }
        }, new On() {

            @Override
            public boolean get() {
                return d.redstoneIn > 0;
            }
        }));
        allChips.add(new Chip("energy", "scc_processing.gui.flow.opt.energy", new Value() {

            @Override
            public String get() {
                return d.energy == 0 ? tr("scc_processing.gui.flow.off") : shortNumber(d.energy) + " FE";
            }
        }, new Step() {

            @Override
            public void run(int direction, boolean shift) {
                d.energy = energyStep(d.energy, direction);
            }
        }, new On() {

            @Override
            public boolean get() {
                return d.energy > 0;
            }
        }));
        allChips.add(new Chip("clock", "scc_processing.gui.flow.opt.batch", new Value() {

            @Override
            public String get() {
                return d.batch == 0 ? tr("scc_processing.gui.flow.auto") : "x" + d.batch;
            }
        }, new Step() {

            @Override
            public void run(int direction, boolean shift) {
                d.batch = clamp(d.batch + direction * (shift ? 8 : 1), 0, RecipeFlow.MAX_BATCH);
            }
        }, new On() {

            @Override
            public boolean get() {
                return d.batch > 0;
            }
        }));
        allChips.add(new Chip("clock", "scc_processing.gui.flow.opt.cycle", new Value() {

            @Override
            public String get() {
                return d.cycle == 0 ? tr("scc_processing.gui.flow.off") : seconds(d.cycle);
            }
        }, new Step() {

            @Override
            public void run(int direction, boolean shift) {
                d.cycle = clamp(d.cycle + direction * (shift ? 100 : 10), 0, RecipeFlow.MAX_DELAY);
            }
        }, new On() {

            @Override
            public boolean get() {
                return d.cycle > 0;
            }
        }));
        allChips.add(new Chip("flag", "scc_processing.gui.flow.opt.priority", new Value() {

            @Override
            public String get() {
                return (d.priority > 0 ? "+" : "") + d.priority;
            }
        }, new Step() {

            @Override
            public void run(int direction, boolean shift) {
                d.priority = clamp(d.priority + direction * (shift ? 3 : 1), -9, 9);
            }
        }, new On() {

            @Override
            public boolean get() {
                return d.priority != 0;
            }
        }));
        allChips.add(new Chip("rename", "scc_processing.gui.flow.opt.name", new Value() {

            @Override
            public String get() {
                return editingName ? typed + "_"
                    : (d.name.isEmpty() ? tr("scc_processing.gui.flow.none") : d.name);
            }
        }, new Step() {

            @Override
            public void run(int direction, boolean shift) {
                if (direction < 0) {
                    d.name = "";
                    editingName = false;
                } else {
                    editingName = true;
                    typed = d.name;
                }
            }
        }, new On() {

            @Override
            public boolean get() {
                return !d.name.isEmpty() || editingName;
            }
        }));
        allChips.add(new Chip("eye", "scc_processing.gui.flow.opt.icon", new Value() {

            @Override
            public String get() {
                return d.icon == null ? tr("scc_processing.gui.flow.auto") : "";
            }
        }, new Step() {

            @Override
            public void run(int direction, boolean shift) {
                if (direction < 0) {
                    d.icon = null;
                }
            }
        }, new On() {

            @Override
            public boolean get() {
                return d.icon != null;
            }
        }));
        allChips.add(new Chip("link", "scc_processing.gui.flow.linkmode", new Value() {

            @Override
            public String get() {
                return onOff(linkMode);
            }
        }, new Step() {

            @Override
            public void run(int direction, boolean shift) {
                linkMode = !linkMode;
            }
        }, new On() {

            @Override
            public boolean get() {
                return linkMode;
            }
        }));
        allChips.add(new Chip("trash", "scc_processing.gui.flow.opt.cleartargets", new Value() {

            @Override
            public String get() {
                return "";
            }
        }, new Step() {

            @Override
            public void run(int direction, boolean shift) {
                for (int i = 0; i < RecipeFlow.MAX_INPUTS; i++) {
                    d.target[i] = 0;
                }
                for (int i = 0; i < RecipeFlow.MAX_FLUIDS; i++) {
                    d.fluidTarget[i] = 0;
                }
            }
        }, new On() {

            @Override
            public boolean get() {
                return false;
            }
        }));
        int[] groups = { 0, 0, 0, 1, 2, 2, 3, 3, 2, 3, 4, 4, 1, 1 };
        for (int i = 0; i < allChips.size() && i < groups.length; i++) {
            allChips.get(i).group = groups[i];
        }
    }

    private void layoutChips() {
        chips.clear();
        for (Chip chip : allChips) {
            if (chip.group == tab) {
                chips.add(chip);
            }
        }
        int count = Math.max(1, chips.size());
        int width = Math.min(170, (panelW - 12 - (count - 1) * 4) / count);
        int start = left + 6 + (panelW - 12 - (count * width + (count - 1) * 4)) / 2;
        for (int i = 0; i < chips.size(); i++) {
            Chip chip = chips.get(i);
            chip.x = start + i * (width + 4);
            chip.y = chipsY;
            chip.w = width;
            chip.h = 22;
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private void setTarget(int target) {
        if (selected >= 0) {
            if (selected >= 100) {
                d.fluidTarget[selected - 100] = Math.max(0, target);
            } else {
                d.target[selected] = target;
            }
            parent.markFlowDirty();
        }
    }

    private boolean[] used() {
        boolean[] result = new boolean[RecipeFlow.MAX_INPUTS];
        for (int i = 0; i < result.length; i++) {
            result[i] = parent.inputKey(i) != null;
        }
        return result;
    }

    private int lastWave() {
        int last = 0;
        for (int i = 0; i < RecipeFlow.MAX_INPUTS; i++) {
            if (parent.inputKey(i) != null) {
                last = Math.max(last, d.wave[i]);
            }
        }
        return last;
    }

    private int portCount() {
        return parent.clientPorts()
            .size();
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }

    private static int wrap(int value, int min, int max) {
        if (max <= min) {
            return min;
        }
        int span = max - min + 1;
        int result = (value - min) % span;
        if (result < 0) {
            result += span;
        }
        return min + result;
    }

    private static String onOff(boolean value) {
        return tr(value ? "scc_processing.gui.on" : "scc_processing.gui.off");
    }

    private static String seconds(int ticks) {
        return ticks == 0 ? "0 s" : String.format(Locale.ROOT, "%.1f s", ticks / 20.0D);
    }

    private static String shortNumber(int value) {
        if (value >= 1000000 && value % 1000000 == 0) {
            return (value / 1000000) + "M";
        }
        if (value >= 1000 && value % 1000 == 0) {
            return (value / 1000) + "k";
        }
        return String.valueOf(value);
    }

    private static int energyStep(int value, int direction) {
        int[] steps = { 0, 1000, 5000, 10000, 50000, 100000, 250000, 500000, 1000000, 5000000, 10000000, 50000000,
            100000000, 500000000, 1000000000 };
        int index = 0;
        for (int i = 0; i < steps.length; i++) {
            if (steps[i] <= value) {
                index = i;
            }
        }
        return steps[clamp(index + direction, 0, steps.length - 1)];
    }

    private void buildInspector() {
        inspector.clear();
        if (selected < 0) {
            return;
        }
        final boolean fluid = selected >= 100;
        final int index = fluid ? selected - 100 : selected;
        if (fluid) {
            inspector.add(new Chip("place", "scc_processing.gui.flow.ins.target", new Value() {

                @Override
                public String get() {
                    return targetName(d.fluidTarget[index]);
                }
            }, new Step() {

                @Override
                public void run(int direction, boolean shift) {
                    d.fluidTarget[index] = wrap(d.fluidTarget[index] + direction, 0, Math.max(0, portCount()));
                }
            }, new On() {

                @Override
                public boolean get() {
                    return d.fluidTarget[index] != 0;
                }
            }));
        } else {
            inspector.add(new Chip("place", "scc_processing.gui.flow.ins.target", new Value() {

                @Override
                public String get() {
                    return targetName(d.target[index]);
                }
            }, new Step() {

                @Override
                public void run(int direction, boolean shift) {
                    d.target[index] = wrap(d.target[index] + direction, -1, Math.max(0, portCount()));
                }
            }, new On() {

                @Override
                public boolean get() {
                    return d.target[index] != 0;
                }
            }));
            inspector.add(new Chip("chest", "scc_processing.gui.flow.ins.slot", new Value() {

                @Override
                public String get() {
                    return d.slot[index] < 0 ? tr("scc_processing.gui.flow.slot.any")
                        : String.valueOf(d.slot[index] + 1);
                }
            }, new Step() {

                @Override
                public void run(int direction, boolean shift) {
                    d.slot[index] = clamp(d.slot[index] + direction * (shift ? 9 : 1), -1, RecipeFlow.MAX_SLOT);
                }
            }, new On() {

                @Override
                public boolean get() {
                    return d.slot[index] >= 0;
                }
            }));
            inspector.add(new Chip("order_first", "scc_processing.gui.flow.ins.wave", new Value() {

                @Override
                public String get() {
                    return String.valueOf(d.wave[index] + 1);
                }
            }, new Step() {

                @Override
                public void run(int direction, boolean shift) {
                    d.wave[index] = clamp(d.wave[index] + direction, 0, RecipeFlow.MAX_WAVES - 1);
                }
            }, new On() {

                @Override
                public boolean get() {
                    return d.wave[index] > 0;
                }
            }));
        }
        int nameWidth = Math.max(60, Math.min(150, (panelW - 12) * 34 / 100));
        int start = left + 6 + nameWidth;
        int width = Math.max(28, (left + panelW - 8 - start - (inspector.size() - 1) * 2) / inspector.size());
        for (int i = 0; i < inspector.size(); i++) {
            Chip chip = inspector.get(i);
            chip.x = start + i * (width + 2);
            chip.y = insY + 2;
            chip.w = width;
            chip.h = 20;
        }
    }

    private String targetName(int value) {
        if (value == 0) {
            return tr("scc_processing.gui.flow.target.machine");
        }
        if (value == -1) {
            return tr("scc_processing.gui.flow.target.spread.short");
        }
        return "#" + value + (value > portCount() ? " ?" : "");
    }

    private static int targetColor(int target) {
        if (target == 0) {
            return SccGui.ACCENT;
        }
        return target == -1 ? SccGui.BASE_COLOR : SccGui.GOOD;
    }

    // ---------------------------------------------------------------------------------------------
    // Input
    // ---------------------------------------------------------------------------------------------

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (templatesOpen) {
            for (Hit hit : templateHits) {
                if (hit.over(mouseX, mouseY) && mouseButton == 0) {
                    applyTemplate(CustomFlowDraft.TEMPLATES[hit.id]);
                    templatesOpen = false;
                    return;
                }
            }
            templatesOpen = false;
        }
        if (clickButtons(mouseX, mouseY, mouseButton)) {
            return;
        }
        for (Hit hit : tabHits) {
            if (hit.over(mouseX, mouseY) && mouseButton == 0) {
                tab = hit.id;
                layoutChips();
                SccButton.clickSound();
                return;
            }
        }
        if (clickChips(inspector, mouseX, mouseY, mouseButton) || clickChips(chips, mouseX, mouseY, mouseButton)) {
            return;
        }
        for (MapHit hit : mapHits) {
            if (Math.abs(mouseX - hit.x) <= 9 && Math.abs(mouseY - hit.y) <= 9) {
                mapClick(hit, mouseButton);
                return;
            }
        }
        for (Hit hit : waveHits) {
            if (hit.over(mouseX, mouseY) && mouseButton == 0) {
                if (hit.id > lastWave() && hit.id <= RecipeFlow.MAX_WAVES - 1) {
                    // The dashed "+ Wave" column only waits for a dragged node.
                    SccButton.clickSound();
                }
                return;
            }
        }
        for (Hit hit : nodeHits) {
            if (hit.over(mouseX, mouseY)) {
                if (hit.id >= 0) {
                    if (mouseButton == 1) {
                        if (hit.id >= 100) {
                            d.fluidTarget[hit.id - 100] = 0;
                        } else {
                            d.clearInput(hit.id);
                        }
                        parent.markFlowDirty();
                    } else {
                        selected = hit.id;
                        SccButton.clickSound();
                    }
                }
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    private boolean clickButtons(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != 0) {
            return false;
        }
        for (SccButton button : buttons) {
            if (button.click(mouseX, mouseY)) {
                return true;
            }
        }
        return false;
    }

    private boolean clickChips(List<Chip> list, int mouseX, int mouseY, int mouseButton) {
        for (Chip chip : list) {
            if (chip.over(mouseX, mouseY)) {
                int direction = mouseButton == 0 ? 1 : (mouseButton == 1 ? -1 : 0);
                if (direction != 0) {
                    chip.step.run(direction, isShiftKeyDown());
                    parent.markFlowDirty();
                    SccButton.clickSound();
                }
                return true;
            }
        }
        return false;
    }

    private void mapClick(MapHit hit, int button) {
        if (hit.id >= 100) {
            int index = hit.id - 100;
            if (index >= 0 && index < candidates.size()) {
                int[] offset = candidates.get(index);
                linkPort(offset[0], offset[1], offset[2]);
            }
            return;
        }
        if (linkMode && hit.id >= 0) {
            int[] port = portOffset(hit.id);
            if (port != null) {
                linkPort(port[0], port[1], port[2]);
            }
            return;
        }
        if (button == 0) {
            if (hit.id == -1) {
                if (selected >= 0) {
                    setTarget(0);
                }
            } else if (hit.id >= 0) {
                int target = hit.id + 1;
                if (selected >= 0) {
                    setTarget(target);
                } else {
                    for (int i = 0; i < RecipeFlow.MAX_INPUTS; i++) {
                        if (parent.inputKey(i) != null && d.target[i] == target) {
                            selected = i;
                            break;
                        }
                    }
                    if (selected < 0) {
                        for (int i = 0; i < RecipeFlow.MAX_FLUIDS; i++) {
                            if (parent.fluidOfField(i) != null && d.fluidTarget[i] == target) {
                                selected = 100 + i;
                                break;
                            }
                        }
                    }
                }
            }
        }
    }

    private void linkPort(int dx, int dy, int dz) {
        if (dx == 0 && dy == 0 && dz == 0) {
            return;
        }
        ProcessingNetwork.sendAction(
            parent.menuX(),
            parent.menuY(),
            parent.menuZ(),
            ProcessingActionMessage.LINK_PORT,
            dx,
            dy,
            dz);
    }

    private int[] portOffset(int portIndex) {
        List<int[]> ports = parent.clientPorts();
        if (portIndex < 0 || portIndex >= ports.size()) {
            return null;
        }
        return ports.get(portIndex);
    }

    private void applyTemplate(String template) {
        boolean[] used = used();
        boolean any = false;
        for (boolean value : used) {
            any |= value;
        }
        if (!any) {
            return;
        }
        undo = d.copy();
        d.apply(template, used);
        notice = tr("scc_processing.gui.flow.tpl.applied", tr("scc_processing.gui.flow.tpl." + template));
        noticeAt = System.currentTimeMillis();
        parent.markFlowDirty();
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (editingName) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                editingName = false;
                return;
            }
            if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_TAB) {
                commitName();
                return;
            }
            if (keyCode == Keyboard.KEY_BACK && !typed.isEmpty()) {
                typed = typed.substring(0, typed.length() - 1);
                return;
            }
            if (typedChar >= 32 && typed.length() < RecipeFlow.MAX_NAME) {
                typed += typedChar;
            }
            return;
        }
        if (keyCode == Keyboard.KEY_Z && isCtrlKeyDown() && undo != null) {
            d.set(undo);
            undo = null;
            notice = tr("scc_processing.gui.flow.tpl.undone");
            noticeAt = System.currentTimeMillis();
            parent.markFlowDirty();
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    private void commitName() {
        editingName = false;
        d.name = typed.length() > RecipeFlow.MAX_NAME ? typed.substring(0, RecipeFlow.MAX_NAME) : typed;
        parent.markFlowDirty();
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && mc != null) {
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            for (Hit hit : nodeHits) {
                if (hit.over(mouseX, mouseY) && hit.id >= 0) {
                    int direction = wheel > 0 ? 1 : -1;
                    if (hit.id >= 100) {
                        int index = hit.id - 100;
                        d.fluidTarget[index] = wrap(d.fluidTarget[index] + direction, 0, Math.max(0, portCount()));
                    } else {
                        d.target[hit.id] = wrap(d.target[hit.id] + direction, -1, Math.max(0, portCount()));
                    }
                    parent.markFlowDirty();
                    return;
                }
            }
            for (Chip chip : inspector) {
                if (chip.over(mouseX, mouseY)) {
                    chip.step.run(wheel > 0 ? 1 : -1, isShiftKeyDown());
                    parent.markFlowDirty();
                    return;
                }
            }
            for (Chip chip : chips) {
                if (chip.over(mouseX, mouseY)) {
                    chip.step.run(wheel > 0 ? 1 : -1, isShiftKeyDown());
                    parent.markFlowDirty();
                    return;
                }
            }
        }
        super.handleMouseInput();
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int state) {
        if (state == 0 && dragField >= 0) {
            for (Hit hit : waveHits) {
                if (hit.over(mouseX, mouseY) && hit.id < RecipeFlow.MAX_WAVES) {
                    if (dragField >= 100) {
                        if (hit.id == 0) {
                            d.fluidTarget[dragField - 100] = d.fluidTarget[dragField - 100];
                        }
                    } else {
                        d.wave[dragField] = clamp(hit.id, 0, RecipeFlow.MAX_WAVES - 1);
                        parent.markFlowDirty();
                    }
                }
            }
            dragField = -1;
        }
        super.mouseMovedOrUp(mouseX, mouseY, state);
    }

    private void close() {
        parent.flowWindowClosed();
        mc.displayGuiScreen(parent);
    }

    @Override
    public void onGuiClosed() {
        parent.flowWindowClosed();
        super.onGuiClosed();
    }

    // ---------------------------------------------------------------------------------------------
    // Drawing
    // ---------------------------------------------------------------------------------------------

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        if (selected >= 0 && selected < 100 && parent.inputKey(selected) == null) {
            selected = -1;
        }
        if (selected >= 100 && parent.fluidOfField(selected - 100) == null) {
            selected = -1;
        }
        drawDefaultBackground();
        buildInspector();
        long now = System.currentTimeMillis();
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.header(left + 1, top + 1, panelW - 2, 18);
        String title = tr("scc_processing.gui.flow.title") + "  \u00b7  "
            + tr("scc_processing.gui.flow.recipe", Integer.valueOf(parent.selectedSlot() + 1))
            + (d.name.isEmpty() ? "" : "  \"" + d.name + "\"");
        SccGui.clippedText(fontRendererObj, title, left + 8, top + 6, panelW - 56, SccGui.ACCENT);
        renderSequence(now);
        renderMap(mouseX, mouseY, now);
        renderInspector(mouseX, mouseY);
        renderTabs(mouseX, mouseY);
        renderChips(mouseX, mouseY, chips);
        long time = System.currentTimeMillis();
        if (templatesOpen) {
            renderTemplates(mouseX, mouseY);
        } else {
            renderTooltips(mouseX, mouseY);
        }
        if (!notice.isEmpty() && time - noticeAt > 5000L) {
            notice = "";
        }
    }

    private void renderSequence(long now) {
        SccGui.inset(seqX, seqY, seqW, seqH);
        fontRendererObj.drawString(
            tr("scc_processing.gui.flow.sequence")
                .toUpperCase(Locale.ROOT),
            seqX + 4,
            seqY + 3,
            SccGui.MUTED);
        nodeHits.clear();
        waveHits.clear();
        int last = lastWave();
        int waves = last + 1 + (last < RecipeFlow.MAX_WAVES - 1 ? 1 : 0);
        int machineW = 54;
        int arrowW = 16;
        int colW = Math.max(24, (seqW - 8 - machineW - waves * arrowW) / waves);
        int y0 = seqY + 14;
        int y1 = seqY + seqH - 4;
        int x = seqX + 4;
        int midY = (y0 + y1) / 2;
        for (int wave = 0; wave < waves; wave++) {
            boolean dashed = wave > last;
            int rect = dashed ? 0 : SccGui.ROW_ALT;
            if (rect != 0) {
                SccGui.rect(x, y0, x + colW, y1, rect);
            }
            String label = dashed ? tr("scc_processing.gui.flow.newwave")
                : tr("scc_processing.gui.flow.wave", Integer.valueOf(wave + 1));
            SccGui.fittedText(
                fontRendererObj,
                label,
                x + 2,
                y0 + 2,
                colW - 4,
                dashed ? SccGui.MUTED : SccGui.TEXT);
            waveHits.add(new Hit(wave, x, y0, colW, y1 - y0));
            if (dashed) {
                fontRendererObj.drawString("+", x + colW / 2 - 2, midY - 4, SccGui.ACCENT);
            } else {
                List<Integer> nodes = new ArrayList<Integer>();
                for (int i = 0; i < RecipeFlow.MAX_INPUTS; i++) {
                    if (parent.inputKey(i) != null && d.wave[i] == wave) {
                        nodes.add(Integer.valueOf(i));
                    }
                }
                if (wave == 0) {
                    for (int i = 0; i < RecipeFlow.MAX_FLUIDS; i++) {
                        if (parent.fluidOfField(i) != null) {
                            nodes.add(Integer.valueOf(100 + i));
                        }
                    }
                }
                int perCol = Math.max(1, (colW - 2) / 21);
                int rows = (nodes.size() + perCol - 1) / perCol;
                int stepY = rows * 27 <= y1 - y0 - 22 ? 27 : 23;
                int startY = Math.max(y0 + 19, midY - rows * stepY / 2 + 6);
                int startX = x + (colW - Math.min(perCol, nodes.size()) * 21) / 2 + 2;
                for (int i = 0; i < nodes.size(); i++) {
                    int nx = startX + (i % perCol) * 21;
                    int ny = startY + (i / perCol) * stepY;
                    if (ny + 18 > y1) {
                        break;
                    }
                    renderNode(nodes.get(i)
                        .intValue(), nx, ny, now);
                }
            }
            x += colW;
            boolean nextEmpty = wave + 1 > last && wave + 1 < waves;
            flowArrow(x + 2, midY, arrowW - 4, nextEmpty ? SccGui.BORDER : SccGui.ACCENT);
            if (wave < last) {
                if (d.waveDelay > 0) {
                    String delay = "+" + seconds(d.waveDelay).replace(" ", "");
                    fontRendererObj.drawString(
                        delay,
                        x + arrowW / 2 - fontRendererObj.getStringWidth(delay) / 2,
                        midY - 12,
                        SccGui.WARN);
                }
                if (d.waitEmpty) {
                    SccIcons.draw("lock_empty", x + arrowW / 2 - 4, midY + 5, 8, 8, SccIcons.Look.NORMAL);
                }
            }
            x += arrowW;
        }
        int machineX = x + (machineW - 22) / 2;
        int machineY = midY - 22;
        fontRendererObj.drawString(tr("scc_processing.gui.flow.machine"), x + 4, y0 + 2, SccGui.TEXT);
        SccGui.raised(machineX, machineY, 22, 22, SccGui.BTN_TOP, SccGui.BTN_BOT, SccGui.ACCENT);
        renderBlockIcon(machineX + 3, machineY + 3, parent.machineIconBlock());
        if (d.redstoneOut > 0) {
            SccIcons.draw("rs_high", machineX + 15, machineY - 7, 12, 12, SccIcons.Look.NORMAL);
        }
        if (d.redstoneIn > 0) {
            SccIcons.draw(
                d.redstoneIn == 1 ? "rs_high" : "rs_low",
                machineX - 6,
                machineY - 7,
                12,
                12,
                SccIcons.Look.DIM);
        }
        int outY = machineY + 30;
        flowArrowDown(machineX + 11, machineY + 23, 6, SccGui.GOOD);
        SccGui.slot(machineX + 2, outY);
        ItemKey output = parent.mainOutput();
        if (output != null) {
            renderItem(output, 1, machineX + 3, outY + 1);
        }
        if (d.resultFrom > 0) {
            drawBadge(machineX + 14, outY - 3, "#" + d.resultFrom, SccGui.GOOD);
        }
        nodeHits.add(new Hit(-10, machineX, machineY, 22, 22));
        nodeHits.add(new Hit(-11, machineX + 2, outY, 18, 18));
    }

    private static void flowArrow(int x, int y, int length, int color) {
        if (length < 4) {
            return;
        }
        SccGui.rect(x, y, x + length - 3, y + 1, color);
        SccGui.rect(x + length - 3, y - 2, x + length - 2, y + 3, color);
        SccGui.rect(x + length - 2, y - 1, x + length - 1, y + 2, color);
        SccGui.rect(x + length - 1, y, x + length, y + 1, color);
    }

    private static void flowArrowDown(int x, int y, int length, int color) {
        SccGui.rect(x, y, x + 1, y + length, color);
        SccGui.rect(x - 1, y + length - 1, x + 2, y + length, color);
    }

    private void renderNode(int id, int x, int y, long now) {
        boolean fluid = id >= 100;
        int index = fluid ? id - 100 : id;
        int target = fluid ? d.fluidTarget[index] : d.target[index];
        int color = targetColor(target);
        boolean sel = id == selected;
        boolean hover = lastMouseX >= x && lastMouseX < x + 18 && lastMouseY >= y && lastMouseY < y + 18;
        SccGui.slot(x, y);
        SccGui.rectAmongItems(x + 1, y + 16, x + 17, y + 18, color);
        if (sel) {
            SccGui.outlineAmongItems(x - 1, y - 1, 20, 20, SccGui.ACCENT);
        } else if (hover) {
            SccGui.outlineAmongItems(x - 1, y - 1, 20, 20, SccGui.BORDER);
        }
        if (fluid) {
            FluidKey key = parent.fluidOfField(index);
            if (key != null) {
                renderFluidIcon(key, x + 1, y + 1);
            }
        } else {
            ItemKey key = parent.inputKey(id);
            if (key != null) {
                renderItem(key, parent.inputCount(id), x + 1, y + 1);
                if (parent.inputKeep(id)) {
                    SccGui.rectAmongItems(x + 1, y + 1, x + 5, y + 2, SccGui.WARN);
                    SccGui.rectAmongItems(x + 1, y + 1, x + 2, y + 5, SccGui.WARN);
                }
            }
        }
        drawBadge(x + 1, y - 7, target == 0 ? "\u2192M" : (target == -1 ? "\u2192*" : "\u2192#" + target), color);
        if (!fluid && d.slot[id] >= 0) {
            fontRendererObj.drawStringWithShadow("s" + (d.slot[id] + 1), x + 2, y + 10, SccGui.TEXT);
        }
        nodeHits.add(new Hit(id, x, y, 18, 18));
    }

    private void drawBadge(int x, int y, String text, int color) {
        int width = fontRendererObj.getStringWidth(text) + 3;
        SccGui.rect(x, y, x + width, y + 9, SccGui.BADGE_BG);
        SccGui.rect(x, y + 8, x + width, y + 9, color);
        fontRendererObj.drawString(text, x + 2, y, color);
    }

    private void renderMap(int mouseX, int mouseY, long now) {
        SccGui.inset(mapX, mapY, mapW, mapH);
        SccGui.clippedText(
            fontRendererObj,
            "\u2192M " + tr("scc_processing.gui.flow.legend.machine") + "  \u2192#n "
                + tr("scc_processing.gui.flow.legend.port")
                + "  \u2192* "
                + tr("scc_processing.gui.flow.legend.spread"),
            mapX + 4,
            mapY + 4,
            mapW - 8,
            SccGui.MUTED);
        mapHits.clear();
        if (linkMode && (mc.theWorld != null && mc.theWorld.getTotalWorldTime() % 20 == 0 || candidates.isEmpty())) {
            scan();
        }
        List<Placed> placed = new ArrayList<Placed>();
        placed.add(new Placed(-2, 0, 0, 0));
        TileEntityProcessingCalculator tile = parent.blockEntity();
        int calcX = parent.menuX();
        int calcY = parent.menuY();
        int calcZ = parent.menuZ();
        int frontX = calcX;
        int frontY = calcY;
        int frontZ = calcZ;
        if (tile != null) {
            frontX = tile.targetX();
            frontY = tile.targetY();
            frontZ = tile.targetZ();
        } else {
            int facing = snapshotFacing();
            net.minecraftforge.common.util.ForgeDirection dir = net.minecraftforge.common.util.ForgeDirection
                .getOrientation(facing);
            frontX += dir.offsetX;
            frontY += dir.offsetY;
            frontZ += dir.offsetZ;
        }
        placed.add(placed(-1, frontX - calcX, frontY - calcY, frontZ - calcZ));
        List<int[]> ports = parent.clientPorts();
        for (int i = 0; i < ports.size(); i++) {
            int[] port = ports.get(i);
            placed.add(placed(i, port[0], port[1], port[2]));
        }
        if (linkMode) {
            for (int i = 0; i < candidates.size(); i++) {
                int[] pos = candidates.get(i);
                placed.add(placed(100 + i, pos[0], pos[1], pos[2]));
            }
        }
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (Placed p : placed) {
            int rx = p.rx;
            int rz = p.rz;
            for (int i = 0; i < rotation; i++) {
                int next = -rz;
                rz = rx;
                rx = next;
            }
            p.sx = rx;
            p.sz = rz;
            int isoX = rx - rz;
            int isoY = rx + rz - 2 * p.ry;
            minX = Math.min(minX, isoX);
            maxX = Math.max(maxX, isoX);
            minY = Math.min(minY, isoY);
            maxY = Math.max(maxY, isoY);
        }
        int availW = Math.max(1, mapW - 30);
        int availH = Math.max(1, mapH - 48);
        float scale = Math.min((float) availW / Math.max(1, maxX - minX), 2.0F * availH / Math.max(1, maxY - minY));
        scale = Math.max(4.0F, Math.min(16.0F, scale));
        float originX = mapX + mapW / 2.0F - (minX + maxX) / 2.0F * scale;
        float originY = mapY + 16 + (mapH - 34) / 2.0F - (minY + maxY) / 2.0F * scale / 2.0F;
        for (Placed p : placed) {
            int px = Math.round(originX + (p.sx - p.sz) * scale);
            int py = Math.round(originY + (p.sx + p.sz) * scale / 2.0F - p.ry * scale);
            p.x = px;
            p.y = py;
            int color = p.id >= 100 ? 0x40000000 : (p.id >= 0 ? 0x8033FF99 : 0x803F8FBF);
            diamond(px, py + 7, Math.max(5, Math.round(scale)), color);
        }
        for (Placed p : placed) {
            int color = p.id >= 0 ? SccGui.GOOD : SccGui.ACCENT;
            renderBlockIcon(p.x - 8, p.y - 8, p.blockId());
            boolean hover = Math.abs(mouseX - p.x) <= 9 && Math.abs(mouseY - p.y) <= 9;
            if (hover || p.id >= 0 && selected >= 0 && targetOfSelected() == p.id + 1) {
                SccGui.outline(p.x - 9, p.y - 9, 18, 18, color);
            }
            if (p.id >= 0) {
                drawBadge(p.x + 5, p.y - 10, "#" + (p.id + 1), SccGui.GOOD);
            } else if (p.id == -1) {
                drawBadge(p.x + 5, p.y - 10, "M", SccGui.ACCENT);
            }
            mapHits.add(new MapHit(p.id, p.x, p.y));
        }
        if (ports.isEmpty() && !linkMode) {
            drawWrapped(tr("scc_processing.gui.flow.map.empty"), mapX + 6, mapY + mapH - 56, mapW - 12, 3, SccGui.MUTED);
        } else if (linkMode) {
            SccGui.clippedText(
                fontRendererObj,
                tr("scc_processing.gui.flow.map.linking", Integer.valueOf(ports.size()), Integer.valueOf(16)),
                mapX + 86,
                mapY + mapH - 14,
                mapW - 90,
                SccGui.GOOD);
        } else {
            SccGui.clippedText(
                fontRendererObj,
                tr("scc_processing.gui.flow.map.count", Integer.valueOf(ports.size())),
                mapX + 86,
                mapY + mapH - 14,
                mapW - 90,
                SccGui.MUTED);
        }
    }

    private int targetOfSelected() {
        if (selected < 0) {
            return Integer.MIN_VALUE;
        }
        return selected >= 100 ? d.fluidTarget[selected - 100] : d.target[selected];
    }

    private int snapshotFacing() {
        ProcessingClientState.Snapshot state = snapshot();
        return state == null ? 2 : state.facing();
    }

    private ProcessingClientState.Snapshot snapshot() {
        if (mc == null || mc.theWorld == null) {
            return null;
        }
        return ProcessingClientState.get(mc.theWorld, parent.menuX(), parent.menuY(), parent.menuZ());
    }

    private int[] frontOffset() {
        int facing = snapshotFacing();
        net.minecraftforge.common.util.ForgeDirection dir = net.minecraftforge.common.util.ForgeDirection
            .getOrientation(facing);
        return new int[] { dir.offsetX, dir.offsetY, dir.offsetZ };
    }

    private String blockIdAt(int x, int y, int z) {
        if (mc == null || mc.theWorld == null) {
            return "";
        }
        Block block = mc.theWorld.getBlock(x, y, z);
        if (block == null) {
            return "";
        }
        String id = Block.blockRegistry.getNameForObject(block);
        return id == null ? "" : id;
    }

    private static class Placed {

        final int id;
        final int rx;
        final int rz;
        final int ry;
        int sx;
        int sz;
        int x;
        int y;

        Placed(int id, int rx, int ry, int rz) {
            this.id = id;
            this.rx = rx;
            this.ry = ry;
            this.rz = rz;
            this.sx = rx;
            this.sz = rz;
        }

        String blockId() {
            return null;
        }
    }

    private Placed placed(int id, int dx, int dy, int dz) {
        return new Placed(id, dx, dy, dz) {

            @Override
            String blockId() {
                TileEntityProcessingCalculator tile = parent.blockEntity();
                int cx = parent.menuX();
                int cy = parent.menuY();
                int cz = parent.menuZ();
                if (id == -2) {
                    return blockIdAt(cx, cy, cz);
                }
                return blockIdAt(cx + rx, cy + ry, cz + rz);
            }
        };
    }

    private void scan() {
        candidates.clear();
        if (mc == null || mc.theWorld == null) {
            return;
        }
        int cx = parent.menuX();
        int cy = parent.menuY();
        int cz = parent.menuZ();
        int[] front = frontOffset();
        int fx = cx + front[0];
        int fy = cy + front[1];
        int fz = cz + front[2];
        for (int dx = -6; dx <= 6; dx++) {
            for (int dy = -6; dy <= 6; dy++) {
                for (int dz = -6; dz <= 6; dz++) {
                    int x = cx + dx;
                    int y = cy + dy;
                    int z = cz + dz;
                    if (x == cx && y == cy && z == cz || x == fx && y == fy && z == fz) {
                        continue;
                    }
                    if (!mc.theWorld.blockExists(x, y, z)) {
                        continue;
                    }
                    if (mc.theWorld.getTileEntity(x, y, z) == null) {
                        continue;
                    }
                    String id = blockIdAt(x, y, z);
                    if (id.startsWith("scc_unofficial:") || id.startsWith("scc:")) {
                        continue;
                    }
                    candidates.add(new int[] { dx, dy, dz });
                }
            }
        }
        java.util.Collections.sort(candidates, new java.util.Comparator<int[]>() {

            @Override
            public int compare(int[] first, int[] second) {
                int da = first[0] * first[0] + first[1] * first[1] + first[2] * first[2];
                int db = second[0] * second[0] + second[1] * second[1] + second[2] * second[2];
                return Integer.compare(da, db);
            }
        });
        while (candidates.size() > 48) {
            candidates.remove(candidates.size() - 1);
        }
    }

    private static void diamond(int x, int y, int size, int color) {
        int half = Math.max(2, size / 2);
        for (int i = 0; i < half; i++) {
            int width = (i + 1) * 2;
            SccGui.rect(x - width, y - half + i, x + width, y - half + i + 1, color);
            SccGui.rect(x - width, y + half - i - 1, x + width, y + half - i, color);
        }
    }

    private void renderInspector(int mouseX, int mouseY) {
        SccGui.inset(left + 6, insY, panelW - 12, 24);
        long since = System.currentTimeMillis() - noticeAt;
        if (!notice.isEmpty() && since < 5000L) {
            SccIcons.draw("check", left + 10, insY + 6, 12, 12, SccIcons.Look.NORMAL);
            SccGui.fittedText(fontRendererObj, notice, left + 26, insY + 8, panelW - 36, SccGui.GOOD);
            return;
        }
        if (selected < 0) {
            SccGui.clippedText(
                fontRendererObj,
                tr("scc_processing.gui.flow.pick"),
                left + 11,
                insY + 8,
                panelW - 24,
                SccGui.MUTED);
            return;
        }
        boolean fluid = selected >= 100;
        int index = fluid ? selected - 100 : selected;
        String text;
        if (fluid) {
            FluidKey key = parent.fluidOfField(index);
            if (key != null) {
                renderFluidIcon(key, left + 9, insY + 4);
            }
            text = key == null || key.getFluid() == null ? "?" : key.getFluid()
                .getLocalizedName();
        } else {
            ItemKey key = parent.inputKey(index);
            if (key != null) {
                renderItem(key, 1, left + 9, insY + 4);
            }
            ItemStack stack = key == null ? null : key.toStack(1);
            text = (key == null ? "?" : stack == null ? key.toString() : stack.getDisplayName()) + " "
                + parent.inputCount(index) + "x";
        }
        int nameWidth = Math.max(60, Math.min(150, (panelW - 12) * 34 / 100));
        SccGui.clippedText(fontRendererObj, text, left + 29, insY + 8, nameWidth - 26, SccGui.TEXT);
        renderChips(mouseX, mouseY, inspector);
    }

    private void renderChips(int mouseX, int mouseY, List<Chip> list) {
        for (Chip chip : list) {
            boolean hover = chip.over(mouseX, mouseY);
            boolean on = chip.on.get();
            SccGui.raised(
                chip.x,
                chip.y,
                chip.w,
                chip.h,
                hover ? SccGui.BTN_HOVER_TOP : (on ? SccGui.BTN_SEL_TOP : SccGui.BTN_TOP),
                hover ? SccGui.BTN_HOVER_BOT : (on ? SccGui.BTN_SEL_BOT : SccGui.BTN_BOT),
                on ? SccGui.TAB_SEL_EDGE : SccGui.BORDER);
            SccIcons.draw(
                chip.icon,
                chip.x + 4,
                chip.y + (chip.h - 12) / 2,
                12,
                12,
                on ? SccIcons.Look.NORMAL : SccIcons.Look.DIM);
            String title = tr(chip.titleKey);
            String value = chip.value.get();
            int textX = chip.x + 19;
            int textY = chip.y + (chip.h - 8) / 2;
            int valueWidth = Math.min(fontRendererObj.getStringWidth(value), chip.w - 23);
            int titleWidth = chip.w - 23 - valueWidth - 6;
            if (titleWidth > 8) {
                SccGui.clippedText(
                    fontRendererObj,
                    title,
                    textX,
                    textY,
                    titleWidth,
                    on ? SccGui.BTN_SEL_TEXT : SccGui.MUTED);
            }
            if (chip.titleKey.equals("scc_processing.gui.flow.opt.icon") && d.icon != null) {
                ItemKey key = d.icon;
                ItemStack stack = key.toStack(1);
                if (stack != null) {
                    RenderHelper.enableGUIStandardItemLighting();
                    itemRender.renderItemAndEffectIntoGUI(
                        fontRendererObj,
                        mc.getTextureManager(),
                        stack,
                        chip.x + chip.w - 18,
                        chip.y + (chip.h - 15) / 2);
                    RenderHelper.disableStandardItemLighting();
                }
            } else if (!value.isEmpty()) {
                SccGui.clippedText(
                    fontRendererObj,
                    value,
                    chip.x + chip.w - 5 - valueWidth,
                    textY,
                    valueWidth + 1,
                    on ? SccGui.BTN_SEL_TEXT : SccGui.TEXT);
            }
        }
    }

    private void renderTabs(int mouseX, int mouseY) {
        tabHits.clear();
        int count = TABS.length;
        int w = (panelW - 12 - (count - 1) * 3) / count;
        for (int i = 0; i < count; i++) {
            int x = left + 6 + i * (w + 3);
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= tabsY && mouseY < tabsY + 17;
            SccGui.tab(x, tabsY, w, 17, i == tab, hover);
            boolean dot = false;
            for (Chip chip : allChips) {
                if (chip.group == i && chip.on.get()) {
                    dot = true;
                    break;
                }
            }
            String label = tr("scc_processing.gui.flow.tab." + TABS[i]);
            int max = w - (dot ? 12 : 6);
            SccGui.fittedCentered(fontRendererObj, label, x, tabsY + 5, max, i == tab ? SccGui.TEXT : SccGui.MUTED);
            if (dot) {
                SccGui.rect(x + w - 9, tabsY + 7, x + w - 6, tabsY + 10, SccGui.BASE_COLOR);
            }
            tabHits.add(new Hit(i, x, tabsY, w, 17));
        }
    }

    private void renderTemplates(int mouseX, int mouseY) {
        templateHits.clear();
        int w = 190;
        int h = CustomFlowDraft.TEMPLATES.length * 16 + 18;
        int x = left + panelW - w - 6;
        int y = top + 19;
        SccGui.panel(x, y, w, h, SccGui.PANEL);
        fontRendererObj.drawString(tr("scc_processing.gui.flow.templates"), x + 6, y + 5, SccGui.ACCENT);
        String hoverKey = null;
        for (int i = 0; i < CustomFlowDraft.TEMPLATES.length; i++) {
            String name = CustomFlowDraft.TEMPLATES[i];
            int rowY = y + 16 + i * 16;
            boolean hover = mouseX >= x + 2 && mouseX < x + w - 2 && mouseY >= rowY && mouseY < rowY + 15;
            if (hover) {
                SccGui.rect(x + 2, rowY, x + w - 2, rowY + 15, SccGui.ROW_HOVER);
                hoverKey = "scc_processing.gui.flow.tpl." + name + ".tip";
            }
            SccIcons.draw(
                "reset".equals(name) ? "trash" : ("redstone".equals(name) ? "rs_high" : "area"),
                x + 5,
                rowY + 1,
                12,
                12,
                SccIcons.Look.NORMAL);
            SccGui.clippedText(
                fontRendererObj,
                tr("scc_processing.gui.flow.tpl." + name),
                x + 21,
                rowY + 4,
                w - 26,
                SccGui.TEXT);
            templateHits.add(new Hit(i, x + 2, rowY, w - 4, 15));
        }
        if (hoverKey != null) {
            drawTooltip(java.util.Collections.singletonList("\u00a77" + tr(hoverKey)), mouseX, mouseY);
        }
    }

    private void renderTooltips(int mouseX, int mouseY) {
        for (SccButton button : buttons) {
            if (button.isOver(mouseX, mouseY) && !button.tooltipLines()
                .isEmpty()) {
                drawTooltip(button.tooltipLines(), mouseX, mouseY);
                return;
            }
        }
        for (Chip chip : inspector) {
            if (chip.over(mouseX, mouseY)) {
                drawChipTooltip(chip, mouseX, mouseY);
                return;
            }
        }
        for (Chip chip : chips) {
            if (chip.over(mouseX, mouseY)) {
                drawChipTooltip(chip, mouseX, mouseY);
                return;
            }
        }
        for (Hit hit : nodeHits) {
            if (!hit.over(mouseX, mouseY)) {
                continue;
            }
            List<String> lines = new ArrayList<String>();
            if (hit.id == -10) {
                lines.add("\u00a7b" + tr("scc_processing.gui.flow.machine"));
                lines.add("\u00a77" + tr("scc_processing.gui.flow.machine.tip"));
            } else if (hit.id == -11) {
                lines.add(
                    "\u00a77" + tr(
                        "scc_processing.gui.flow.result.from",
                        targetName(d.resultFrom)));
            } else if (hit.id >= 100) {
                lines.add(
                    "\u00a7b" + tr(
                        "scc_processing.gui.flow.ins.target") + ": " + targetName(d.fluidTarget[hit.id - 100]));
                lines.add("\u00a78" + tr("scc_processing.gui.flow.node.tip"));
            } else {
                ItemKey key = parent.inputKey(hit.id);
                ItemStack stack = key == null ? null : key.toStack(1);
                lines.add("\u00a7f" + (stack == null ? "?" : stack.getDisplayName()));
                lines.add(
                    "\u00a77" + tr(
                        "scc_processing.gui.flow.ins.target") + ": " + targetName(d.target[hit.id]));
                lines.add("\u00a78" + tr("scc_processing.gui.flow.node.tip"));
            }
            drawTooltip(lines, mouseX, mouseY);
            return;
        }
        for (MapHit hit : mapHits) {
            if (Math.abs(mouseX - hit.x) <= 9 && Math.abs(mouseY - hit.y) <= 9) {
                List<String> lines = new ArrayList<String>();
                if (hit.id >= 0) {
                    lines.add(
                        "\u00a7b" + tr(
                            "scc_processing.gui.flow.map.port",
                            Integer.valueOf(hit.id + 1),
                            blockIdAt(0, 0, 0)));
                } else if (hit.id == -1) {
                    lines.add("\u00a7b" + tr("scc_processing.gui.flow.map.machine"));
                } else if (hit.id == -2) {
                    lines.add("\u00a7b" + tr("scc_processing.gui.flow.map.calc"));
                }
                lines.add(
                    "\u00a77" + (linkMode ? tr("scc_processing.gui.flow.map.link")
                        : tr("scc_processing.gui.flow.map.click")));
                drawTooltip(lines, mouseX, mouseY);
                return;
            }
        }
        for (Hit hit : tabHits) {
            if (hit.over(mouseX, mouseY)) {
                drawTooltip(
                    java.util.Collections.singletonList(
                        "\u00a77" + tr("scc_processing.gui.flow.tab." + TABS[hit.id] + ".tip")),
                    mouseX,
                    mouseY);
                return;
            }
        }
        for (Hit hit : waveHits) {
            if (hit.over(mouseX, mouseY) && hit.id > lastWave()) {
                drawTooltip(
                    java.util.Collections.singletonList("\u00a77" + tr("scc_processing.gui.flow.newwave.tip")),
                    mouseX,
                    mouseY);
                return;
            }
        }
    }

    private void drawChipTooltip(Chip chip, int mouseX, int mouseY) {
        List<String> lines = new ArrayList<String>();
        lines.add("\u00a7b" + tr(chip.titleKey));
        if (!chip.titleKey.equals("scc_processing.gui.flow.opt.icon")) {
            lines.add("\u00a7f" + chip.value.get());
        }
        lines.add("\u00a77" + tr(chip.titleKey + ".tip"));
        lines.add("\u00a78" + tr("scc_processing.gui.flow.chip.hint"));
        drawTooltip(lines, mouseX, mouseY);
    }

    private void drawTooltip(List<String> lines, int mouseX, int mouseY) {
        SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
    }

    private void drawWrapped(String text, int x, int y, int maxWidth, int maxLines, int color) {
        List<String> lines = fontRendererObj.listFormattedStringToWidth(text, maxWidth);
        for (int i = 0; i < lines.size() && i < maxLines; i++) {
            fontRendererObj.drawString(lines.get(i), x, y + i * 10, color);
        }
    }

    private void renderItem(ItemKey key, int count, int x, int y) {
        if (key == null) {
            return;
        }
        ItemStack stack = key.toStack(1);
        if (stack == null || stack.getItem() == null) {
            return;
        }
        RenderHelper.enableGUIStandardItemLighting();
        try {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
            if (count > 1) {
                SccGui.count(fontRendererObj, x - 1, y - 1, SccGui.num(count), true);
            }
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private void renderFluidIcon(FluidKey key, int x, int y) {
        if (key == null || key.getFluid() == null) {
            return;
        }
        Fluid fluid = key.getFluid();
        IIcon icon = fluid.getIcon();
        if (icon != null) {
            mc.getTextureManager()
                .bindTexture(TextureMap.locationBlocksTexture);
            int color = fluid.getColor();
            GL11.glColor4f(
                ((color >> 16) & 0xFF) / 255.0F,
                ((color >> 8) & 0xFF) / 255.0F,
                (color & 0xFF) / 255.0F,
                1.0F);
            drawTexturedModelRectFromIcon(x, y, icon, 16, 16);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        } else {
            SccGui.rect(x + 1, y + 1, x + 15, y + 15, SccGui.FLUID_FALLBACK);
        }
    }

    private void renderBlockIcon(int x, int y, String blockId) {
        if (blockId == null || blockId.isEmpty() || mc == null) {
            return;
        }
        Object block = Block.blockRegistry.getObject(blockId);
        ItemStack stack = null;
        if (block instanceof Block) {
            net.minecraft.item.Item item = net.minecraft.item.Item.getItemFromBlock((Block) block);
            if (item != null) {
                stack = new ItemStack(item, 1, 0);
            }
        }
        if (stack == null) {
            Object item = net.minecraft.item.Item.itemRegistry.getObject(blockId);
            if (item instanceof net.minecraft.item.Item) {
                stack = new ItemStack((net.minecraft.item.Item) item, 1, 0);
            }
        }
        if (stack != null) {
            RenderHelper.enableGUIStandardItemLighting();
            try {
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
            } finally {
                RenderHelper.disableStandardItemLighting();
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }
    }
}
