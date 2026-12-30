/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Small SCC settings window with the orbit display options of the original F7 window.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.orbit.OrbitHide;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalClientConfig;

/** F7 settings window: the orbit client choices, saved in the client config file. */
@SideOnly(Side.CLIENT)
public final class OrbitSettingsScreen extends GuiScreen {

    private static final int W = 236;
    private static final int H = 188;
    private static final String[] OWN = { "third", "always", "never" };
    private static final String[] STYLE = { "classic", "constellation", "halo" };
    private static final String[] SIZE = { "small", "normal", "large" };

    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private int left;
    private int top;

    @Override
    public void initGui() {
        super.initGui();
        left = (width - W) / 2;
        top = (height - H) / 2;
        buttons.clear();
        final TerminalPreferences preferences = TerminalClientConfig.get();

        addRow(
            0,
            "scc.settings.orbitHideFromOthers",
            toggleLabel(preferences.isOrbitHideFromOthers()),
            null,
            new Runnable() {

                @Override
                public void run() {
                    boolean value = !preferences.isOrbitHideFromOthers();
                    preferences.setOrbitHideFromOthers(value);
                    OrbitHide.sendMine(value);
                }
            });
        addRow(1, "scc.settings.orbitOwn", "scc.settings.orbitOwn." + preferences.getOrbitOwn(), null, new Runnable() {

            @Override
            public void run() {
                preferences.setOrbitOwn(cycle(OWN, preferences.getOrbitOwn()));
            }
        });
        addRow(
            2,
            "scc.settings.orbitStyle",
            "scc.settings.orbitStyle." + preferences.getOrbitStyle(),
            null,
            new Runnable() {

                @Override
                public void run() {
                    preferences.setOrbitStyle(cycle(STYLE, preferences.getOrbitStyle()));
                }
            });
        addRow(
            3,
            "scc.settings.orbitSize",
            "scc.settings.orbitSize." + preferences.getOrbitSize(),
            null,
            new Runnable() {

                @Override
                public void run() {
                    preferences.setOrbitSize(cycle(SIZE, preferences.getOrbitSize()));
                }
            });
        addRow(4, "scc.settings.orbitTrail", toggleLabel(preferences.isOrbitTrail()), null, new Runnable() {

            @Override
            public void run() {
                preferences.setOrbitTrail(!preferences.isOrbitTrail());
            }
        });
        addRow(5, "scc.settings.littleStarGlow", toggleLabel(preferences.isLittleStarGlow()), null, new Runnable() {

            @Override
            public void run() {
                preferences.setLittleStarGlow(!preferences.isLittleStarGlow());
            }
        });
    }

    private void addRow(int row, String titleKey, String valueKey, String helpKey, final Runnable change) {
        String title = StatCollector.translateToLocal(titleKey);
        String value = StatCollector.translateToLocal(valueKey);
        String help = helpKey == null ? null : StatCollector.translateToLocal(helpKey);
        String tipKey = titleKey + ".tip";
        if (help == null && StatCollector.canTranslate(tipKey)) {
            help = StatCollector.translateToLocal(tipKey);
        }
        SccButton button = new SccButton(value, new Runnable() {

            @Override
            public void run() {
                change.run();
                TerminalClientConfig.save();
                initGui();
            }
        });
        button.bounds(left + 112, top + 31 + row * 22, 114, 16);
        List<String> tip = new ArrayList<String>(3);
        tip.add(EnumChatFormatting.WHITE + title);
        tip.add(EnumChatFormatting.AQUA + value);
        if (help != null) {
            tip.add(EnumChatFormatting.GRAY + help);
        }
        button.tipLines(tip);
        buttons.add(button);
    }

    private static String toggleLabel(boolean on) {
        return "scc.settings." + (on ? "on" : "off");
    }

    private static String cycle(String[] values, String current) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) {
                return values[(i + 1) % values.length];
            }
        }
        return values[0];
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        SccGui.panel(left, top, W, H, SccGui.BG);
        SccGui.header(left + 1, top + 1, W - 2, 14);
        if (fontRendererObj != null) {
            fontRendererObj.drawString(
                StatCollector.translateToLocal("scc.settings.title"),
                left + 8,
                top + 4,
                SccGui.ACCENT,
                false);
            fontRendererObj.drawString(
                StatCollector.translateToLocal("scc.settings.section.display"),
                left + 10,
                top + 20,
                SccGui.MUTED,
                false);
            String[] titles = { "scc.settings.orbitHideFromOthers", "scc.settings.orbitOwn", "scc.settings.orbitStyle",
                "scc.settings.orbitSize", "scc.settings.orbitTrail", "scc.settings.littleStarGlow" };
            for (int i = 0; i < titles.length; i++) {
                fontRendererObj.drawString(
                    StatCollector.translateToLocal(titles[i]),
                    left + 10,
                    top + 35 + i * 22,
                    SccGui.TEXT,
                    false);
            }
            SccButton.renderAll(buttons, fontRendererObj, mouseX, mouseY);
            List<String> tooltip = SccButton.tooltipAt(buttons, mouseX, mouseY);
            if (tooltip != null && !tooltip.isEmpty()) {
                SccGui.tooltip(fontRendererObj, tooltip, mouseX, mouseY, width, height);
            }
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0 && SccButton.clicked(buttons, mouseX, mouseY)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public void onGuiClosed() {
        TerminalClientConfig.save();
        super.onGuiClosed();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
