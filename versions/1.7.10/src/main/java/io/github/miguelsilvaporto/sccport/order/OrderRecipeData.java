package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Answer to a recipe page request for one item, including the network rule metadata. */
public final class OrderRecipeData {

    public enum Kind {
        PAGE,
        NOT_READY,
        BUSY,
        FAILED
    }

    public static final class Slot {

        private final String ingredientKey;
        private final boolean tool;
        private final List<OrderIngredientData.Option> options;
        private final int omitted;

        public Slot(String ingredientKey, boolean tool, List<OrderIngredientData.Option> options, int omitted) {
            this.ingredientKey = ingredientKey;
            this.tool = tool;
            this.options = options == null ? Collections.<OrderIngredientData.Option>emptyList()
                : Collections.unmodifiableList(new ArrayList<OrderIngredientData.Option>(options));
            this.omitted = Math.max(0, omitted);
        }

        public String getIngredientKey() {
            return ingredientKey;
        }

        public boolean isTool() {
            return tool;
        }

        public List<OrderIngredientData.Option> getOptions() {
            return options;
        }

        public int getOmitted() {
            return omitted;
        }

        /** The accepted option with the most stock (the first after server-side sorting). */
        public ItemKey getShownItem() {
            return options.isEmpty() ? null
                : options.get(0)
                    .getItem();
        }

    }

    public static final class Card {

        private final String recipeId;
        private final int outputCount;
        private final String machineType;
        private final boolean fixed;
        private final List<Slot> slots;
        private final boolean forbiddenType;
        private final boolean forbiddenRecipe;
        private final int rank;
        private final boolean machineChoosable;
        private final boolean machineRunnable;
        private final String machinePick;
        private final List<String> machineChoices;

        public Card(String recipeId, int outputCount, String machineType, boolean fixed, List<Slot> slots) {
            this(
                recipeId,
                outputCount,
                machineType,
                fixed,
                slots,
                false,
                false,
                0,
                machineType != null && !machineType.isEmpty()
                    && !RecipeRules.CRAFTING_TYPE.equals(machineType),
                true,
                null,
                Collections.<String>emptyList());
        }

        public Card(String recipeId, int outputCount, String machineType, boolean fixed, List<Slot> slots,
            boolean forbiddenType, boolean forbiddenRecipe, int rank, boolean machineChoosable, boolean machineRunnable,
            String machinePick, List<String> machineChoices) {
            this.recipeId = recipeId;
            this.outputCount = Math.max(1, outputCount);
            this.machineType = machineType;
            this.fixed = fixed;
            this.slots = slots == null ? Collections.<Slot>emptyList()
                : Collections.unmodifiableList(new ArrayList<Slot>(slots));
            this.forbiddenType = forbiddenType;
            this.forbiddenRecipe = forbiddenRecipe;
            this.rank = Math.max(0, rank);
            this.machineChoosable = machineChoosable;
            this.machineRunnable = machineRunnable;
            this.machinePick = machinePick == null || machinePick.isEmpty() ? null : machinePick;
            this.machineChoices = machineChoices == null ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<String>(machineChoices));
        }

        public String getRecipeId() {
            return recipeId;
        }

        public int getOutputCount() {
            return outputCount;
        }

        public String getMachineType() {
            return machineType;
        }

        public boolean isFixed() {
            return fixed;
        }

        public List<Slot> getSlots() {
            return slots;
        }

        /** The network forbids this recipe type for the output item (or its machine category). */
        public boolean isForbiddenType() {
            return forbiddenType;
        }

        /** The network forbids this single recipe id for the output item. */
        public boolean isForbiddenRecipe() {
            return forbiddenRecipe;
        }

        public boolean isForbidden() {
            return forbiddenType || forbiddenRecipe;
        }

        /** 1-based place in the network order, or 0 when unranked. */
        public int getRank() {
            return rank;
        }

        public boolean isMachineChoosable() {
            return machineChoosable;
        }

        /** True when a machine for this recipe exists on the network and is not forbidden. */
        public boolean isMachineRunnable() {
            return machineRunnable;
        }

        public String getMachinePick() {
            return machinePick;
        }

        public List<String> getMachineChoices() {
            return machineChoices;
        }
    }

    private final int nonce;
    private final ItemKey item;
    private final int page;
    private final int pageSize;
    private final int totalCount;
    private final Kind kind;
    private final String reasonKey;
    private final List<Card> cards;
    private final boolean hasRule;
    private final String preferredRecipe;
    private final List<String> ruleOrder;
    private final List<String> ruleNever;

    private OrderRecipeData(int nonce, ItemKey item, int page, int pageSize, int totalCount, Kind kind,
        String reasonKey, List<Card> cards, boolean hasRule, String preferredRecipe, List<String> ruleOrder,
        List<String> ruleNever) {
        this.nonce = nonce;
        this.item = item;
        this.page = Math.max(0, page);
        this.pageSize = Math.max(1, pageSize);
        this.totalCount = Math.max(0, totalCount);
        this.kind = kind == null ? Kind.PAGE : kind;
        this.reasonKey = reasonKey;
        this.cards = cards == null ? Collections.<Card>emptyList()
            : Collections.unmodifiableList(new ArrayList<Card>(cards));
        this.hasRule = hasRule;
        this.preferredRecipe = preferredRecipe == null || preferredRecipe.isEmpty() ? null : preferredRecipe;
        this.ruleOrder = ruleOrder == null ? Collections.<String>emptyList()
            : Collections.unmodifiableList(new ArrayList<String>(ruleOrder));
        this.ruleNever = ruleNever == null ? Collections.<String>emptyList()
            : Collections.unmodifiableList(new ArrayList<String>(ruleNever));
    }

    public static OrderRecipeData page(int nonce, ItemKey item, int page, int pageSize, int totalCount,
        List<Card> cards) {
        return new OrderRecipeData(
            nonce,
            item,
            page,
            pageSize,
            totalCount,
            Kind.PAGE,
            null,
            cards,
            false,
            null,
            Collections.<String>emptyList(),
            Collections.<String>emptyList());
    }

    public static OrderRecipeData page(int nonce, ItemKey item, int page, int pageSize, int totalCount, List<Card> cards,
        RecipeRules.Rule rule) {
        boolean has = rule != null;
        return new OrderRecipeData(
            nonce,
            item,
            page,
            pageSize,
            totalCount,
            Kind.PAGE,
            null,
            cards,
            has,
            has ? rule.pick() : null,
            has ? rule.order() : Collections.<String>emptyList(),
            has ? rule.never() : Collections.<String>emptyList());
    }

    public static OrderRecipeData busy(int nonce, ItemKey item, int page, int pageSize) {
        return new OrderRecipeData(
            nonce,
            item,
            page,
            pageSize,
            0,
            Kind.BUSY,
            OrderKeys.REASON_BUSY,
            null,
            false,
            null,
            Collections.<String>emptyList(),
            Collections.<String>emptyList());
    }

    public static OrderRecipeData notReady(int nonce, ItemKey item, int page, int pageSize, String reasonKey) {
        return new OrderRecipeData(
            nonce,
            item,
            page,
            pageSize,
            0,
            Kind.NOT_READY,
            reasonKey,
            null,
            false,
            null,
            Collections.<String>emptyList(),
            Collections.<String>emptyList());
    }

    static OrderRecipeData decoded(int nonce, ItemKey item, int page, int pageSize, int totalCount, Kind kind,
        String reasonKey, List<Card> cards) {
        return new OrderRecipeData(
            nonce,
            item,
            page,
            pageSize,
            totalCount,
            kind,
            reasonKey,
            cards,
            false,
            null,
            Collections.<String>emptyList(),
            Collections.<String>emptyList());
    }

    static OrderRecipeData decoded(int nonce, ItemKey item, int page, int pageSize, int totalCount, Kind kind,
        String reasonKey, List<Card> cards, boolean hasRule, String preferredRecipe, List<String> ruleOrder,
        List<String> ruleNever) {
        return new OrderRecipeData(
            nonce,
            item,
            page,
            pageSize,
            totalCount,
            kind,
            reasonKey,
            cards,
            hasRule,
            preferredRecipe,
            ruleOrder,
            ruleNever);
    }

    public static OrderRecipeData failed(int nonce, ItemKey item, int page, int pageSize, String reasonKey) {
        return new OrderRecipeData(
            nonce,
            item,
            page,
            pageSize,
            0,
            Kind.FAILED,
            reasonKey == null ? OrderKeys.REASON_FAILED : reasonKey,
            null,
            false,
            null,
            Collections.<String>emptyList(),
            Collections.<String>emptyList());
    }

    /** Returns a copy with every accepted option list cut to at most {@code limit} entries. */
    public OrderRecipeData withAcceptedLimit(int limit) {
        int safe = Math.max(1, limit);
        List<Card> nextCards = new ArrayList<Card>(cards.size());
        for (Card card : cards) {
            List<Slot> nextSlots = new ArrayList<Slot>(
                card.getSlots()
                    .size());
            for (Slot slot : card.getSlots()) {
                List<OrderIngredientData.Option> options = slot.getOptions();
                if (options.size() <= safe) {
                    nextSlots.add(slot);
                    continue;
                }
                int omitted = slot.getOmitted() + options.size() - safe;
                nextSlots.add(new Slot(slot.getIngredientKey(), slot.isTool(), options.subList(0, safe), omitted));
            }
            nextCards.add(
                new Card(
                    card.getRecipeId(),
                    card.getOutputCount(),
                    card.getMachineType(),
                    card.isFixed(),
                    nextSlots,
                    card.isForbiddenType(),
                    card.isForbiddenRecipe(),
                    card.getRank(),
                    card.isMachineChoosable(),
                    card.isMachineRunnable(),
                    card.getMachinePick(),
                    card.getMachineChoices()));
        }
        return new OrderRecipeData(
            nonce,
            item,
            page,
            pageSize,
            totalCount,
            kind,
            reasonKey,
            nextCards,
            hasRule,
            preferredRecipe,
            ruleOrder,
            ruleNever);
    }

    public int getNonce() {
        return nonce;
    }

    public ItemKey getItem() {
        return item;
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
        return totalCount <= 0 ? 0 : (totalCount + pageSize - 1) / pageSize;
    }

    public Kind getKind() {
        return kind;
    }

    public String getReasonKey() {
        return reasonKey;
    }

    public List<Card> getCards() {
        return cards;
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
}
