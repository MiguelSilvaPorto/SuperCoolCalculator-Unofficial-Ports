package io.github.miguelsilvaporto.sccport.order;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** Binary, GZIP-compressed codec for {@link OrderRecipeData}, bounded to the packet cap. */
public final class OrderRecipeCodec {

    private static final int MAGIC = 0x53435250; // "SCRP"
    private static final int VERSION = 1;
    private static final int MAX_DECOMPRESSED = 2 * 1024 * 1024;

    private OrderRecipeCodec() {}

    public static byte[] encode(OrderRecipeData data, OrderWire.Resolver resolver) {
        if (data == null || resolver == null) {
            throw new IllegalArgumentException("recipe page");
        }
        if (data.getItem() == null) {
            throw new IllegalArgumentException("recipe page item is missing");
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeInt(data.getNonce());
            OrderWire.writeKey(out, data.getItem(), resolver);
            OrderWire.writeVarInt(out, data.getPage());
            OrderWire.writeVarInt(out, data.getPageSize());
            OrderWire.writeVarInt(out, data.getTotalCount());
            out.writeByte(
                data.getKind()
                    .ordinal());
            OrderBinary.writeString(out, data.getReasonKey(), 128);
            List<OrderRecipeData.Card> cards = data.getCards();
            if (cards.size() > data.getPageSize()) {
                throw new IOException("too many cards for the page");
            }
            OrderWire.writeVarInt(out, cards.size());
            for (OrderRecipeData.Card card : cards) {
                if (card.getRecipeId() == null || card.getRecipeId()
                    .isEmpty()) {
                    throw new IOException("card recipe id is missing");
                }
                OrderBinary.writeId(out, card.getRecipeId());
                OrderWire.writeVarInt(out, card.getOutputCount());
                OrderBinary.writeString(out, card.getMachineType(), 128);
                out.writeBoolean(card.isFixed());
                List<OrderRecipeData.Slot> slots = card.getSlots();
                if (slots.size() > OrderLimits.MAX_RECIPE_INGREDIENTS) {
                    throw new IOException("too many ingredients");
                }
                OrderWire.writeVarInt(out, slots.size());
                for (OrderRecipeData.Slot slot : slots) {
                    OrderBinary.writeId(out, slot.getIngredientKey());
                    out.writeBoolean(slot.isTool());
                    List<OrderIngredientData.Option> options = slot.getOptions();
                    if (options.isEmpty() || options.size() > OrderLimits.MAX_ACCEPTED_ITEMS) {
                        throw new IOException("bad accepted option count");
                    }
                    OrderWire.writeVarInt(out, options.size());
                    for (OrderIngredientData.Option option : options) {
                        OrderWire.writeKey(out, option.getItem(), resolver);
                        OrderWire.writeVarLong(out, option.getHave());
                    }
                    OrderWire.writeVarInt(out, slot.getOmitted());
                }
            }
            out.flush();
            return TerminalItemCodec.compress(bytes.toByteArray());
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not encode recipe page", e);
        }
    }

    public static OrderRecipeData decode(byte[] data, OrderWire.Resolver resolver) {
        if (data == null || data.length > OrderLimits.MAX_RECIPES_BYTES || resolver == null) {
            throw new IllegalArgumentException("recipe page data");
        }
        try {
            byte[] raw = TerminalItemCodec.decompress(data, MAX_DECOMPRESSED);
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw));
            if (in.readInt() != MAGIC || in.readInt() != VERSION) {
                throw new IOException("bad header");
            }
            int nonce = in.readInt();
            ItemKey item = OrderWire.readKey(in, resolver);
            int page = OrderBinary.readCount(in, 0, 1_000_000);
            int pageSize = OrderBinary.readCount(in, 1, OrderLimits.MAX_RECIPE_PAGE);
            int totalCount = OrderBinary.readCount(in, 0, 1_000_000);
            int kindOrdinal = in.readUnsignedByte();
            if (kindOrdinal < 0 || kindOrdinal >= OrderRecipeData.Kind.values().length) {
                throw new IOException("bad kind");
            }
            String reason = OrderBinary.readString(in, 128);
            int cardCount = OrderBinary.readCount(in, 0, pageSize);
            OrderRecipeData.Kind kind = OrderRecipeData.Kind.values()[kindOrdinal];
            if (kind != OrderRecipeData.Kind.PAGE && cardCount != 0) {
                throw new IOException("unexpected cards on a non-page answer");
            }
            List<OrderRecipeData.Card> cards = new ArrayList<OrderRecipeData.Card>(cardCount);
            for (int i = 0; i < cardCount; i++) {
                String recipeId = OrderBinary.readId(in);
                if (recipeId == null || recipeId.isEmpty()) {
                    throw new IOException("missing card id");
                }
                int outputCount = OrderBinary.readCount(in, 1, 100000);
                String machineType = OrderBinary.readString(in, 128);
                boolean fixed = in.readBoolean();
                int slotCount = OrderBinary.readCount(in, 0, OrderLimits.MAX_RECIPE_INGREDIENTS);
                List<OrderRecipeData.Slot> slots = new ArrayList<OrderRecipeData.Slot>(slotCount);
                for (int j = 0; j < slotCount; j++) {
                    String ingredientKey = OrderBinary.readId(in);
                    if (ingredientKey == null || ingredientKey.isEmpty()) {
                        throw new IOException("missing ingredient key");
                    }
                    boolean tool = in.readBoolean();
                    int optionCount = OrderBinary.readCount(in, 1, OrderLimits.MAX_ACCEPTED_ITEMS);
                    List<OrderIngredientData.Option> options = new ArrayList<OrderIngredientData.Option>(optionCount);
                    for (int k = 0; k < optionCount; k++) {
                        ItemKey optionItem = OrderWire.readKey(in, resolver);
                        long have = OrderBinary.readLong(in, 0L, Long.MAX_VALUE);
                        options.add(new OrderIngredientData.Option(optionItem, have));
                    }
                    int omitted = OrderBinary.readCount(in, 0, 1_000_000);
                    slots.add(new OrderRecipeData.Slot(ingredientKey, tool, options, omitted));
                }
                cards.add(new OrderRecipeData.Card(recipeId, outputCount, machineType, fixed, slots));
            }
            if (in.available() != 0) {
                throw new IOException("trailing bytes");
            }
            OrderRecipeData result = OrderRecipeData
                .decoded(nonce, item, page, pageSize, totalCount, kind, reason, cards);
            if (kind == OrderRecipeData.Kind.PAGE && totalCount > 0 && page >= result.getTotalPages()) {
                throw new IOException("page out of range");
            }
            return result;
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid recipe page", e);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid recipe page", e);
        }
    }

    public static byte[] encodeBounded(OrderRecipeData data, OrderWire.Resolver resolver, int maxBytes) {
        if (data == null || resolver == null || maxBytes <= 0) {
            throw new IllegalArgumentException("recipe page");
        }
        int limit = OrderLimits.MAX_ACCEPTED_ITEMS;
        while (true) {
            byte[] encoded = encode(data.withAcceptedLimit(limit), resolver);
            if (encoded.length <= maxBytes) {
                return encoded;
            }
            if (limit <= 1) {
                OrderRecipeData fallback = OrderRecipeData.failed(
                    data.getNonce(),
                    data.getItem(),
                    data.getPage(),
                    data.getPageSize(),
                    OrderKeys.REASON_FAILED);
                byte[] failed = encode(fallback, resolver);
                if (failed.length <= maxBytes) {
                    return failed;
                }
                throw new IllegalArgumentException("recipe page does not fit the packet limit");
            }
            limit = Math.max(1, limit / 2);
        }
    }
}
