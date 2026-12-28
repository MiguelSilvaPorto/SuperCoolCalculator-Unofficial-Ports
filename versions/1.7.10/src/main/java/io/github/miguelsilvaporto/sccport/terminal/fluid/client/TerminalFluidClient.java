package io.github.miguelsilvaporto.sccport.terminal.fluid.client;

import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.terminal.TerminalCategory;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSearch;
import io.github.miguelsilvaporto.sccport.terminal.fluid.FluidContainerAccess;
import io.github.miguelsilvaporto.sccport.terminal.fluid.FluidOrderRequestMessage;
import io.github.miguelsilvaporto.sccport.terminal.fluid.ForgeFluidContainerAccess;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidClickMessage;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidEntry;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidNames;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidRecency;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidSearch;

/** One small client facade for the terminal screen: list view, drawing, tooltip and clicks. */
@SideOnly(Side.CLIENT)
public final class TerminalFluidClient {

    private TerminalFluidClient() {}

    public static List<TerminalFluidEntry> entries(int x, int y, int z) {
        return TerminalFluidSearch.entries(TerminalFluidClientState.list(x, y, z));
    }

    public static List<TerminalFluidEntry> view(int x, int y, int z, String query, TerminalSearch.SortMode mode,
        TerminalCategory category, String modId, TerminalFluidRecency recency) {
        Map<TerminalFluidKey, Long> totals = TerminalFluidClientState.list(x, y, z);
        return TerminalFluidSearch.view(totals, query, mode, category, modId, recency);
    }

    public static String nameOf(TerminalFluidKey key) {
        return TerminalFluidNames.nameOf(key);
    }

    public static List<String> tooltipLines(TerminalFluidKey key, long amount, boolean canOrder) {
        return TerminalFluidFormat.tooltipLines(
            nameOf(key),
            amount,
            StatCollector.translateToLocal(TerminalFluidFormat.TIP_KEY),
            StatCollector.translateToLocal(TerminalFluidFormat.TANK_KEY),
            StatCollector.translateToLocal(TerminalFluidFormat.ORDER_KEY),
            canOrder);
    }

    public static boolean hasContainer(TerminalFluidKey key) {
        try {
            List<FluidContainerAccess.FixedContainer> fixed = ForgeFluidContainerAccess.INSTANCE.fixedContainers(key);
            return fixed != null && !fixed.isEmpty();
        } catch (RuntimeException e) {
            return false;
        } catch (LinkageError e) {
            return false;
        }
    }

    public static void drawSlot(FontRenderer font, TerminalFluidKey key, long amount, int x, int y) {
        TerminalFluidDrawer.INSTANCE.drawSlot(font, key, amount, x, y);
    }

    public static void drawEmpty(FontRenderer font, int centerX, int y, int color) {
        TerminalFluidDrawer.INSTANCE.drawEmpty(font, emptyText(), centerX, y, color);
    }

    public static String emptyText() {
        return TerminalFluidFormat.emptyText(StatCollector.translateToLocal(TerminalFluidFormat.EMPTY_KEY));
    }

    public static void sendRowClick(int x, int y, int z, TerminalFluidKey fluid, int button, boolean shift,
        boolean ctrl) {
        NetworkMessageGuard.sendToServer(
            SccPort.network,
            TerminalFluidClickMessage.row(x, y, z, fluid, button, shift, ctrl),
            player());
    }

    public static void sendOrderFluid(int x, int y, int z, TerminalFluidKey fluid) {
        SccPort.network
            .sendToServer(new FluidOrderRequestMessage(x, y, z, fluid, FluidOrderRequestMessage.DEFAULT_AMOUNT));
    }

    public static void sendCarriedClick(int x, int y, int z, ItemStack cursor, int button, boolean shift,
        boolean ctrl) {
        TerminalFluidKey key = null;
        try {
            FluidContainerAccess.ItemFluid content = ForgeFluidContainerAccess.INSTANCE.fluidOf(cursor);
            if (content != null) {
                key = content.getKey();
            }
        } catch (RuntimeException e) {
            key = null;
        } catch (LinkageError e) {
            key = null;
        }
        int amount = shift && !ctrl ? TerminalFluidClickMessage.LIMIT_ONE_BUCKET : TerminalFluidClickMessage.LIMIT_ALL;
        NetworkMessageGuard.sendToServer(
            SccPort.network,
            TerminalFluidClickMessage.carried(x, y, z, key, button, shift, ctrl, amount),
            player());
    }

    private static EntityPlayer player() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc == null ? null : mc.thePlayer;
    }

}
