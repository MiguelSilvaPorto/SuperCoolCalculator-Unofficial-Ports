/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client-side recipe picker model adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX)
 * RecipePicker: Automatic card, recipe cards with ingredient grids, paging for server recipes,
 * network rule docs (badge, never/dim, rank) and the original Shift/right/Ctrl/machine clicks.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.order.OrderRecipeData;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Pure layout, paging, rule state and click rules of the recipe picker inside the craft tree. */
@SideOnly(Side.CLIENT)
public final class OrderRecipePickerModel {

    public static final int HEAD = 18;
    public static final int FOOT = 14;
    public static final int GAP = 3;
    public static final int WHEEL = 22;
    public static final int AUTOMATIC_H = 24;
    public static final int CLOSE_SIZE = 12;

    public static final class CardLayout {

        private final OrderRecipeData.Card card;
        private final int y;
        private final int height;
        private final int cols;
        private final int rows;
        private final int arrowX;
        private final int outputX;
        private int machineX;

        CardLayout(OrderRecipeData.Card card, int y, int height, int cols, int rows, int arrowX, int machineX) {
            this.card = card;
            this.y = y;
            this.height = height;
            this.cols = cols;
            this.rows = rows;
            this.arrowX = arrowX;
            this.outputX = arrowX + 22;
            this.machineX = machineX;
        }

        public OrderRecipeData.Card card() {
            return card;
        }

        public int y() {
            return y;
        }

        public int height() {
            return height;
        }

        public int cols() {
            return cols;
        }

        public int rows() {
            return rows;
        }

        public int arrowX() {
            return arrowX;
        }

        public int outputX() {
            return outputX;
        }

        public int machineX() {
            return machineX;
        }

        public int slotX(int index) {
            return 14 + (index % cols) * 18;
        }

        public int slotY(int index) {
            return 3 + (index / cols) * 18;
        }
    }

    public enum Action {
        PICK,
        FRONT,
        NEVER_TYPE,
        NEVER_RECIPE,
        PICK_MACHINE
    }

    public static final class Pick {

        public final boolean automatic;
        public final String recipeId;
        public final Action action;
        public final String typeId;
        public final String machineCategory;
        public final String machineNext;
        public final boolean neverOn;

        private Pick(boolean automatic, String recipeId) {
            this(automatic, recipeId, Action.PICK, null, null, null, false);
        }

        private Pick(boolean automatic, String recipeId, Action action, String typeId, String machineCategory,
            String machineNext, boolean neverOn) {
            this.automatic = automatic;
            this.recipeId = recipeId;
            this.action = action;
            this.typeId = typeId;
            this.machineCategory = machineCategory;
            this.machineNext = machineNext;
            this.neverOn = neverOn;
        }

        public boolean isRuleAction() {
            return action != null && action != Action.PICK;
        }
    }

    private boolean open;
    private ItemKey item;
    private int amount;
    private String plannedRecipeId;
    private String fixedRecipeId;
    private int left;
    private int top;
    private int width;
    private int height;
    private int page;
    private int pageSize;
    private int totalCount;
    private int totalPages;
    private int pendingPage;
    private int pendingNonce;
    private boolean loading;
    private String errorKey;
    private int scroll;
    private boolean hasRule;
    private String preferredRecipe;
    private List<String> ruleOrder = Collections.emptyList();
    private List<String> ruleNever = Collections.emptyList();
    private final List<CardLayout> cards = new ArrayList<CardLayout>();
    private int contentH;
    private static final int AUTOMATIC_Y = 0;

    public boolean isOpen() {
        return open;
    }

    public void open(ItemKey item, int amount, String plannedRecipeId, String fixedRecipeId, int left, int top,
        int width, int height, int pageSize) {
        this.open = true;
        this.item = item;
        this.amount = Math.max(1, amount);
        this.plannedRecipeId = plannedRecipeId;
        this.fixedRecipeId = fixedRecipeId;
        this.left = left;
        this.top = top;
        this.width = Math.max(120, width);
        this.height = Math.max(80, height);
        this.pageSize = Math
            .max(1, Math.min(io.github.miguelsilvaporto.sccport.order.OrderLimits.MAX_RECIPE_PAGE, pageSize));
        this.page = 0;
        this.totalCount = 0;
        this.totalPages = 0;
        this.pendingPage = 0;
        this.pendingNonce = 0;
        this.loading = false;
        this.errorKey = null;
        this.scroll = 0;
        this.hasRule = false;
        this.preferredRecipe = null;
        this.ruleOrder = Collections.emptyList();
        this.ruleNever = Collections.emptyList();
        this.cards.clear();
        this.contentH = 0;
    }

    public void close() {
        open = false;
        item = null;
        cards.clear();
        errorKey = null;
        loading = false;
        pendingNonce = 0;
    }

    public ItemKey getItem() {
        return item;
    }

    public int getAmount() {
        return amount;
    }

    public String getPlannedRecipeId() {
        return plannedRecipeId;
    }

    public String getFixedRecipeId() {
        return fixedRecipeId;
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

    public int getPage() {
        return page;
    }

    public int getPageSize() {
        return pageSize;
    }

    public int getTotalCount() {
        return totalCount;
    }

    public int getTotalPages() {
        return totalPages;
    }

    public int getPendingPage() {
        return pendingPage;
    }

    public int getPendingNonce() {
        return pendingNonce;
    }

    public boolean isLoading() {
        return loading;
    }

    public String getErrorKey() {
        return errorKey;
    }

    public int getScroll() {
        return scroll;
    }

    public boolean hasRule() {
        return hasRule;
    }

    public String getPreferredRecipe() {
        return preferredRecipe;
    }

    public List<String> getRuleOrder() {
        return ruleOrder;
    }

    public List<String> getRuleNever() {
        return ruleNever;
    }

    /** True when a type is listed as never for this item in the network rule. */
    public boolean forbidsType(String typeId) {
        return typeId != null && ruleNever.contains(typeId);
    }

    /** True when this exact recipe id is listed as never for this item in the network rule. */
    public boolean forbidsRecipeId(String recipeId) {
        if (recipeId == null) {
            return false;
        }
        return ruleNever.contains(RecipeRules.recipeEntry(recipeId));
    }

    public List<CardLayout> cards() {
        return cards;
    }

    public int contentHeight() {
        return contentH;
    }

    public int areaX() {
        return left + 4;
    }

    public int areaY() {
        return top + HEAD;
    }

    public int areaW() {
        return width - 8 - 6;
    }

    public int areaH() {
        return height - HEAD - FOOT;
    }

    public void beginRequest(int page, int nonce) {
        this.pendingPage = Math.max(0, page);
        this.pendingNonce = nonce;
        this.loading = true;
        this.errorKey = null;
    }

    public boolean hasPrev() {
        return page > 0;
    }

    /** Automatic is shown as the active choice unless a fixed recipe or a network preferred recipe exists. */
    public boolean isAutomaticFixed() {
        if (fixedRecipeId != null || preferredRecipe != null) {
            return false;
        }
        for (CardLayout layout : cards) {
            if (layout.card()
                .isFixed()) {
                return false;
            }
        }
        return true;
    }

    /** The recipe shown as fixed for the item: the network pick wins over the player's own choice. */
    public String effectiveFixedRecipe() {
        if (preferredRecipe != null) {
            for (CardLayout layout : cards) {
                OrderRecipeData.Card card = layout.card();
                if (preferredRecipe.equals(card.getRecipeId()) && !card.isForbidden()) {
                    return preferredRecipe;
                }
            }
        }
        return fixedRecipeId;
    }

    public boolean hasNext() {
        return totalPages > 0 && page + 1 < totalPages;
    }

    public boolean accept(OrderRecipeData data) {
        if (!open || data == null || data.getNonce() != pendingNonce || pendingNonce == 0) {
            return false;
        }
        if (data.getItem() == null || !data.getItem()
            .equals(item)) {
            return false;
        }
        if (data.getPage() != pendingPage || data.getPageSize() != pageSize) {
            return false;
        }
        if (data.getKind() != OrderRecipeData.Kind.PAGE && !data.getCards()
            .isEmpty()) {
            return false;
        }
        loading = false;
        if (data.getKind() != OrderRecipeData.Kind.PAGE) {
            errorKey = data.getReasonKey();
            cards.clear();
            contentH = 0;
            scroll = 0;
            return true;
        }
        errorKey = null;
        hasRule = data.hasRule();
        preferredRecipe = data.getPreferredRecipe();
        ruleOrder = data.getRuleOrder();
        ruleNever = data.getRuleNever();
        boolean samePage = page == data.getPage();
        page = data.getPage();
        totalCount = data.getTotalCount();
        totalPages = data.getTotalPages();
        rebuildCards(data.getCards());
        if (!samePage) {
            scroll = 0;
        } else {
            clampScroll();
        }
        return true;
    }

    private void rebuildCards(List<OrderRecipeData.Card> source) {
        cards.clear();
        int cursor = 0;
        // Automatic card occupies 0..24.
        cursor += AUTOMATIC_H + GAP;
        for (OrderRecipeData.Card card : source) {
            List<OrderRecipeData.Slot> slots = card.getSlots();
            int cols = card.getMachineType() == null && slots.size() <= 9 ? 3 : 6;
            int rows = Math.max(1, (slots.size() + cols - 1) / cols);
            int logicHeight = Math.max(1, rows) * 18 + 6;
            int maxCol = 0;
            for (int i = 0; i < slots.size(); i++) {
                maxCol = Math.max(maxCol, (i % cols) * 18 / 18 + 1);
            }
            int arrowX = 14 + maxCol * 18 + 6;
            int machineX = Math.min(174, Math.max(96, arrowX + 22 + 18 + 10));
            cards.add(new CardLayout(card, cursor, logicHeight, cols, rows, arrowX, machineX));
            cursor += logicHeight + GAP;
        }
        contentH = cursor > 0 ? cursor - GAP : AUTOMATIC_H;
        // All machines stand in one column, behind the widest recipe.
        int column = 96;
        for (CardLayout card : cards) {
            column = Math.max(column, card.machineX);
        }
        for (CardLayout card : cards) {
            card.machineX = column;
        }
    }

    public void mouseScrolled(double wheel) {
        if (!open || wheel == 0.0D) {
            return;
        }
        scroll -= (int) Math.signum(wheel) * WHEEL;
        clampScroll();
    }

    private void clampScroll() {
        int max = Math.max(0, contentH - areaH());
        scroll = Math.max(0, Math.min(max, scroll));
    }

    public int automaticY() {
        return areaY() + AUTOMATIC_Y - scroll;
    }

    public int cardY(CardLayout card) {
        return areaY() + card.y() - scroll;
    }

    public boolean overPanel(double mouseX, double mouseY) {
        return open && mouseX >= left && mouseX < left + width && mouseY >= top && mouseY < top + height;
    }

    public int[] closeButton() {
        return new int[] { left + width - 15, top + 3, CLOSE_SIZE, CLOSE_SIZE };
    }

    public int[] prevButton() {
        return new int[] { left + width - 45, top + 3, CLOSE_SIZE, CLOSE_SIZE };
    }

    public int[] nextButton() {
        return new int[] { left + width - 30, top + 3, CLOSE_SIZE, CLOSE_SIZE };
    }

    public static boolean in(double x, double y, int[] rect) {
        return rect != null && x >= rect[0] && x < rect[0] + rect[2] && y >= rect[1] && y < rect[1] + rect[3];
    }

    /** The card under a point inside the list area, or null. */
    public CardLayout cardAt(double mouseX, double mouseY) {
        int ax = areaX();
        int ay = areaY();
        if (mouseX < ax || mouseX >= ax + areaW() || mouseY < ay || mouseY >= ay + areaH()) {
            return null;
        }
        double relY = mouseY - ay + scroll;
        for (CardLayout card : cards) {
            if (relY >= card.y() && relY < card.y() + card.height()) {
                return card;
            }
        }
        return null;
    }

    public boolean overAutomatic(double mouseX, double mouseY) {
        int ax = areaX();
        int ay = automaticY();
        return mouseX >= ax + 1 && mouseX < ax + areaW() - 1 && mouseY >= ay && mouseY < ay + AUTOMATIC_H;
    }

    public boolean slotHovered(CardLayout card, int slotIndex, double mouseX, double mouseY) {
        int sx = areaX() + 1 + card.slotX(slotIndex);
        int sy = cardY(card) + card.slotY(slotIndex);
        return mouseX >= sx && mouseX < sx + 18 && mouseY >= sy && mouseY < sy + 18;
    }

    public boolean machineHovered(CardLayout card, double mouseX, double mouseY) {
        int sx = areaX() + 1 + card.machineX();
        int sy = cardY(card) + (card.height() - 18) / 2;
        return mouseX >= sx && mouseX < sx + 18 && mouseY >= sy && mouseY < sy + 18;
    }

    public boolean outputHovered(CardLayout card, double mouseX, double mouseY) {
        int sx = areaX() + 1 + card.outputX();
        int sy = cardY(card) + (card.height() - 18) / 2;
        return mouseX >= sx && mouseX < sx + 18 && mouseY >= sy && mouseY < sy + 18;
    }

    /** Left click inside the picker without modifier keys. */
    public Pick click(double mouseX, double mouseY, int button) {
        return click(mouseX, mouseY, button, false, false);
    }

    /**
     * Click inside the picker. Shift+left sends FRONT, right-click toggles NEVER_RECIPE (or
     * NEVER_TYPE when Ctrl is held or the type is already never), and clicking a machine cycles
     * the machine pin, as in the original RecipePicker.
     */
    public Pick click(double mouseX, double mouseY, int button, boolean shift, boolean ctrl) {
        if (!open) {
            return null;
        }
        if (in(mouseX, mouseY, closeButton()) && button == 0) {
            close();
            return null;
        }
        if (!overPanel(mouseX, mouseY)) {
            close();
            return null;
        }
        if (loading || errorKey != null) {
            return null;
        }
        CardLayout card = cardAt(mouseX, mouseY);
        if (card != null) {
            OrderRecipeData.Card data = card.card();
            if (data.isMachineChoosable() && machineHovered(card, mouseX, mouseY)) {
                String next = nextMachine(data);
                return new Pick(
                    false,
                    null,
                    Action.PICK_MACHINE,
                    null,
                    data.getMachineType(),
                    next,
                    false);
            }
            if (button == 1 || shift) {
                String typeId = recipeType(data);
                boolean toggleType = button == 1 && (ctrl || data.isForbiddenType() || forbidsType(typeId));
                if (toggleType) {
                    boolean turnOn = !data.isForbiddenType() && !forbidsType(typeId);
                    return new Pick(false, null, Action.NEVER_TYPE, typeId, null, null, turnOn);
                }
                if (button == 1) {
                    boolean turnOn = !data.isForbiddenRecipe() && !forbidsRecipeId(data.getRecipeId());
                    return new Pick(false, data.getRecipeId(), Action.NEVER_RECIPE, typeId, null, null, turnOn);
                }
                return new Pick(false, null, Action.FRONT, typeId, null, null, false);
            }
            if (button == 1) {
                return null;
            }
            if (button == 0) {
                return new Pick(false, data.getRecipeId());
            }
            return null;
        }
        if (overAutomatic(mouseX, mouseY) && button == 0) {
            return new Pick(true, null);
        }
        return null;
    }

    private static String nextMachine(OrderRecipeData.Card card) {
        List<String> choices = card.getMachineChoices();
        if (choices == null || choices.isEmpty()) {
            return null;
        }
        String current = card.getMachinePick();
        if (current == null || !choices.contains(current)) {
            return choices.get(0);
        }
        int index = choices.indexOf(current);
        return index >= 0 && index + 1 < choices.size() ? choices.get(index + 1) : null;
    }

    /** The recipe type key used by the rules (crafting recipes use minecraft:crafting). */
    public static String recipeType(OrderRecipeData.Card card) {
        if (card == null) {
            return RecipeRules.CRAFTING_TYPE;
        }
        String type = card.getMachineType();
        return type == null || type.isEmpty() ? RecipeRules.CRAFTING_TYPE : type;
    }

    /**
     * Converts a rule action returned by {@link #click(double, double, int, boolean, boolean)} into
     * the wire op text applied by the controller, or null for a normal pick.
     */
    public static String actionOp(Pick pick, String encodedItemKey) {
        if (pick == null || !pick.isRuleAction() || encodedItemKey == null || encodedItemKey.isEmpty()) {
            return null;
        }
        switch (pick.action) {
            case FRONT:
                return "front\t" + encodedItemKey + "\t" + pick.typeId;
            case NEVER_TYPE:
                return "never\t" + encodedItemKey + "\t" + pick.typeId + "\t" + (pick.neverOn ? "1" : "0");
            case NEVER_RECIPE:
                return "never\t" + encodedItemKey + "\t" + RecipeRules.recipeEntry(pick.recipeId) + "\t"
                    + (pick.neverOn ? "1" : "0");
            case PICK_MACHINE:
                return "pick\t@" + pick.machineCategory + "\t" + (pick.machineNext == null ? "" : pick.machineNext);
            default:
                return null;
        }
    }

    /** Keys shown in the network-rule badge tooltip, without the item key markup. */
    public List<String> ruleSummaryKeys() {
        Set<String> values = new LinkedHashSet<String>();
        if (preferredRecipe != null) {
            values.add(preferredRecipe);
        }
        values.addAll(ruleOrder);
        values.addAll(ruleNever);
        return new ArrayList<String>(values);
    }

    public static Pick automaticPick() {
        return new Pick(true, null);
    }
}
