/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Own-recipe editor window, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/CustomRecipeScreen.java (196x206 layout, two pages of nine ingredients, kept
 * toggle, two fluids, main output and three by-products, recipe tabs and rail buttons).
 * The chance of by-products is a documented extension of this port.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.RecipeFlow;
import io.github.miguelsilvaporto.sccport.processing.CustomFlowDraft;
import io.github.miguelsilvaporto.sccport.processing.CustomRecipeDraft;
import io.github.miguelsilvaporto.sccport.processing.CustomRecipeFluids;
import io.github.miguelsilvaporto.sccport.processing.CustomRecipeMenu;
import io.github.miguelsilvaporto.sccport.processing.ProcessingActionMessage;
import io.github.miguelsilvaporto.sccport.processing.ProcessingClientState;
import io.github.miguelsilvaporto.sccport.processing.ProcessingNetwork;
import io.github.miguelsilvaporto.sccport.processing.ProcessingSettings;
import io.github.miguelsilvaporto.sccport.processing.RecipeBook;
import io.github.miguelsilvaporto.sccport.processing.RecipeByproduct;
import io.github.miguelsilvaporto.sccport.processing.RecipeFluid;
import io.github.miguelsilvaporto.sccport.processing.TaughtRecipe;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierUpgrades;

@SideOnly(Side.CLIENT)
public final class CustomRecipeScreen extends SccContainerScreen<CustomRecipeMenu> implements ItemUnderMouse {

    private static final int IMAGE_W = 196;
    private static final int IMAGE_H = 206;
    private static final int GRID_X = 14;
    private static final int GRID_Y = 36;
    private static final int MAIN_X = 104;
    private static final int MAIN_Y = 54;
    private static final int BYPRODUCT_X = 85;
    private static final int BYPRODUCT_Y = 76;
    private static final int FLUID_X = 168;
    private static final int FLUID_Y = 45;
    private static final int TABS_X = 8;
    private static final int TABS_Y = 17;
    private static final int VISIBLE_TABS = 14;
    private static final int FIELD_SIZE = 18;

    private static int requestedSlot;
    private static int requestedX = Integer.MIN_VALUE;
    private static int requestedY;
    private static int requestedZ;

    private final CustomRecipeMenu menu;
    private final CustomRecipeDraft draft = new CustomRecipeDraft();
    private final CustomFlowDraft flowDraft = new CustomFlowDraft();
    private final List<Integer> tabSlots = new ArrayList<Integer>();
    private int selectedSlot;
    private int inPage;
    private int tabPage;
    private boolean dirty;
    private String feedback = "";
    private SccButton pageButton;
    private SccButton recipePageButton;
    private SccButton bookButton;
    private SccButton jeiButton;
    private SccButton reverseButton;
    private SccButton flowButton;

    public CustomRecipeScreen(CustomRecipeMenu menu, InventoryPlayer inventory) {
        super(menu);
        this.menu = menu;
        this.xSize = IMAGE_W;
        this.ySize = IMAGE_H;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
        if (requestedX == menu.x() && requestedY == menu.y() && requestedZ == menu.z()) {
            selectedSlot = requestedSlot;
        } else {
            selectedSlot = firstUsedSlot();
        }
        requestedX = Integer.MIN_VALUE;
        draft.load(recipeAt(selectedSlot));
        flowDraft.load(draft.flow());
    }

    /** Called by the calculator window before it asks the server to open the editor. */
    public static void requestOpen(int x, int y, int z, int slot) {
        requestedSlot = Math.max(0, slot);
        requestedX = x;
        requestedY = y;
        requestedZ = z;
    }

    private World clientWorld() {
        if (mc != null && mc.theWorld != null) {
            return mc.theWorld;
        }
        return menu.world();
    }

    private ProcessingClientState.Snapshot snapshot() {
        return ProcessingClientState.get(clientWorld(), menu.x(), menu.y(), menu.z());
    }

    private TileEntityProcessingCalculator clientTile() {
        World world = clientWorld();
        if (world == null || !world.blockExists(menu.x(), menu.y(), menu.z())) {
            return null;
        }
        TileEntity tile = world.getTileEntity(menu.x(), menu.y(), menu.z());
        return tile instanceof TileEntityProcessingCalculator ? (TileEntityProcessingCalculator) tile : null;
    }

    private SccTier tier() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.tier();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? SccTier.BASIC : tile.tier();
    }

    private RecipeBook recipes() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.recipes();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? null : tile.recipeBook();
    }

    private String machineType() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null && state.machineType() != null) {
            return state.machineType();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? "" : tile.targetMachineType();
    }

    private int slotsForTier() {
        return RecipeBook.slotsFor(tier());
    }

    private int tabPageCount() {
        return Math.max(1, (slotsForTier() + VISIBLE_TABS - 1) / VISIBLE_TABS);
    }

    private int firstUsedSlot() {
        RecipeBook book = recipes();
        if (book != null) {
            int limit = slotsForTier();
            for (int slot = 0; slot < limit; slot++) {
                if (book.get(slot) != null) {
                    return slot;
                }
            }
        }
        return 0;
    }

    private TaughtRecipe recipeAt(int slot) {
        RecipeBook book = recipes();
        if (book == null || slot < 0 || slot >= slotsForTier()) {
            return null;
        }
        return book.get(slot);
    }

    private static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }

    private static String tr(String key, Object... args) {
        return StatCollector.translateToLocalFormatted(key, args);
    }

    @Override
    protected boolean hasRail() {
        return true;
    }

    @Override
    protected String windowTitle() {
        return tr("scc_processing.gui.custom.title");
    }

    @Override
    protected int frameRgb() {
        SccTier current = tier();
        return current == null || current == SccTier.BASIC ? 0xE0A63A : current.color();
    }

    @Override
    protected String frameBadge() {
        SccTier current = tier();
        return current == null ? null : TierUpgrades.tierName(current);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void initGui() {
        super.initGui();
        clearRail();
        clearButtons();
        SccButton save = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                save();
            }
        }).icon("check"));
        save.describe(tr("scc_processing.gui.custom.save"), null, tr("scc_processing.gui.custom.save.tip"));
        bookButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                saveIfDirty();
                ProcessingNetwork
                    .sendAction(menu.x(), menu.y(), menu.z(), ProcessingActionMessage.TOGGLE_OWN_BOOK, 0, 0, 0);
                dismiss();
            }
        }).icon("link"));
        bookButton.describe(
            tr("scc_processing.gui.custom.book"),
            tr(viewOwnBook() ? "scc_processing.gui.custom.book.own" : "scc_processing.gui.custom.book.shared"),
            tr("scc_processing.gui.custom.book.tip"));
        jeiButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                saveIfDirty();
                ProcessingNetwork
                    .sendAction(menu.x(), menu.y(), menu.z(), ProcessingActionMessage.TOGGLE_ALSO_JEI, 0, 0, 0);
                dismiss();
            }
        }).icon("lock", viewAlsoJei()));
        jeiButton.describe(
            tr("scc_processing.gui.custom.jei"),
            tr(viewAlsoJei() ? "scc_processing.gui.custom.jei.on" : "scc_processing.gui.custom.jei.off"),
            tr("scc_processing.gui.custom.jei.tip"));
        reverseButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                draft.setReversed(!draft.reversed());
                dirty = true;
                feedback = "";
                buildButtons();
            }
        }).icon("reverse_order")
            .selected(draft.reversed()));
        reverseButton.describe(
            tr("scc_processing.gui.custom.reverse"),
            tr(draft.reversed() ? "scc_processing.gui.on" : "scc_processing.gui.off"),
            tr("scc_processing.gui.custom.reverse.tip"));
        flowButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                openFlow();
            }
        }).icon("beams")
            .selected(flowMarks()));
        flowButton.describe(
            tr("scc_processing.gui.custom.flow"),
            flowMarks() ? tr("scc_processing.gui.custom.flow.on") : tr("scc_processing.gui.custom.flow.off"),
            tr("scc_processing.gui.custom.flow.tip"));
        SccButton clear = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                clearDraft();
            }
        }).icon("close"));
        clear.describe(tr("scc_processing.gui.custom.clear"), null, tr("scc_processing.gui.custom.clear.tip"));
        SccButton back = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                saveIfDirty();
                mc.displayGuiScreen(null);
            }
        }).icon("arrow_left"));
        back.describe(tr("scc_processing.gui.custom.back"), null, tr("scc_processing.gui.custom.back.tip"));
        buildButtons();
        NeiCustomRecipeBridge.ensure();
    }

    private void buildButtons() {
        clearButtons();
        tabSlots.clear();
        int tabs = Math.min(VISIBLE_TABS, Math.max(0, slotsForTier() - tabPage * VISIBLE_TABS));
        int start = tabPage * VISIBLE_TABS;
        for (int i = 0; i < tabs; i++) {
            final int slot = start + i;
            tabSlots.add(Integer.valueOf(slot));
            SccButton tab = new SccButton(Integer.toString(slot + 1), new Runnable() {

                @Override
                public void run() {
                    selectSlot(slot);
                }
            }).tabStyle(true);
            tab.bounds(guiLeft + TABS_X + i * 12, guiTop + TABS_Y, 11, 12);
            tab.selected(slot == selectedSlot);
            addButton(tab);
        }
        if (tabPageCount() > 1) {
            recipePageButton = new SccButton(">", new Runnable() {

                @Override
                public void run() {
                    tabPage = (tabPage + 1) % tabPageCount();
                    buildButtons();
                }
            }).tabStyle(true);
            recipePageButton.bounds(guiLeft + 176, guiTop + TABS_Y, 11, 12);
            addButton(recipePageButton);
        } else {
            recipePageButton = null;
        }
        pageButton = new SccButton(
            tr(
                "scc_processing.gui.custom.inpage.short",
                Integer.valueOf(inPage + 1),
                Integer.valueOf(CustomRecipeDraft.PAGES)),
            new Runnable() {

                @Override
                public void run() {
                    inPage = (inPage + 1) % CustomRecipeDraft.PAGES;
                    buildButtons();
                }
            });
        pageButton.bounds(guiLeft + 71, guiTop + 35, 30, 12);
        addButton(pageButton);
    }

    private void selectSlot(int slot) {
        if (slot == selectedSlot) {
            return;
        }
        saveIfDirty();
        selectedSlot = slot;
        inPage = 0;
        tabPage = slot / VISIBLE_TABS;
        draft.load(recipeAt(slot));
        flowDraft.load(draft.flow());
        feedback = "";
        buildButtons();
    }

    private void saveIfDirty() {
        if (dirty) {
            save();
        }
    }

    private void clearDraft() {
        draft.clear();
        flowDraft.reset();
        dirty = true;
        feedback = tr("scc_processing.gui.custom.unsaved");
    }

    private void dismiss() {
        feedback = "";
    }

    private ProcessingSettings viewSettings() {
        ProcessingClientState.Snapshot state = snapshot();
        return state == null ? null : state.settings();
    }

    private boolean viewOwnBook() {
        ProcessingSettings shown = viewSettings();
        return shown != null && shown.ownBook();
    }

    private boolean viewAlsoJei() {
        ProcessingSettings shown = viewSettings();
        return shown != null && shown.alsoJei();
    }

    private boolean[] flowUsedSet() {
        boolean[] used = new boolean[RecipeFlow.MAX_INPUTS];
        for (int i = 0; i < RecipeFlow.MAX_INPUTS; i++) {
            used[i] = draft.ingredient(i) != null;
        }
        return used;
    }

    private boolean flowMarks() {
        return flowDraft.anySet(flowUsedSet());
    }

    public CustomFlowDraft flowDraft() {
        return flowDraft;
    }

    public ItemKey inputKey(int index) {
        return draft.ingredient(index);
    }

    public int inputCount(int index) {
        return draft.ingredientCount(index);
    }

    public boolean inputKeep(int index) {
        return draft.ingredientKept(index);
    }

    public FluidKey fluidOfField(int index) {
        return draft.fluidKey(index);
    }

    public ItemKey mainOutput() {
        return draft.mainItem();
    }

    public int selectedSlot() {
        return selectedSlot;
    }

    public List<int[]> clientPorts() {
        ProcessingClientState.Snapshot state = snapshot();
        return state == null ? java.util.Collections.<int[]>emptyList() : state.ports();
    }

    public TileEntityProcessingCalculator blockEntity() {
        return clientTile();
    }

    public int menuX() {
        return menu.x();
    }

    public int menuY() {
        return menu.y();
    }

    public int menuZ() {
        return menu.z();
    }

    public String machineIconBlock() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null && state.targetBlock() != null
            && !state.targetBlock()
                .isEmpty()) {
            return state.targetBlock();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? "" : tile.targetBlockName();
    }

    public void markFlowDirty() {
        draft.setFlow(flowDraft.build(usedInputList(), usedFluidList()));
        dirty = true;
        feedback = "";
    }

    private List<Integer> usedInputList() {
        List<Integer> used = new ArrayList<Integer>();
        for (int i = 0; i < RecipeFlow.MAX_INPUTS; i++) {
            if (draft.ingredient(i) != null) {
                used.add(Integer.valueOf(i));
            }
        }
        return used;
    }

    private List<Integer> usedFluidList() {
        List<Integer> used = new ArrayList<Integer>();
        for (int i = 0; i < RecipeFlow.MAX_FLUIDS; i++) {
            if (draft.fluidKey(i) != null) {
                used.add(Integer.valueOf(i));
            }
        }
        return used;
    }

    private void openFlow() {
        if (mc == null) {
            return;
        }
        draft.setFlow(flowDraft.build(usedInputList(), usedFluidList()));
        mc.displayGuiScreen(new CustomFlowScreen(this));
    }

    /** Called when the flow window closes: keep its changes in the draft and the server payload. */
    public void flowWindowClosed() {
        markFlowDirty();
    }

    private void save() {
        if (draft.isEmpty()) {
            if (recipeAt(selectedSlot) != null) {
                ProcessingNetwork.sendCustomRecipe(menu.x(), menu.y(), menu.z(), selectedSlot, null, mc.thePlayer);
                feedback = tr("scc_processing.gui.custom.cleared", Integer.valueOf(selectedSlot + 1));
            } else {
                feedback = "";
            }
            dirty = false;
            return;
        }
        if (!draft.usable()) {
            feedback = tr("scc_processing.gui.custom.incomplete");
            return;
        }
        NBTTagCompound tag = draft.toTag("custom:" + selectedSlot, machineType());
        ProcessingNetwork.sendCustomRecipe(menu.x(), menu.y(), menu.z(), selectedSlot, tag, mc.thePlayer);
        dirty = false;
        feedback = tr("scc_processing.gui.custom.sent");
    }

    // ---------------------------------------------------------------------------------------------
    // Geometry
    // ---------------------------------------------------------------------------------------------

    @Override
    public ItemStack itemUnderMouse(int mouseX, int mouseY) {
        int field = fieldAt(mouseX, mouseY);
        if (field < 0) {
            return null;
        }
        ItemKey key = null;
        if (field < 9) {
            key = draft.ingredient(inPage * 9 + field);
        } else if (field == 100) {
            key = draft.mainItem();
        } else if (field >= 110 && field < 110 + CustomRecipeDraft.MAX_BYPRODUCTS) {
            key = draft.byproductItem(field - 110);
        }
        if (key == null) {
            return null;
        }
        ItemStack stack = key.toStack(1);
        return stack != null && stack.getItem() != null ? stack : null;
    }

    private int fieldAt(int mouseX, int mouseY) {
        int lx = mouseX - guiLeft;
        int ly = mouseY - guiTop;
        for (int i = 0; i < 9; i++) {
            int col = i % 3;
            int row = i / 3;
            int x = GRID_X + col * FIELD_SIZE;
            int y = GRID_Y + row * FIELD_SIZE;
            if (lx >= x - 1 && lx < x + FIELD_SIZE - 1 && ly >= y - 1 && ly < y + FIELD_SIZE - 1) {
                return i;
            }
        }
        if (inside(lx, ly, MAIN_X, MAIN_Y)) {
            return 100;
        }
        for (int i = 0; i < CustomRecipeDraft.MAX_BYPRODUCTS; i++) {
            if (inside(lx, ly, BYPRODUCT_X + i * FIELD_SIZE, BYPRODUCT_Y)) {
                return 110 + i;
            }
        }
        for (int i = 0; i < CustomRecipeDraft.MAX_FLUIDS; i++) {
            if (inside(lx, ly, FLUID_X, FLUID_Y + i * FIELD_SIZE)) {
                return 120 + i;
            }
        }
        return -1;
    }

    private static boolean inside(int lx, int ly, int x, int y) {
        return lx >= x - 1 && lx < x + FIELD_SIZE - 1 && ly >= y - 1 && ly < y + FIELD_SIZE - 1;
    }

    // ---------------------------------------------------------------------------------------------
    // Input
    // ---------------------------------------------------------------------------------------------

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        int field = fieldAt(mouseX, mouseY);
        if (field >= 0) {
            handleField(field, mouseButton);
            return;
        }
        if (mouseButton == 0 && clickButtons(mouseX, mouseY, mouseButton)) {
            return;
        }
        if (clickRail(mouseX, mouseY, mouseButton)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    private void handleField(int field, int button) {
        if (button == 2) {
            int slot = field >= 0 && field < 9 ? inPage * 9 + field : -1;
            if (slot >= 0) {
                draft.toggleKept(slot);
                dirty = true;
            }
            return;
        }
        if (button == 1) {
            clearField(field);
            return;
        }
        if (button != 0 || mc == null || mc.thePlayer == null) {
            return;
        }
        ItemStack carried = mc.thePlayer.inventory.getItemStack();
        if (carried == null) {
            mc.displayGuiScreen(
                new io.github.miguelsilvaporto.sccport.logic.client.LogicItemPickerScreen(
                    this,
                    field >= 120,
                    picked -> {
                        if (field >= 120) {
                            if (picked.isFluid() && draft.putFluid(
                                field - 120,
                                FluidKey.of(
                                    picked.fluid()
                                        .getFluid(),
                                    null),
                                1000)) {
                                dirty = true;
                                feedback = tr("scc_processing.gui.custom.unsaved");
                            }
                        } else if (picked.item() != null) {
                            putStack(
                                field,
                                picked.item()
                                    .toStack(1));
                        }
                    }));
            return;
        }
        if (field >= 120) {
            putFluidFromCarried(field - 120, carried);
            return;
        }
        putStack(field, carried);
    }

    private void putStack(int field, ItemStack carried) {
        if (carried == null || carried.getItem() == null || carried.stackSize <= 0) {
            return;
        }
        ItemKey key = ItemKey.of(carried);
        if (key == null) {
            return;
        }
        if (field < 9) {
            int slot = inPage * 9 + field;
            draft.putIngredient(slot, key, carried.stackSize, false);
        } else if (field == 100) {
            draft.setMain(key, carried.stackSize);
        } else {
            int index = field - 110;
            if (index >= 0 && index < CustomRecipeDraft.MAX_BYPRODUCTS) {
                int chance = draft.byproductItem(index) == null ? 10000 : draft.byproductChance(index);
                if (draft.byproductItem(index) != null && key.equals(draft.byproductItem(index))) {
                    draft.setByproduct(index, key, carried.stackSize, chance);
                } else {
                    draft.setByproduct(index, key, carried.stackSize, chance);
                }
            }
        }
        dirty = true;
        feedback = tr("scc_processing.gui.custom.unsaved");
    }

    private void putFluidFromCarried(int index, ItemStack carried) {
        if (carried == null || carried.getItem() == null || carried.stackSize <= 0) {
            return;
        }
        FluidStack fluid = CustomRecipeFluids.resolve(carried);
        if (fluid == null || fluid.getFluid() == null || fluid.amount <= 0) {
            return;
        }
        FluidKey key = FluidKey.of(fluid.getFluid(), fluid.tag);
        if (key != null && draft.putFluid(index, key, fluid.amount)) {
            dirty = true;
            feedback = tr("scc_processing.gui.custom.unsaved");
        }
    }

    private void clearField(int field) {
        boolean had = false;
        if (field < 9) {
            int slot = inPage * 9 + field;
            had = draft.ingredient(slot) != null;
            draft.clearIngredient(slot);
        } else if (field == 100) {
            had = draft.mainItem() != null;
            draft.clearMain();
        } else if (field >= 110 && field < 110 + CustomRecipeDraft.MAX_BYPRODUCTS) {
            int index = field - 110;
            had = draft.byproductItem(index) != null;
            draft.clearByproduct(index);
        } else if (field >= 120 && field < 120 + CustomRecipeDraft.MAX_FLUIDS) {
            int index = field - 120;
            had = draft.fluidName(index) != null;
            draft.clearFluid(index);
        }
        if (had) {
            dirty = true;
            feedback = tr("scc_processing.gui.custom.unsaved");
        }
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && mc != null) {
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            int field = fieldAt(mouseX, mouseY);
            if (field >= 0) {
                int step = isCtrlKeyDown() ? 64 : (isShiftKeyDown() ? 8 : 1);
                int delta = wheel > 0 ? step : -step;
                if (field < 9) {
                    draft.adjustIngredient(inPage * 9 + field, delta);
                } else if (field == 100) {
                    draft.adjustMain(delta);
                } else if (field >= 110 && field < 110 + CustomRecipeDraft.MAX_BYPRODUCTS) {
                    if (isShiftKeyDown()) {
                        int chanceStep = isCtrlKeyDown() ? 100 : 500;
                        draft.setByproductChance(
                            field - 110,
                            draft.byproductChance(field - 110) + (wheel > 0 ? chanceStep : -chanceStep));
                    } else {
                        draft.adjustByproductCount(field - 110, delta);
                    }
                } else if (field >= 120 && field < 120 + CustomRecipeDraft.MAX_FLUIDS) {
                    int fluidStep = isCtrlKeyDown() ? 10000 : (isShiftKeyDown() ? 1000 : 100);
                    draft.adjustFluid(field - 120, wheel > 0 ? fluidStep : -fluidStep);
                }
                dirty = true;
                return;
            }
        }
        super.handleMouseInput();
    }

    @Override
    public void onGuiClosed() {
        saveIfDirty();
        super.onGuiClosed();
    }

    // ---------------------------------------------------------------------------------------------
    // Drawing
    // ---------------------------------------------------------------------------------------------

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        int left = guiLeft;
        int top = guiTop;
        SccGui.panel(left, top, IMAGE_W, IMAGE_H, SccGui.BG);
        SccGui.header(left + 1, top + 1, IMAGE_W - 2, 14);
        RenderHelper.enableGUIStandardItemLighting();
        try {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            for (int i = 0; i < 9; i++) {
                int col = i % 3;
                int row = i / 3;
                int x = left + GRID_X + col * FIELD_SIZE;
                int y = top + GRID_Y + row * FIELD_SIZE;
                SccGui.slot(x, y);
                int slot = inPage * 9 + i;
                renderItem(draft.ingredient(slot), draft.ingredientCount(slot), x, y);
                if (draft.ingredient(slot) != null && draft.ingredientKept(slot)) {
                    SccGui.rectAmongItems(x + 1, y + 1, x + 5, y + 2, SccGui.WARN);
                    SccGui.rectAmongItems(x + 1, y + 1, x + 2, y + 5, SccGui.WARN);
                }
            }
            SccGui.outlineAmongItems(left + MAIN_X - 3, top + MAIN_Y - 3, 24, 24, SccGui.ACCENT);
            SccGui.slot(left + MAIN_X, top + MAIN_Y);
            renderItem(draft.mainItem(), draft.mainCount(), left + MAIN_X, top + MAIN_Y);
            for (int i = 0; i < CustomRecipeDraft.MAX_BYPRODUCTS; i++) {
                int x = left + BYPRODUCT_X + i * FIELD_SIZE;
                int y = top + BYPRODUCT_Y;
                SccGui.slot(x, y);
                renderItem(draft.byproductItem(i), draft.byproductCount(i), x, y);
            }
            for (int i = 0; i < CustomRecipeDraft.MAX_FLUIDS; i++) {
                int x = left + FLUID_X;
                int y = top + FLUID_Y + i * FIELD_SIZE;
                SccGui.slot(x, y);
                SccGui.rectAmongItems(x, y - 4, x + 18, y - 2, 0xFF3A7BD5);
                renderFluid(i, x, y);
            }
            SccGui.slotsAround(left + 8, top + CustomRecipeMenu.INV_Y, 9, 3);
            SccGui.slotsAround(left + 8, top + CustomRecipeMenu.HOTBAR_Y, 9, 1);
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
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
        itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x + 1, y + 1);
        if (count > 1) {
            SccGui.count(fontRendererObj, x, y, Integer.toString(count), true);
        }
    }

    private void renderFluid(int index, int x, int y) {
        FluidKey key = draft.fluidKey(index);
        if (key == null || key.getFluid() == null) {
            return;
        }
        Fluid fluid = key.getFluid();
        int amount = draft.fluidAmount(index);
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
            drawTexturedModelRectFromIcon(x + 1, y + 1, icon, 16, 16);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        } else {
            SccGui.rect(x + 2, y + 2, x + 16, y + 16, SccGui.FLUID_FALLBACK);
        }
        if (amount > 0) {
            SccGui.count(fontRendererObj, x, y, Integer.toString(amount), true);
        }
    }

    @Override
    protected void drawWindowForeground(int mouseX, int mouseY) {
        super.drawWindowForeground(mouseX, mouseY);
        String status = feedback;
        int color = SccGui.MUTED;
        if (status == null || status.isEmpty()) {
            if (!draft.usable() && !draft.isEmpty()) {
                status = tr("scc_processing.gui.custom.incomplete");
                color = SccGui.WARN;
            } else if (dirty) {
                status = tr("scc_processing.gui.custom.unsaved");
                color = SccGui.TEXT;
            } else if (draft.isEmpty()) {
                status = tr("scc_processing.gui.custom.empty");
            } else if (draft.flow()
                .routed()) {
                    status = tr("scc_processing.gui.custom.flow.summary", flowSummary(draft.flow()));
                    color = SccGui.ACCENT;
                } else {
                    status = tr(
                        "scc_processing.gui.custom.slots",
                        Integer.valueOf(selectedSlot + 1),
                        Integer.valueOf(slotsForTier()));
                }
        }
        drawWrapped(status, 8, 101, IMAGE_W - 16, color);
    }

    private void drawWrapped(String text, int x, int y, int maxWidth, int color) {
        if (text == null || text.isEmpty()) {
            return;
        }
        List<String> lines = fontRendererObj.listFormattedStringToWidth(text, maxWidth);
        for (int i = 0; i < lines.size() && i < 2; i++) {
            fontRendererObj.drawString(lines.get(i), x, y + i * 10, color, false);
        }
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (!modalOpen()) {
            if (drawButtonTooltip(mouseX, mouseY)) {
                return;
            }
            if (drawRailTooltip(mouseX, mouseY)) {
                return;
            }
            int tab = tabAt(mouseX, mouseY);
            if (tab >= 0) {
                TaughtRecipe recipe = recipeAt(tab);
                List<String> lines = new ArrayList<String>();
                if (recipe == null) {
                    lines.add("\u00a77" + tr("scc_processing.gui.custom.tab.empty", Integer.valueOf(tab + 1)));
                } else {
                    String title = recipe.flow() != null && !recipe.flow()
                        .name()
                        .isEmpty() ? recipe.flow()
                            .name() : outputName(recipe.output());
                    lines.add("\u00a7f" + tr("scc_processing.gui.custom.tab", Integer.valueOf(tab + 1), title));
                }
                drawTooltip(lines, mouseX, mouseY);
                return;
            }
        }
        int field = fieldAt(mouseX, mouseY);
        if (field >= 0) {
            List<String> lines = fieldTooltip(field);
            if (!lines.isEmpty()) {
                drawTooltip(lines, mouseX, mouseY);
            }
        }
    }

    private int tabAt(int mouseX, int mouseY) {
        int lx = mouseX - guiLeft;
        int ly = mouseY - guiTop;
        if (ly < TABS_Y || ly >= TABS_Y + 12 || lx < TABS_X) {
            return -1;
        }
        int index = (lx - TABS_X) / 12;
        if (index < 0 || index >= tabSlots.size() || lx >= TABS_X + index * 12 + 11) {
            return -1;
        }
        return tabSlots.get(index)
            .intValue();
    }

    private List<String> fieldTooltip(int field) {
        List<String> lines = new ArrayList<String>();
        if (field < 9) {
            int slot = inPage * 9 + field;
            ItemKey key = draft.ingredient(slot);
            if (key != null) {
                ItemStack stack = key.toStack(1);
                lines.add("\u00a7f" + (stack == null ? key.toString() : stack.getDisplayName()));
                lines.add(
                    "\u00a77" + tr(
                        "scc_processing.gui.custom.tooltip_ingredient",
                        Integer.valueOf(draft.ingredientCount(slot))));
                lines.add(
                    draft.ingredientKept(slot) ? "\u00a76" + tr("scc_processing.gui.custom.keep")
                        : "\u00a77" + tr("scc_processing.gui.custom.consumed"));
                lines.add("\u00a78" + tr("scc_processing.gui.custom.keep.tip"));
            } else {
                lines.add("\u00a77" + tr("scc_processing.gui.custom.empty_ingredient"));
            }
            lines.add("\u00a78" + tr("scc_processing.gui.custom.clearfield"));
            return lines;
        }
        if (field == 100) {
            if (draft.mainItem() == null) {
                lines.add("\u00a77" + tr("scc_processing.gui.custom.main"));
            } else {
                ItemStack stack = draft.mainItem()
                    .toStack(1);
                lines.add(
                    "\u00a7f" + (stack == null ? draft.mainItem()
                        .toString() : stack.getDisplayName()));
                lines
                    .add("\u00a77" + tr("scc_processing.gui.custom.tooltip_count", Integer.valueOf(draft.mainCount())));
            }
            for (RecipeFluid fluid : draft.fluidOutputs()) {
                lines.add(
                    "\u00a7b+ " + fluid.fluid()
                        .getName()
                        + " "
                        + tr("scc_processing.gui.custom.tooltip_fluid", Integer.valueOf(fluid.amount())));
            }
            lines.add("\u00a77" + tr("scc_processing.gui.custom.main.tip"));
            lines.add("\u00a78" + tr("scc_processing.gui.custom.clearfield"));
            return lines;
        }
        if (field >= 110 && field < 110 + CustomRecipeDraft.MAX_BYPRODUCTS) {
            int index = field - 110;
            ItemKey key = draft.byproductItem(index);
            if (key != null) {
                ItemStack stack = key.toStack(1);
                lines.add("\u00a7f" + (stack == null ? key.toString() : stack.getDisplayName()));
                lines.add(
                    "\u00a77" + tr(
                        "scc_processing.gui.custom.tooltip_byproduct",
                        Integer.valueOf(draft.byproductCount(index)),
                        formatChance(draft.byproductChance(index))));
                lines.add("\u00a78" + tr("scc_processing.gui.custom.byproduct.tip"));
                lines.add("\u00a78" + tr("scc_processing.gui.custom.byproduct.scroll"));
            } else {
                lines.add("\u00a77" + tr("scc_processing.gui.custom.byproduct"));
            }
            lines.add("\u00a78" + tr("scc_processing.gui.custom.clearfield"));
            return lines;
        }
        if (field >= 120 && field < 120 + CustomRecipeDraft.MAX_FLUIDS) {
            int index = field - 120;
            FluidKey key = draft.fluidKey(index);
            if (key != null && key.getFluid() != null) {
                lines.add(
                    "\u00a7f" + key.getFluid()
                        .getLocalizedName());
                lines.add(
                    "\u00a77"
                        + tr("scc_processing.gui.custom.tooltip_fluid", Integer.valueOf(draft.fluidAmount(index))));
            } else {
                lines.add("\u00a77" + tr("scc_processing.gui.custom.fluid"));
            }
            lines.add("\u00a78" + tr("scc_processing.gui.custom.fluid.tip"));
            lines.add("\u00a78" + tr("scc_processing.gui.custom.clearfield"));
        }
        return lines;
    }

    private static String outputName(ItemKey key) {
        ItemStack out = key == null ? null : key.toStack(1);
        return out == null ? String.valueOf(key) : out.getDisplayName();
    }

    private String flowSummary(RecipeFlow flow) {
        List<String> parts = new ArrayList<String>();
        if (flow.lastWave() > 0) {
            parts.add(tr("scc_processing.gui.custom.flow.waves", Integer.valueOf(flow.lastWave() + 1)));
        }
        int linked = 0;
        for (int i = 0; i < RecipeFlow.MAX_INPUTS; i++) {
            RecipeFlow.Route route = flow.route(i);
            if (route.target() > 0) {
                linked++;
            }
        }
        for (int i = 0; i < RecipeFlow.MAX_FLUIDS; i++) {
            if (flow.fluidTarget(i) > 0) {
                linked++;
            }
        }
        if (flow.hasSpread()) {
            parts.add(tr("scc_processing.gui.custom.flow.spread"));
        } else if (linked > 0) {
            parts.add(tr("scc_processing.gui.custom.flow.linked", Integer.valueOf(linked)));
        }
        if (flow.redstoneOut() > 0) {
            parts.add(
                tr("scc_processing.gui.custom.flow.rsout", tr("scc_processing.gui.flow.rsout." + flow.redstoneOut())));
        }
        if (flow.redstoneIn() > 0) {
            parts.add(
                tr("scc_processing.gui.custom.flow.rsin", tr("scc_processing.gui.flow.rsin." + flow.redstoneIn())));
        }
        if (flow.resultFrom() > 0) {
            parts.add("\u2192 #" + flow.resultFrom());
        }
        if (parts.isEmpty()) {
            return tr("scc_processing.gui.custom.flow.custom");
        }
        StringBuilder joined = new StringBuilder();
        for (String part : parts) {
            if (joined.length() > 0) {
                joined.append(", ");
            }
            joined.append(part);
        }
        return joined.toString();
    }

    private static String formatChance(int chance) {
        if (chance % 100 == 0) {
            return (chance / 100) + "%";
        }
        return String.format(java.util.Locale.ROOT, "%.2f%%", chance / 100.0D);
    }

    // ---------------------------------------------------------------------------------------------
    // Hooks used by the NEI bridge (client only)
    // ---------------------------------------------------------------------------------------------

    public boolean applyViewerRecipe(Object recipe, int recipeIndex) {
        if (!NeiCustomRecipeAdapter.fill(draft, recipe, recipeIndex)) {
            return false;
        }
        dirty = true;
        feedback = tr("scc_processing.gui.custom.unsaved");
        return true;
    }

    /** Handles a dragged item/fluid from NEI at screen coordinates; true when it landed on a field. */
    public boolean dropGhostAt(int mouseX, int mouseY, Object dragged) {
        int field = fieldAt(mouseX, mouseY);
        if (field < 0 || dragged == null) {
            return false;
        }
        if (dragged instanceof ItemStack) {
            putDraggedStack(field, (ItemStack) dragged);
            return true;
        }
        if (dragged instanceof ItemStack[]) {
            for (ItemStack stack : (ItemStack[]) dragged) {
                if (stack != null) {
                    putDraggedStack(field, stack);
                    return true;
                }
            }
        }
        if (dragged instanceof FluidStack) {
            FluidStack fluid = (FluidStack) dragged;
            if (field >= 120 && fluid.getFluid() != null) {
                FluidKey key = FluidKey.of(fluid.getFluid(), fluid.tag);
                if (key != null && draft.putFluid(field - 120, key, Math.min(1000, Math.max(1, fluid.amount)))) {
                    dirty = true;
                    return true;
                }
            }
        }
        return false;
    }

    private void putDraggedStack(int field, ItemStack stack) {
        if (stack.getItem() == null || stack.stackSize <= 0) {
            return;
        }
        if (field >= 120) {
            putFluidFromCarried(field - 120, stack);
            return;
        }
        ItemKey key = ItemKey.of(stack);
        if (key == null) {
            return;
        }
        if (field < 9) {
            draft.putIngredient(inPage * 9 + field, key, 1, false);
        } else if (field == 100) {
            draft.setMain(key, 1);
        } else {
            int index = field - 110;
            if (index >= 0 && index < CustomRecipeDraft.MAX_BYPRODUCTS) {
                draft.setByproduct(index, key, 1, RecipeByproduct.FULL_CHANCE);
            }
        }
        dirty = true;
    }
}
