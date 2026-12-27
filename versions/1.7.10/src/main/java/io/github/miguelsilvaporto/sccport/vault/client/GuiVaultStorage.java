package io.github.miguelsilvaporto.sccport.vault.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.ModNetwork;
import io.github.miguelsilvaporto.sccport.block.ConnectorLookup;
import io.github.miguelsilvaporto.sccport.client.ConnectorInfoClient;
import io.github.miguelsilvaporto.sccport.client.GuiConnector;
import io.github.miguelsilvaporto.sccport.client.SccButton;
import io.github.miguelsilvaporto.sccport.client.SccGui;
import io.github.miguelsilvaporto.sccport.client.StarFx;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.vault.BlockVaultStorage;
import io.github.miguelsilvaporto.sccport.vault.TileEntityVaultStorage;
import io.github.miguelsilvaporto.sccport.vault.VaultKind;
import io.github.miguelsilvaporto.sccport.vault.VaultStorage;
import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;

/**
 * Storage window of an own Item/Fluid/Energy Storage block. It is the connector window (flow,
 * priorities, whitelist/blacklist, 27 filter slots, pattern box) plus the original storage stage:
 * tier-coloured frame, fill card (Stored / Capacity / Free / bar) and the "Empty out" button.
 * Layout, colours and texts follow Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code client/screen/StorageConnectorScreen.java}.
 */
@SideOnly(Side.CLIENT)
public class GuiVaultStorage extends GuiConnector {

    private static final int RAIL_W = 22;
    private static final int IMAGE_W = 176;
    private static final int STAGE_X = 7;
    private static final int STAGE_Y = 18;
    private static final int STAGE_W = 162;
    private static final int STAGE_H = 44;

    private final World vaultWorld;
    private final int vaultX;
    private final int vaultY;
    private final int vaultZ;
    private SccButton drainButton;

    public GuiVaultStorage(InventoryPlayer inventory, World world, int x, int y, int z) {
        super(inventory, world, x, y, z, ConnectorLookup.STANDALONE);
        this.vaultWorld = world;
        this.vaultX = x;
        this.vaultY = y;
        this.vaultZ = z;
    }

    private BlockVaultStorage vaultBlock() {
        if (vaultWorld == null) {
            return null;
        }
        try {
            return vaultWorld.getBlock(vaultX, vaultY, vaultZ) instanceof BlockVaultStorage
                ? (BlockVaultStorage) vaultWorld.getBlock(vaultX, vaultY, vaultZ)
                : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private TileEntityVaultStorage vaultTile() {
        if (vaultWorld == null) {
            return null;
        }
        try {
            TileEntity tile = vaultWorld.getTileEntity(vaultX, vaultY, vaultZ);
            return tile instanceof TileEntityVaultStorage ? (TileEntityVaultStorage) tile : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private long[] fill() {
        ConnectorInfoClient.Info info = ConnectorInfoClient
            .get(vaultWorld, vaultX, vaultY, vaultZ, ConnectorLookup.STANDALONE);
        if (info != null) {
            return new long[] { info.fillUsed(), info.fillTotal() };
        }
        TileEntityVaultStorage tile = vaultTile();
        return tile == null ? new long[] { 0L, 0L } : new long[] { tile.fillUsed(), tile.fillTotal() };
    }

    @Override
    public void initGui() {
        super.initGui();
        int railLeft = guiLeft - 2 - RAIL_W;
        drainButton = new SccButton("drain", new Runnable() {

            @Override
            public void run() {
                ModNetwork
                    .sendAction(vaultX, vaultY, vaultZ, ConnectorLookup.STANDALONE, ModNetwork.ACTION_DRAIN, 0, "");
            }
        }).icon("dir_out")
            .bounds(railLeft + 3, guiTop + 60, 16, 16);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        super.drawGuiContainerBackgroundLayer(partialTicks, mouseX, mouseY);
        int railLeft = guiLeft - 2 - RAIL_W;
        SccGui.rail(railLeft, guiTop + 56, RAIL_W, 22);
        if (drainButton == null) {
            drainButton = new SccButton("drain", new Runnable() {

                @Override
                public void run() {
                    ModNetwork
                        .sendAction(vaultX, vaultY, vaultZ, ConnectorLookup.STANDALONE, ModNetwork.ACTION_DRAIN, 0, "");
                }
            }).icon("dir_out")
                .bounds(railLeft + 3, guiTop + 59, 16, 16);
        }
        drainButton.render(fontRendererObj, mouseX, mouseY);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        super.drawGuiContainerForegroundLayer(mouseX, mouseY);
        BlockVaultStorage block = vaultBlock();
        VaultKind kind = block == null ? VaultKind.ITEM : block.vaultKind();
        int frameRgb = (block == null ? 0x8a95a8
            : block.storageTier()
                .tier()
                .color())
            & 0xffffff;
        int kindRgb = kind.color();
        // Own block title and tier badge instead of the connector title.
        SccGui.header(1, 1, IMAGE_W - 2, 14);
        String title = block == null ? StatCollector.translateToLocal("scc.gui.connector.title")
            : block.getLocalizedName();
        SccTier sccTier = block == null ? null
            : block.storageTier()
                .tier();
        String badge = sccTier == null ? null : StatCollector.translateToLocal("scc.tier.short." + sccTier.id());
        if (badge != null && title.contains(StatCollector.translateToLocal("scc.tier." + sccTier.id()))) {
            badge = null;
        }
        int titleWidth = badge == null ? IMAGE_W - 18 : IMAGE_W - 18 - fontRendererObj.getStringWidth(badge) - 6;
        text().text(title, 8, 4, titleWidth, SccGui.ACCENT);
        if (badge != null) {
            text().right(badge, IMAGE_W - 8, 4, Math.max(1, fontRendererObj.getStringWidth(badge)), frameRgb);
        }
        // Cover the connector stage labels drawn by the parent window.
        StarFx.stage(STAGE_X, STAGE_Y, STAGE_W, STAGE_H, frameRgb, (long) vaultX * 31L + vaultZ * 17L + vaultY);
        long[] values = fill();
        long used = values[0];
        long total = values[1];
        boolean unlimited = total <= 0L;
        float ratio;
        if (unlimited) {
            ratio = used > 0L ? 0.55F : 0.0F;
        } else {
            ratio = Math.min(1.0F, (float) used / (float) total);
        }
        int barX = STAGE_X + 6;
        int barY = STAGE_Y + 12;
        int barW = 30;
        int barH = 7;
        StarFx.glow(barX + barW / 2, barY + barH / 2, 20, kindRgb, ratio > 0.0F ? 0.45F : 0.15F);
        StarFx.glassBar(barX, barY, barW, barH, ratio, kindRgb);
        if (!unlimited) {
            String percent = (int) Math.floor(ratio * 100.0F) + "%";
            text().centered(percent, barX, barY - 11, barW, SccGui.STAGE_HINT);
        }
        int textX = STAGE_X + 40;
        int right = STAGE_X + STAGE_W - 4;
        String language = ClientLanguage.code();
        drawLine(
            "scc.gui.connector.core.stored",
            VaultStorage.unitText(kind, used, language),
            textX,
            right,
            STAGE_Y + 5,
            used > 0L ? 0xFF000000 | kindRgb : SccGui.TEXT);
        drawLine(
            "scc.gui.connector.core.capacity",
            unlimited ? "\u221e" : VaultStorage.unitText(kind, total, language),
            textX,
            right,
            STAGE_Y + 17,
            SccGui.TEXT);
        drawLine(
            "scc.gui.connector.core.free",
            unlimited ? "\u221e" : VaultStorage.unitText(kind, Math.max(0L, total - used), language),
            textX,
            right,
            STAGE_Y + 29,
            !unlimited && total > 0L && used * 10L >= total * 9L ? SccGui.WARN : SccGui.GOOD);
    }

    private void drawLine(String labelKey, String value, int x, int right, int y, int color) {
        String label = StatCollector.translateToLocal(labelKey);
        TextFit.Fit labelFit = text().text(label, x, y, right - x - 24, SccGui.MUTED);
        int maxValueWidth = Math.max(12, right - x - labelFit.width(text().metrics()) - 3);
        text().right(value, right, y, maxValueWidth, color);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (drainButton != null && drainButton.click(mouseX, mouseY)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (drainButton != null && drainButton.isOver(mouseX, mouseY)) {
            BlockVaultStorage block = vaultBlock();
            String tip;
            if (block != null && block.vaultKind() == VaultKind.FLUID) {
                tip = "scc.gui.connector.drain.fluid.tip";
            } else if (block != null && block.vaultKind() == VaultKind.ENERGY) {
                tip = "scc.gui.connector.drain.other.tip";
            } else {
                tip = "scc.gui.connector.drain.tip";
            }
            List<String> lines = new ArrayList<String>();
            lines.add("\u00a7f" + StatCollector.translateToLocal("scc.gui.connector.drain"));
            for (String line : fontRendererObj
                .listFormattedStringToWidth("\u00a77" + StatCollector.translateToLocal(tip), 190)) {
                lines.add(line);
            }
            drawHoveringText(lines, mouseX, mouseY, fontRendererObj);
        }
    }

    public int imageWidth() {
        return IMAGE_W;
    }
}
