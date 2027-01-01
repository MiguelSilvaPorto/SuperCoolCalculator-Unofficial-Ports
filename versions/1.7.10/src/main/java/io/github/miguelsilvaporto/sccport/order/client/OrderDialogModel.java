/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Window size, amount presets, mouse wheel steps, preview delay, max button and confirm flow
 * adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT), client/screen/OrderDialog.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.miguelsilvaporto.sccport.order.OrderAmount;
import io.github.miguelsilvaporto.sccport.order.OrderKeys;
import io.github.miguelsilvaporto.sccport.order.OrderLimits;
import io.github.miguelsilvaporto.sccport.order.OrderPlanData;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Pure state, layout and input rules of the order dialog. The client window renders it and sends
 * the plan, max and order requests through {@link Actions}; tests drive it without a game window.
 */
public final class OrderDialogModel {

    public static final int WIDTH = 230;
    public static final int HEIGHT = 156;
    public static final int COST_TOP = 128;
    public static final int COST_COLS = 11;
    public static final int COST_CELL = 18;
    public static final int COST_ROWS_MAX = 3;
    public static final int PREVIEW_DELAY_MS = 250;
    /** Time after asking for a plan before the dialog tells the player it is still working. */
    public static final long WORKING_DELAY_MS = 1000L;
    public static final int AMOUNT_Y = 72;
    public static final int AMOUNT_H = 14;
    public static final int AMOUNT_X = 52;
    /** Below the slot of the item, which ends at 34; the original lets the buttons cover it. */
    public static final int PRESET_Y = 36;
    public static final int MAX_AMOUNT = OrderLimits.MAX_AMOUNT;
    public static final int[] PRESETS = new int[] { 1, 8, 32, 64 };

    public interface Actions {

        void sendPlan(ItemKey item, int amount, int nonce);

        void sendMax(ItemKey item, int nonce);

        void sendOrder(ItemKey item, int amount);

        /** Opens the craft tree for the current item and amount. */
        default void openTree(ItemKey item, int amount) {}

        /** Lets orders use enchanted ingredients, or not; told with the next plan. */
        default void setEnchanted(boolean allowed) {}
    }

    public static final class Button {

        private final String id;
        private final int x;
        private final int y;
        private final int width;
        private final int height;

        private Button(String id, int x, int y, int width, int height) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        public String getId() {
            return id;
        }

        public int getX() {
            return x;
        }

        public int getY() {
            return y;
        }

        public int getWidth() {
            return width;
        }

        public int getHeight() {
            return height;
        }

        public boolean isOver(int mouseX, int mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }
    }

    private final Actions actions;
    private ItemKey item;
    private String amount = "1";
    private boolean open;
    private boolean focused = true;
    private boolean pristine = true;
    private long openedAt;
    private int x;
    private int y;
    private int width = WIDTH;
    private int height = HEIGHT;
    private int costCols = COST_COLS;
    private int costRows;
    private int costTotalRows;
    private int costScroll;
    private long planDueAt = -1L;
    private int nonceCounter;
    private int awaitingPlanNonce;
    private ItemKey awaitingPlanItem;
    private int awaitingPlanAmount;
    private long awaitingPlanSince;
    private int awaitingMaxNonce;
    private long awaitingMaxSince = -1L;
    private boolean confirmWhenReady;
    private OrderPlanData plan;
    private String maxErrorKey;
    private long revision;
    private int lastScreenWidth = 427;
    private int lastScreenHeight = 240;

    public OrderDialogModel(Actions actions) {
        if (actions == null) {
            throw new IllegalArgumentException("actions");
        }
        this.actions = actions;
    }

    public boolean isOpen() {
        return open;
    }

    public ItemKey getItem() {
        return item;
    }

    public String getAmountText() {
        return amount;
    }

    public boolean isFocused() {
        return focused;
    }

    public boolean isPristine() {
        return pristine;
    }

    public long getOpenedAt() {
        return openedAt;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public long getRevision() {
        return revision;
    }

    public int getScreenWidth() {
        return lastScreenWidth;
    }

    public int getScreenHeight() {
        return lastScreenHeight;
    }

    /** Re-requests the preview after a fixed choice changed (the tree already re-planned on the server). */
    public void refreshPlan() {
        if (!open || item == null) {
            return;
        }
        plan = null;
        confirmWhenReady = false;
        maxErrorKey = null;
        awaitingPlanNonce = 0;
        awaitingPlanSince = 0L;
        awaitingMaxNonce = 0;
        awaitingMaxSince = -1L;
        planDueAt = 0L;
        revision++;
    }

    public OrderPlanData getPlan() {
        return plan;
    }

    public String getMaxErrorKey() {
        return maxErrorKey;
    }

    public boolean isConfirmWhenReady() {
        return confirmWhenReady;
    }

    public int getCostCols() {
        return costCols;
    }

    public int getCostRows() {
        return costRows;
    }

    public int getCostTotalRows() {
        return costTotalRows;
    }

    public int getCostScroll() {
        return costScroll;
    }

    public List<OrderPlanData.Material> getMaterials() {
        if (plan == null || plan.getKind() != OrderPlanData.Kind.PLAN) {
            return Collections.emptyList();
        }
        return plan.getMaterials();
    }

    /** Opens the dialog for an item and optional preset amount; time and screen size are given. */
    public void open(ItemKey item, long presetAmount, long now, int screenWidth, int screenHeight) {
        if (item == null) {
            return;
        }
        this.item = item;
        this.amount = String.valueOf(clamp(presetAmount >= 1L ? presetAmount : 1L, 1L, MAX_AMOUNT));
        this.open = true;
        this.focused = true;
        this.pristine = true;
        this.openedAt = now;
        this.plan = null;
        this.confirmWhenReady = false;
        this.maxErrorKey = null;
        this.costScroll = 0;
        this.planDueAt = now + PREVIEW_DELAY_MS;
        this.awaitingPlanNonce = 0;
        this.awaitingPlanSince = 0L;
        this.awaitingMaxNonce = 0;
        this.awaitingMaxSince = -1L;
        this.awaitingPlanItem = null;
        this.awaitingPlanAmount = 0;
        this.revision++;
        layout(screenWidth, screenHeight);
    }

    public void close() {
        boolean wasOpen = open;
        open = false;
        item = null;
        plan = null;
        confirmWhenReady = false;
        maxErrorKey = null;
        planDueAt = -1L;
        awaitingPlanNonce = 0;
        awaitingPlanSince = 0L;
        awaitingMaxNonce = 0;
        awaitingMaxSince = -1L;
        awaitingPlanItem = null;
        awaitingPlanAmount = 0;
        costScroll = 0;
        focused = false;
        if (wasOpen) {
            revision++;
        }
    }

    /** Largest amount allowed by the amount field rules: expression results clamp to at least 1. */
    public int previewAmount() {
        long value = OrderAmount.eval(amount);
        if (value == OrderAmount.INVALID) {
            return 0;
        }
        long clamped = OrderAmount.isExpression(amount) ? Math.max(1L, Math.min(MAX_AMOUNT, value))
            : Math.max(0L, Math.min(MAX_AMOUNT, value));
        return (int) clamped;
    }

    /** Amount used for confirm: blank or invalid text falls back to 1, like the original dialog. */
    public int orderAmount() {
        return (int) OrderAmount.clamped(amount, 1L, MAX_AMOUNT, 1L);
    }

    public String getReasonKey() {
        if (maxErrorKey != null) {
            return maxErrorKey;
        }
        if (plan != null && (plan.getKind() != OrderPlanData.Kind.PLAN || !plan.isPossible())) {
            return plan.getReasonKey();
        }
        return null;
    }

    public boolean isWaitingForPlan() {
        return open && previewAmount() > 0
            && (plan == null || plan.getKind() != OrderPlanData.Kind.PLAN
                || plan.getAmount() != previewAmount()
                || plan.getTarget() == null
                || !plan.getTarget()
                    .equals(item));
    }

    /** True when the preview or max request has been waiting at least one second for its answer. */
    public boolean isWaitingLong(long now) {
        if (isWaitingForPlan() && awaitingPlanNonce != 0 && now - awaitingPlanSince >= WORKING_DELAY_MS) {
            return true;
        }
        return awaitingMaxNonce != 0 && awaitingMaxSince >= 0L && now - awaitingMaxSince >= WORKING_DELAY_MS;
    }

    public boolean canConfirm() {
        if (!open || item == null || maxErrorKey != null || previewAmount() <= 0) {
            return false;
        }
        if (plan == null) {
            return true;
        }
        if (plan.getKind() != OrderPlanData.Kind.PLAN) {
            return false;
        }
        return plan.isPossible() && planMatchesCurrent();
    }

    private boolean planMatchesCurrent() {
        return plan != null && plan.getKind() == OrderPlanData.Kind.PLAN
            && item != null
            && plan.getTarget() != null
            && plan.getTarget()
                .equals(item)
            && plan.getAmount() == previewAmount();
    }

    /** Sends a delayed plan request when due and finishes a waiting confirm. */
    public void tick(long now) {
        if (awaitingMaxNonce != 0 && awaitingMaxSince < 0L) {
            awaitingMaxSince = now;
        }
        if (!open || item == null) {
            return;
        }
        if (plan != null && planMatchesCurrent()) {
            planDueAt = -1L;
            return;
        }
        if (awaitingPlanNonce != 0) {
            return;
        }
        if (plan != null && plan.getKind() != OrderPlanData.Kind.PLAN) {
            if (planDueAt < 0L) {
                planDueAt = now + 500L;
            }
            if (now < planDueAt) {
                return;
            }
        } else if (planDueAt < 0L) {
            planDueAt = now + PREVIEW_DELAY_MS;
        }
        if (now < planDueAt) {
            return;
        }
        planDueAt = -1L;
        int wanted = previewAmount();
        if (wanted <= 0) {
            plan = null;
            return;
        }
        int nonce = ++nonceCounter;
        awaitingPlanNonce = nonce;
        awaitingPlanSince = now;
        awaitingPlanItem = item;
        awaitingPlanAmount = wanted;
        actions.sendPlan(item, wanted, nonce);
    }

    /** Handles a plan or max answer from the server. */
    public void onPlan(OrderPlanData data) {
        if (!open || item == null || data == null) {
            return;
        }
        if (data.getTarget() == null || !data.getTarget()
            .equals(item)) {
            return;
        }
        if (data.getKind() == OrderPlanData.Kind.MAX_ANSWER) {
            if (data.getNonce() != awaitingMaxNonce || awaitingMaxNonce == 0) {
                return;
            }
            awaitingMaxNonce = 0;
            awaitingMaxSince = -1L;
            if (data.getMaxAmount() > 0) {
                amount = String.valueOf(clamp(data.getMaxAmount(), 1L, MAX_AMOUNT));
                pristine = true;
                maxErrorKey = null;
                plan = null;
                awaitingPlanNonce = 0;
                awaitingPlanSince = 0L;
                planDueAt = 0L;
                revision++;
            } else {
                maxErrorKey = data.getReasonKey() == null ? OrderKeys.REASON_NO_RECIPE : data.getReasonKey();
                revision++;
            }
            return;
        }
        if (awaitingPlanNonce == 0 || data.getNonce() != awaitingPlanNonce) {
            return;
        }
        if (awaitingPlanItem == null || !awaitingPlanItem.equals(item) || awaitingPlanAmount != data.getAmount()) {
            return;
        }
        awaitingPlanNonce = 0;
        awaitingPlanSince = 0L;
        plan = data;
        planDueAt = -1L;
        revision++;
        if (confirmWhenReady) {
            if (data.getKind() == OrderPlanData.Kind.PLAN && data.isPossible()) {
                confirmWhenReady = false;
                submitOrder();
            } else if (data.getKind() == OrderPlanData.Kind.PLAN) {
                confirmWhenReady = false;
            }
        }
    }

    public boolean typeChar(char c) {
        if (!open || !focused || !OrderAmount.allowed(c)) {
            return false;
        }
        boolean digit = c >= '0' && c <= '9';
        if (pristine) {
            amount = !digit && c != '(' ? amount + c : String.valueOf(c);
            pristine = false;
        } else if (amount.length() < OrderAmount.MAX_LENGTH && (!digit || OrderAmount.isExpression(amount)
            || amount.trim()
                .length()
                < String.valueOf(MAX_AMOUNT)
                    .length())) {
                        amount = amount + c;
                    } else {
                        return true;
                    }
        edited();
        return true;
    }

    public boolean backspace() {
        if (!open || !focused || amount.isEmpty()) {
            return false;
        }
        amount = amount.substring(0, amount.length() - 1);
        pristine = false;
        edited();
        return true;
    }

    public void paste(String text) {
        if (!open || !focused || text == null || text.isEmpty()) {
            return;
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < text.length() && builder.length() < OrderAmount.MAX_LENGTH; i++) {
            char c = text.charAt(i);
            if (OrderAmount.allowed(c)) {
                builder.append(c);
            }
        }
        if (builder.length() == 0) {
            return;
        }
        amount = builder.toString();
        pristine = false;
        edited();
    }

    public void presetAmount(int value) {
        setAmountValue(value, false);
    }

    public void stepAmount(int delta) {
        if (!open) {
            return;
        }
        long current = previewAmount();
        if (current <= 0L) {
            current = 1L;
        }
        boolean firstStep = pristine && delta > 1 && current == 1L;
        setAmountValue(firstStep ? delta : current + delta, false);
    }

    private void setAmountValue(long value, boolean pristineFlag) {
        if (!open) {
            return;
        }
        amount = String.valueOf(clamp(value, 1L, MAX_AMOUNT));
        pristine = pristineFlag;
        edited();
    }

    private void edited() {
        plan = null;
        confirmWhenReady = false;
        maxErrorKey = null;
        awaitingPlanNonce = 0;
        awaitingPlanSince = 0L;
        awaitingMaxNonce = 0;
        awaitingMaxSince = -1L;
        awaitingPlanItem = null;
        awaitingPlanAmount = 0;
        planDueAt = -1L;
        revision++;
    }

    /** Wheel over the dialog: scrolls the cost grid or adjusts the amount with Shift/Ctrl steps. */
    public boolean mouseScrolled(int mouseX, int mouseY, double wheel, boolean shift, boolean ctrl) {
        if (!open) {
            return false;
        }
        if (wheel != 0.0D && isOverCostGrid(mouseX, mouseY) && costTotalRows > costRows) {
            costScroll = Math.max(0, Math.min(costTotalRows - costRows, costScroll - (int) Math.signum(wheel)));
            revision++;
            return true;
        }
        if (wheel != 0.0D && isInside(mouseX, mouseY)) {
            long step = OrderAmount.wheelStep(shift, ctrl);
            long current = previewAmount();
            if (current <= 0L) {
                current = 1L;
            }
            long next = OrderAmount.wheel(current, wheel, step, 1L, MAX_AMOUNT);
            if (pristine && wheel > 0.0D && step > 1L && current == 1L) {
                next = Math.min(MAX_AMOUNT, step);
            }
            amount = String.valueOf(next);
            pristine = false;
            edited();
        }
        return true;
    }

    public boolean click(int mouseX, int mouseY, int button) {
        if (!open) {
            return false;
        }
        layout(lastScreenWidth, lastScreenHeight);
        if (!isInside(mouseX, mouseY)) {
            close();
            return true;
        }
        if (button == 0) {
            String id = buttonAt(mouseX, mouseY);
            if (id != null) {
                pressButton(id);
                return true;
            }
            focused = isOverAmountField(mouseX, mouseY);
            revision++;
            return true;
        }
        return true;
    }

    public void pressButton(String id) {
        if (!open || id == null) {
            return;
        }
        if ("confirm".equals(id)) {
            confirm();
            return;
        }
        if ("cancel".equals(id)) {
            close();
            return;
        }
        if ("tree".equals(id)) {
            if (item == null) {
                return;
            }
            int wanted = previewAmount() > 0 ? previewAmount() : orderAmount();
            actions.openTree(item, wanted);
            return;
        }
        if ("enchanted".equals(id)) {
            if (item != null && plan != null && plan.getKind() == OrderPlanData.Kind.PLAN) {
                actions.setEnchanted(!plan.isEnchantedAllowed());
                confirmWhenReady = false;
                plan = null;
                planDueAt = 0L;
                awaitingPlanNonce = 0;
                revision++;
            }
            return;
        }
        if ("max".equals(id)) {
            if (item == null) {
                return;
            }
            int nonce = ++nonceCounter;
            awaitingMaxNonce = nonce;
            awaitingMaxSince = -1L;
            maxErrorKey = null;
            confirmWhenReady = false;
            revision++;
            actions.sendMax(item, nonce);
            return;
        }
        if (id.startsWith("preset:")) {
            int value = parseIntAfter(id);
            if (value > 0) {
                setAmountValue(value, false);
            }
            return;
        }
        if (id.startsWith("add:")) {
            int value = parseIntAfter(id);
            if (value > 0) {
                stepAmount(value);
            }
            return;
        }
        if (id.startsWith("sub:")) {
            int value = parseIntAfter(id);
            if (value > 0) {
                stepAmount(-value);
            }
        }
    }

    private static int parseIntAfter(String id) {
        int colon = id.indexOf(':');
        if (colon < 0 || colon == id.length() - 1) {
            return 0;
        }
        try {
            return Integer.parseInt(id.substring(colon + 1));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Confirms the order now when the plan is possible, or as soon as a fresh plan arrives. */
    public boolean confirm() {
        if (!open || item == null || maxErrorKey != null || previewAmount() <= 0) {
            return false;
        }
        if (plan != null && plan.getKind() == OrderPlanData.Kind.PLAN && planMatchesCurrent()) {
            if (plan.isPossible()) {
                submitOrder();
                return true;
            }
            confirmWhenReady = false;
            return false;
        }
        if (plan != null && plan.getKind() != OrderPlanData.Kind.PLAN) {
            // A rate-limited or not-ready answer is retried; the click waits for the fresh plan.
            confirmWhenReady = true;
            awaitingPlanNonce = 0;
            planDueAt = 0L;
            revision++;
            return false;
        }
        confirmWhenReady = true;
        awaitingPlanNonce = 0;
        planDueAt = 0L;
        revision++;
        return false;
    }

    private void submitOrder() {
        if (item == null) {
            return;
        }
        ItemKey ordered = item;
        int orderedAmount = orderAmount();
        actions.sendOrder(ordered, orderedAmount);
        close();
    }

    /** Escape: closes the dialog. */
    public boolean escape() {
        if (!open) {
            return false;
        }
        close();
        return true;
    }

    /** Enter: confirms the order. */
    public boolean enter() {
        if (!open) {
            return false;
        }
        confirm();
        return true;
    }

    public void layout(int screenWidth, int screenHeight) {
        int sw = Math.max(1, screenWidth);
        int sh = Math.max(1, screenHeight);
        lastScreenWidth = sw;
        lastScreenHeight = sh;
        int newWidth = Math.max(120, Math.min(WIDTH, Math.max(0, sw - 8)));
        if (sw >= WIDTH + 8) {
            newWidth = WIDTH;
        }
        int materials = getMaterials().size();
        int cols = Math.max(1, Math.min(COST_COLS, (newWidth - 32) / COST_CELL));
        if (newWidth == WIDTH) {
            cols = COST_COLS;
        }
        int totalRows = materials <= 0 ? 0 : (materials + cols - 1) / cols;
        int maxScreenRows = Math.max(1, (sh - 8 - COST_TOP - 34) / COST_CELL);
        int rows = Math.min(COST_ROWS_MAX, Math.min(totalRows, maxScreenRows));
        int newHeight = rows <= 0 ? HEIGHT : Math.max(HEIGHT, COST_TOP + rows * COST_CELL + 34);
        int maxHeight = Math.max(HEIGHT, sh - 8);
        if (newHeight > maxHeight) {
            newHeight = maxHeight;
        }
        int newX = Math.max(4, Math.min((sw - newWidth) / 2, Math.max(4, sw - 4 - newWidth)));
        int newY = Math.max(4, Math.min((sh - newHeight) / 2, Math.max(4, sh - 4 - newHeight)));
        int maxScroll = Math.max(0, totalRows - rows);
        int newScroll = Math.max(0, Math.min(costScroll, maxScroll));
        if (newWidth != width || newHeight != height
            || newX != x
            || newY != y
            || cols != costCols
            || rows != costRows
            || totalRows != costTotalRows
            || newScroll != costScroll) {
            width = newWidth;
            height = newHeight;
            x = newX;
            y = newY;
            costCols = cols;
            costRows = rows;
            costTotalRows = totalRows;
            costScroll = newScroll;
            revision++;
        }
    }

    public boolean isInside(int mouseX, int mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    public boolean isOverAmountField(int mouseX, int mouseY) {
        return mouseX >= x + AMOUNT_X && mouseX < x + width - 8
            && mouseY >= y + AMOUNT_Y
            && mouseY < y + AMOUNT_Y + AMOUNT_H;
    }

    public boolean isOverCostGrid(int mouseX, int mouseY) {
        if (costRows <= 0) {
            return false;
        }
        int left = x + 8;
        int right = left + costCols * COST_CELL;
        int top = y + COST_TOP;
        int bottom = top + costRows * COST_CELL;
        return mouseX >= left && mouseX < right && mouseY >= top && mouseY < bottom;
    }

    public List<Button> getButtons() {
        if (!open) {
            return Collections.emptyList();
        }
        List<Button> list = new ArrayList<Button>();
        int presetWidth = 38;
        int step = 3;
        int startX = x + 8;
        for (int preset : PRESETS) {
            int bx = startX;
            list.add(new Button("preset:" + preset, bx, y + PRESET_Y, presetWidth, 12));
            int half = (presetWidth - 1) / 2;
            list.add(new Button("add:" + preset, bx, y + PRESET_Y + 13, half, 12));
            list.add(new Button("sub:" + preset, bx + half + 1, y + PRESET_Y + 13, presetWidth - half - 1, 12));
            startX += presetWidth + step;
        }
        int maxWidth = Math.max(20, x + width - 8 - startX);
        list.add(new Button("max", startX, y + PRESET_Y, maxWidth, 25));
        list.add(new Button("confirm", x + 8, y + height - 22, 96, 16));
        list.add(new Button("cancel", x + 108, y + height - 22, 60, 16));
        list.add(new Button("enchanted", x + width - 58, y + height - 22, 16, 16));
        list.add(new Button("tree", x + width - 40, y + height - 22, 32, 16));
        return list;
    }

    /** Item of a cost-grid cell under the mouse, or null. */
    public ItemKey materialAt(int mouseX, int mouseY) {
        if (!open || !isOverCostGrid(mouseX, mouseY)) {
            return null;
        }
        List<OrderPlanData.Material> materials = getMaterials();
        if (materials.isEmpty()) {
            return null;
        }
        int relX = (mouseX - (x + 8)) / COST_CELL;
        int relY = (mouseY - (y + COST_TOP)) / COST_CELL;
        if (relX < 0 || relX >= costCols || relY < 0 || relY >= costRows) {
            return null;
        }
        int index = costScroll * costCols + relY * costCols + relX;
        return index >= 0 && index < materials.size() ? materials.get(index)
            .getItem() : null;
    }

    /** Item of a missing cost-grid cell under the mouse, or null; opens the tree focused on it. */
    public ItemKey missingAt(int mouseX, int mouseY) {
        if (!open || !isOverCostGrid(mouseX, mouseY)) {
            return null;
        }
        List<OrderPlanData.Material> materials = getMaterials();
        if (materials.isEmpty()) {
            return null;
        }
        int relX = (mouseX - (x + 8)) / COST_CELL;
        int relY = (mouseY - (y + COST_TOP)) / COST_CELL;
        if (relX < 0 || relX >= costCols || relY < 0 || relY >= costRows) {
            return null;
        }
        int index = costScroll * costCols + relY * costCols + relX;
        if (index < 0 || index >= materials.size()) {
            return null;
        }
        OrderPlanData.Material material = materials.get(index);
        return material.getMissing() > 0L ? material.getItem() : null;
    }

    public String buttonAt(int mouseX, int mouseY) {
        for (Button button : getButtons()) {
            if (button.isOver(mouseX, mouseY)) {
                return button.getId();
            }
        }
        return null;
    }

    private static long clamp(long value, long min, long max) {
        return Math.max(min, Math.min(max, value));
    }
}
