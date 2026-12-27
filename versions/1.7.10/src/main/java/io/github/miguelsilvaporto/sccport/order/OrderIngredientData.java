package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Answer to an ingredient option request: accepted items of one ingredient slot with stock. */
public final class OrderIngredientData {

    public enum Kind {
        OPTIONS,
        NOT_READY,
        BUSY,
        FAILED
    }

    public static final class Option {

        private final ItemKey item;
        private final long have;

        public Option(ItemKey item, long have) {
            this.item = item;
            this.have = Math.max(0L, have);
        }

        public ItemKey getItem() {
            return item;
        }

        public long getHave() {
            return have;
        }
    }

    private final int nonce;
    private final ItemKey item;
    private final String ingredientKey;
    private final Kind kind;
    private final String reasonKey;
    private final int totalAccepted;
    private final List<Option> options;
    private final int omitted;

    OrderIngredientData(int nonce, ItemKey item, String ingredientKey, Kind kind, String reasonKey, int totalAccepted,
        List<Option> options, int omitted) {
        this.nonce = nonce;
        this.item = item;
        this.ingredientKey = ingredientKey;
        this.kind = kind == null ? Kind.OPTIONS : kind;
        this.reasonKey = reasonKey;
        this.totalAccepted = Math.max(0, totalAccepted);
        this.options = options == null ? Collections.<Option>emptyList()
            : Collections.unmodifiableList(new ArrayList<Option>(options));
        this.omitted = Math.max(0, omitted);
    }

    public static OrderIngredientData options(int nonce, ItemKey item, String ingredientKey, int totalAccepted,
        List<Option> options, int omitted) {
        return new OrderIngredientData(nonce, item, ingredientKey, Kind.OPTIONS, null, totalAccepted, options, omitted);
    }

    public static OrderIngredientData busy(int nonce, ItemKey item, String ingredientKey) {
        return new OrderIngredientData(nonce, item, ingredientKey, Kind.BUSY, OrderKeys.REASON_BUSY, 0, null, 0);
    }

    public static OrderIngredientData notReady(int nonce, ItemKey item, String ingredientKey, String reasonKey) {
        return new OrderIngredientData(nonce, item, ingredientKey, Kind.NOT_READY, reasonKey, 0, null, 0);
    }

    public static OrderIngredientData failed(int nonce, ItemKey item, String ingredientKey, String reasonKey) {
        return new OrderIngredientData(
            nonce,
            item,
            ingredientKey,
            Kind.FAILED,
            reasonKey == null ? OrderKeys.REASON_FAILED : reasonKey,
            0,
            null,
            0);
    }

    public OrderIngredientData withOptionLimit(int limit) {
        int safe = Math.max(0, limit);
        if (options.size() <= safe) {
            return this;
        }
        int cut = options.size() - safe;
        return new OrderIngredientData(
            nonce,
            item,
            ingredientKey,
            kind,
            reasonKey,
            totalAccepted,
            options.subList(0, safe),
            omitted + cut);
    }

    public int getNonce() {
        return nonce;
    }

    public ItemKey getItem() {
        return item;
    }

    public String getIngredientKey() {
        return ingredientKey;
    }

    public Kind getKind() {
        return kind;
    }

    public String getReasonKey() {
        return reasonKey;
    }

    public int getTotalAccepted() {
        return totalAccepted;
    }

    public List<Option> getOptions() {
        return options;
    }

    public int getOmitted() {
        return omitted;
    }
}
