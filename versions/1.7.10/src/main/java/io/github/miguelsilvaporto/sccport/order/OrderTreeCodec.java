/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Compact binary, GZIP-compressed codec for OrderTreeData; answers are bounded to the packet cap.
 */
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

/** Codec of the server-side craft tree answer. Everything decoded is range-checked. */
public final class OrderTreeCodec {

    private static final int MAGIC = 0x53435454; // "SCTT"
    private static final int VERSION = 2;
    private static final int MAX_DECOMPRESSED = 2 * 1024 * 1024;

    private OrderTreeCodec() {}

    public static byte[] encode(OrderTreeData data, OrderWire.Resolver resolver) {
        if (data == null) {
            throw new IllegalArgumentException("tree");
        }
        if (resolver == null) {
            throw new IllegalArgumentException("resolver");
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeInt(data.getNonce());
            if (data.getTarget() == null) {
                throw new IOException("tree target is missing");
            }
            OrderWire.writeKey(out, data.getTarget(), resolver);
            out.writeInt(data.getAmount());
            out.writeByte(
                data.getKind()
                    .ordinal());
            OrderBinary.writeString(out, data.getReasonKey(), 128);
            OrderBinary.writeString(out, data.getNoteKey(), 128);
            out.writeBoolean(data.getRoot() != null);
            if (data.getRoot() != null) {
                int[] nodes = new int[] { 0 };
                writeNode(out, data.getRoot(), resolver, 0, nodes);
            }
            out.writeBoolean(data.isTruncated());
            out.flush();
            return TerminalItemCodec.compress(bytes.toByteArray());
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not encode craft tree", e);
        }
    }

    private static void writeNode(DataOutputStream out, OrderTreeData.Node node, OrderWire.Resolver resolver, int depth,
        int[] nodes) throws IOException {
        if (depth > 64 || ++nodes[0] > OrderLimits.MAX_TREE_NODES) {
            throw new IOException("craft tree too large or too deep");
        }
        if ((node.getItem() == null && node.getFluid() == null) || node.getAmount() <= 0L) {
            throw new IOException("empty tree node");
        }
        out.writeBoolean(node.isFluid());
        if (node.isFluid()) {
            OrderWire.writeFluid(out, node.getFluid(), resolver);
        } else {
            OrderWire.writeKey(out, node.getItem(), resolver);
        }
        OrderWire.writeVarLong(out, node.getAmount());
        int flags = node.getKind()
            .ordinal();
        flags |= node.isTool() ? 1 << 2 : 0;
        flags |= node.isRepeat() ? 1 << 3 : 0;
        flags |= node.isFixedRecipe() ? 1 << 4 : 0;
        flags |= node.isFixedIngredient() ? 1 << 5 : 0;
        flags |= node.isFixedAny() ? 1 << 6 : 0;
        out.writeByte(flags);
        OrderBinary.writeString(out, node.getMachineType(), 128);
        OrderBinary.writeId(out, node.getRecipeId());
        OrderBinary.writeId(out, node.getIngredientKey());
        OrderWire.writeVarLong(out, node.getRuns());
        OrderWire.writeVarInt(out, node.getRecipeCount());
        OrderWire.writeVarInt(out, node.getAcceptedCount());
        OrderWire.writeVarInt(out, node.getPart());
        OrderWire.writeVarInt(out, node.getParts());
        OrderWire.writeVarInt(out, node.getOmittedChildren());
        List<OrderTreeData.Node> children = node.getChildren();
        OrderWire.writeVarInt(out, children.size());
        for (OrderTreeData.Node child : children) {
            writeNode(out, child, resolver, depth + 1, nodes);
        }
    }

    public static OrderTreeData decode(byte[] data, OrderWire.Resolver resolver) {
        if (data == null || data.length > OrderLimits.MAX_TREE_BYTES) {
            throw new IllegalArgumentException("tree data is missing or too large");
        }
        if (resolver == null) {
            throw new IllegalArgumentException("resolver");
        }
        try {
            byte[] raw = TerminalItemCodec.decompress(data, MAX_DECOMPRESSED);
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw));
            if (in.readInt() != MAGIC || in.readInt() != VERSION) {
                throw new IOException("bad header");
            }
            int nonce = in.readInt();
            ItemKey target = OrderWire.readKey(in, resolver);
            int amount = in.readInt();
            if (AmountRange.invalid(amount)) {
                throw new IOException("amount out of range");
            }
            int kindOrdinal = in.readUnsignedByte();
            if (kindOrdinal < 0 || kindOrdinal >= OrderTreeData.Kind.values().length) {
                throw new IOException("bad kind");
            }
            String reason = OrderBinary.readString(in, 128);
            String note = OrderBinary.readString(in, 128);
            OrderTreeData.Node root = null;
            int[] nodes = new int[] { 0 };
            if (in.readBoolean()) {
                root = readNode(in, resolver, 0, nodes);
            }
            boolean truncated = in.readBoolean();
            if (in.available() != 0) {
                throw new IOException("trailing bytes");
            }
            return OrderTreeData.decoded(
                nonce,
                target,
                amount,
                OrderTreeData.Kind.values()[kindOrdinal],
                reason,
                note,
                root,
                nodes[0],
                truncated);
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid craft tree data", e);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid craft tree data", e);
        }
    }

    private static OrderTreeData.Node readNode(DataInputStream in, OrderWire.Resolver resolver, int depth, int[] nodes)
        throws IOException {
        if (depth > 64 || ++nodes[0] > OrderLimits.MAX_TREE_NODES) {
            throw new IOException("craft tree too large or too deep");
        }
        boolean fluid = in.readBoolean();
        ItemKey item = fluid ? null : OrderWire.readKey(in, resolver);
        io.github.miguelsilvaporto.sccport.craft.FluidKey fluidKey = fluid ? OrderWire.readFluid(in, resolver) : null;
        if (!fluid && item == null || fluid && fluidKey == null) {
            throw new IOException("empty tree node");
        }
        long amount = OrderBinary.readLong(in, 1L, Long.MAX_VALUE);
        int flags = in.readUnsignedByte();
        int kindOrdinal = flags & 0x3;
        if (kindOrdinal >= OrderTreeData.NodeKind.values().length) {
            throw new IOException("bad node kind");
        }
        String machineType = OrderBinary.readString(in, 128);
        String recipeId = OrderBinary.readId(in);
        String ingredientKey = OrderBinary.readId(in);
        long runs = OrderBinary.readLong(in, 0L, Long.MAX_VALUE);
        int recipeCount = OrderBinary.readCount(in, 0, 1_000_000);
        int acceptedCount = OrderBinary.readCount(in, 0, 100000);
        int part = OrderBinary.readCount(in, 0, 10000);
        int parts = OrderBinary.readCount(in, 0, 10000);
        if (parts > 0 && (part < 1 || part > parts)) {
            throw new IOException("bad part");
        }
        int omitted = OrderBinary.readCount(in, 0, OrderLimits.MAX_TREE_NODES);
        int childCount = OrderBinary.readCount(in, 0, OrderLimits.MAX_TREE_NODES);
        List<OrderTreeData.Node> children = new ArrayList<OrderTreeData.Node>(Math.min(childCount, 64));
        for (int i = 0; i < childCount; i++) {
            children.add(readNode(in, resolver, depth + 1, nodes));
        }
        return new OrderTreeData.Node(
            item,
            fluidKey,
            amount,
            OrderTreeData.NodeKind.values()[kindOrdinal],
            recipeId,
            machineType,
            runs,
            recipeCount,
            (flags & 1 << 2) != 0,
            (flags & 1 << 4) != 0,
            (flags & 1 << 5) != 0,
            (flags & 1 << 6) != 0,
            ingredientKey,
            acceptedCount,
            (flags & 1 << 3) != 0,
            part,
            parts,
            children,
            omitted);
    }

    /**
     * Encodes within {@code maxBytes}; if needed, deep/last nodes are cut and counted in
     * {@code omittedChildren}, marking the answer truncated.
     */
    public static byte[] encodeBounded(OrderTreeData data, OrderWire.Resolver resolver, int maxBytes) {
        if (data == null || resolver == null || maxBytes <= 0) {
            throw new IllegalArgumentException("tree");
        }
        byte[] encoded = encode(data, resolver);
        if (encoded.length <= maxBytes) {
            return encoded;
        }
        if (data.getRoot() == null) {
            return encoded;
        }
        int full = Math.max(1, data.getNodeCount());
        int limit = full;
        while (limit > 1) {
            limit = Math.max(1, limit * 3 / 4);
            byte[] trial = encode(data.withNodeLimit(limit), resolver);
            if (trial.length <= maxBytes) {
                return trial;
            }
        }
        throw new IllegalArgumentException("craft tree does not fit the packet limit");
    }

    private static final class AmountRange {

        static boolean invalid(int amount) {
            return amount < 0 || amount > OrderLimits.MAX_AMOUNT;
        }
    }
}
