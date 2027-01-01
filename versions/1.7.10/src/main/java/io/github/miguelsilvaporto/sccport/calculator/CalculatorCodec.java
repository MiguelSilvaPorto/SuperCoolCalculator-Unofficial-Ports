/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Compact binary, GZIP-compressed codec for calculator answers, modelled on the order tree and
 * plan codecs (OrderTreeCodec, OrderPlanCodec). Everything decoded is range-checked and bounded.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.order.OrderTreeData;
import io.github.miguelsilvaporto.sccport.order.OrderWire;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** Binary, compressed codec of {@link CalculatorAnswerData}. */
public final class CalculatorCodec {

    private static final int MAGIC = 0x53434341; // "SCCA"
    private static final int VERSION = 2;
    private static final int MAX_DECOMPRESSED = 4 * 1024 * 1024;
    private static final int MAX_LIST_ENTRIES = 1_000_000;

    private CalculatorCodec() {}

    public static byte[] encode(CalculatorAnswerData data, OrderWire.Resolver resolver) {
        if (data == null) {
            throw new IllegalArgumentException("answer");
        }
        if (resolver == null) {
            throw new IllegalArgumentException("resolver");
        }
        if (data.getTarget() == null) {
            throw new IllegalArgumentException("answer target is missing");
        }
        if (!CalculatorLimits.validAmount(data.getAmount())) {
            throw new IllegalArgumentException("answer amount out of range");
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeInt(data.getNonce());
            OrderWire.writeKey(out, data.getTarget(), resolver);
            OrderWire.writeVarLong(out, data.getAmount());
            out.writeByte(
                data.getKind()
                    .ordinal());
            writeString(out, data.getReasonKey());
            OrderWire.writeVarInt(out, data.getOmittedBase());
            OrderWire.writeVarInt(out, data.getOmittedFluids());
            OrderWire.writeVarInt(out, data.getOmittedLeftovers());
            OrderWire.writeVarInt(out, data.getOmittedSteps());
            OrderWire.writeVarInt(out, data.getOmittedTree());
            writeEntries(out, data.getBaseResources(), resolver);
            writeFluids(out, data.getBaseFluids(), resolver);
            writeEntries(out, data.getLeftovers(), resolver);
            writeSteps(out, data.getSteps(), resolver);
            out.writeBoolean(data.getRoot() != null);
            if (data.getRoot() != null) {
                int[] nodes = new int[] { 0 };
                writeNode(out, data.getRoot(), resolver, 0, nodes);
            }
            out.writeBoolean(data.isTruncated());
            out.flush();
            return wrapCompressed(TerminalItemCodec.compress(bytes.toByteArray()));
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not encode calculator answer", e);
        }
    }

    /** Prefixes the compressed blob with its length so trailing bytes are rejected on decode. */
    private static byte[] wrapCompressed(byte[] compressed) {
        byte[] wrapped = new byte[4 + compressed.length];
        int length = compressed.length;
        wrapped[0] = (byte) (length >>> 24);
        wrapped[1] = (byte) (length >>> 16);
        wrapped[2] = (byte) (length >>> 8);
        wrapped[3] = (byte) length;
        System.arraycopy(compressed, 0, wrapped, 4, compressed.length);
        return wrapped;
    }

    private static void writeEntries(DataOutputStream out, List<CalculatorAnswerData.Entry> list,
        OrderWire.Resolver resolver) throws IOException {
        OrderWire.writeVarInt(out, list.size());
        for (CalculatorAnswerData.Entry entry : list) {
            if (entry == null || entry.getItem() == null || entry.getAmount() <= 0L) {
                throw new IOException("invalid calculator entry");
            }
            OrderWire.writeKey(out, entry.getItem(), resolver);
            OrderWire.writeVarLong(out, entry.getAmount());
        }
    }

    private static void writeFluids(DataOutputStream out, List<CalculatorAnswerData.FluidEntry> list,
        OrderWire.Resolver resolver) throws IOException {
        OrderWire.writeVarInt(out, list.size());
        for (CalculatorAnswerData.FluidEntry entry : list) {
            if (entry == null || entry.getFluid() == null || entry.getAmount() <= 0L) {
                throw new IOException("invalid calculator fluid entry");
            }
            OrderWire.writeFluid(out, entry.getFluid(), resolver);
            OrderWire.writeVarLong(out, entry.getAmount());
        }
    }

    private static void writeSteps(DataOutputStream out, List<CalculatorAnswerData.Step> list,
        OrderWire.Resolver resolver) throws IOException {
        OrderWire.writeVarInt(out, list.size());
        for (CalculatorAnswerData.Step step : list) {
            if (step == null || step.getItem() == null) {
                throw new IOException("invalid calculator step");
            }
            OrderWire.writeKey(out, step.getItem(), resolver);
            OrderWire.writeVarLong(out, step.getProduced());
            OrderWire.writeVarLong(out, step.getNeeded());
            OrderWire.writeVarLong(out, step.getCrafts());
            writeId(out, step.getRecipeId());
            writeString(out, step.getMachineType());
            OrderWire.writeVarInt(out, step.getDepth());
        }
    }

    private static void writeNode(DataOutputStream out, OrderTreeData.Node node, OrderWire.Resolver resolver, int depth,
        int[] nodes) throws IOException {
        if (depth > CalculatorLimits.MAX_TREE_DEPTH || ++nodes[0] > CalculatorLimits.MAX_TREE_NODES) {
            throw new IOException("calculator tree too large or too deep");
        }
        if (node.getItem() == null && node.getFluid() == null || node.getAmount() <= 0L) {
            throw new IOException("empty calculator tree node");
        }
        out.writeBoolean(node.getFluid() != null);
        if (node.getFluid() != null) {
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
        writeString(out, node.getMachineType());
        writeId(out, node.getRecipeId());
        writeId(out, node.getIngredientKey());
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

    public static CalculatorAnswerData decode(byte[] data, OrderWire.Resolver resolver) {
        if (data == null || data.length < 5 || data.length > CalculatorLimits.MAX_ANSWER_BYTES) {
            throw new IllegalArgumentException("calculator answer is missing or too large");
        }
        if (resolver == null) {
            throw new IllegalArgumentException("resolver");
        }
        int compressedLength = ((data[0] & 0xFF) << 24) | ((data[1] & 0xFF) << 16)
            | ((data[2] & 0xFF) << 8)
            | (data[3] & 0xFF);
        if (compressedLength <= 0 || compressedLength != data.length - 4) {
            throw new IllegalArgumentException("calculator answer length does not match");
        }
        try {
            byte[] compressed = new byte[compressedLength];
            System.arraycopy(data, 4, compressed, 0, compressedLength);
            byte[] raw = TerminalItemCodec.decompress(compressed, MAX_DECOMPRESSED);
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw));
            if (in.readInt() != MAGIC || in.readInt() != VERSION) {
                throw new IOException("bad calculator answer header");
            }
            int nonce = in.readInt();
            ItemKey target = OrderWire.readKey(in, resolver);
            if (target == null) {
                throw new IOException("missing target");
            }
            long amount = OrderWire.readVarLong(in);
            if (!CalculatorLimits.validAmount(amount)) {
                throw new IOException("amount out of range");
            }
            int kindOrdinal = in.readUnsignedByte();
            if (kindOrdinal < 0 || kindOrdinal >= CalculatorAnswerData.Kind.values().length) {
                throw new IOException("bad answer kind");
            }
            String reasonKey = readString(in);
            int omittedBase = OrderWire.readVarInt(in);
            int omittedFluids = OrderWire.readVarInt(in);
            int omittedLeftovers = OrderWire.readVarInt(in);
            int omittedSteps = OrderWire.readVarInt(in);
            int omittedTree = OrderWire.readVarInt(in);
            if (omittedBase < 0 || omittedBase > MAX_LIST_ENTRIES
                || omittedFluids < 0
                || omittedFluids > MAX_LIST_ENTRIES
                || omittedLeftovers < 0
                || omittedLeftovers > MAX_LIST_ENTRIES
                || omittedSteps < 0
                || omittedSteps > MAX_LIST_ENTRIES
                || omittedTree < 0
                || omittedTree > MAX_LIST_ENTRIES) {
                throw new IOException("omitted count out of range");
            }
            List<CalculatorAnswerData.Entry> base = readEntries(in, resolver);
            List<CalculatorAnswerData.FluidEntry> fluids = readFluids(in, resolver);
            List<CalculatorAnswerData.Entry> leftovers = readEntries(in, resolver);
            List<CalculatorAnswerData.Step> steps = readSteps(in, resolver);
            OrderTreeData.Node root = null;
            int[] nodes = new int[] { 0 };
            if (in.readBoolean()) {
                root = readNode(in, resolver, 0, nodes);
            }
            boolean truncated = in.readBoolean();
            if (in.available() != 0) {
                throw new IOException("trailing calculator answer bytes");
            }
            return CalculatorAnswerData.decoded(
                nonce,
                target,
                amount,
                CalculatorAnswerData.Kind.values()[kindOrdinal],
                reasonKey,
                base,
                fluids,
                leftovers,
                steps,
                root,
                truncated,
                omittedBase,
                omittedFluids,
                omittedLeftovers,
                omittedSteps,
                omittedTree);
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid calculator answer data", e);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid calculator answer data", e);
        }
    }

    private static List<CalculatorAnswerData.Entry> readEntries(DataInputStream in, OrderWire.Resolver resolver)
        throws IOException {
        int count = readCount(in, CalculatorLimits.MAX_BASE_ENTRIES);
        List<CalculatorAnswerData.Entry> list = new ArrayList<CalculatorAnswerData.Entry>(Math.min(count, 64));
        for (int i = 0; i < count; i++) {
            ItemKey key = OrderWire.readKey(in, resolver);
            long amount = readLong(in, 1L, Long.MAX_VALUE);
            if (key == null) {
                throw new IOException("missing entry item");
            }
            list.add(new CalculatorAnswerData.Entry(key, amount));
        }
        return list;
    }

    private static List<CalculatorAnswerData.FluidEntry> readFluids(DataInputStream in, OrderWire.Resolver resolver)
        throws IOException {
        int count = readCount(in, CalculatorLimits.MAX_FLUID_ENTRIES);
        List<CalculatorAnswerData.FluidEntry> list = new ArrayList<CalculatorAnswerData.FluidEntry>(
            Math.min(count, 32));
        for (int i = 0; i < count; i++) {
            FluidKey fluid = OrderWire.readFluid(in, resolver);
            long amount = readLong(in, 1L, Long.MAX_VALUE);
            if (fluid == null) {
                throw new IOException("missing fluid");
            }
            list.add(new CalculatorAnswerData.FluidEntry(fluid, amount));
        }
        return list;
    }

    private static List<CalculatorAnswerData.Step> readSteps(DataInputStream in, OrderWire.Resolver resolver)
        throws IOException {
        int count = readCount(in, CalculatorLimits.MAX_STEPS);
        List<CalculatorAnswerData.Step> list = new ArrayList<CalculatorAnswerData.Step>(Math.min(count, 64));
        for (int i = 0; i < count; i++) {
            ItemKey item = OrderWire.readKey(in, resolver);
            long produced = readLong(in, 0L, Long.MAX_VALUE);
            long needed = readLong(in, 0L, Long.MAX_VALUE);
            long crafts = readLong(in, 0L, Long.MAX_VALUE);
            String recipeId = readId(in);
            String machineType = readString(in);
            int depth = readCount(in, 0, CalculatorLimits.MAX_TREE_DEPTH);
            if (item == null) {
                throw new IOException("missing step item");
            }
            list.add(new CalculatorAnswerData.Step(item, produced, needed, crafts, recipeId, machineType, depth));
        }
        return list;
    }

    private static OrderTreeData.Node readNode(DataInputStream in, OrderWire.Resolver resolver, int depth, int[] nodes)
        throws IOException {
        if (depth > CalculatorLimits.MAX_TREE_DEPTH || ++nodes[0] > CalculatorLimits.MAX_TREE_NODES) {
            throw new IOException("calculator tree too large or too deep");
        }
        boolean fluidNode = in.readBoolean();
        ItemKey item = fluidNode ? null : OrderWire.readKey(in, resolver);
        FluidKey fluid = fluidNode ? OrderWire.readFluid(in, resolver) : null;
        long amount = readLong(in, 1L, Long.MAX_VALUE);
        int flags = in.readUnsignedByte();
        if ((flags & 0x80) != 0) {
            throw new IOException("bad node flags");
        }
        int kindOrdinal = flags & 0x3;
        if (kindOrdinal >= OrderTreeData.NodeKind.values().length) {
            throw new IOException("bad node kind");
        }
        String machineType = readString(in);
        String recipeId = readId(in);
        String ingredientKey = readId(in);
        long runs = readLong(in, 0L, Long.MAX_VALUE);
        int recipeCount = readCount(in, 0, 1_000_000);
        int acceptedCount = readCount(in, 0, 100_000);
        int part = readCount(in, 0, 10_000);
        int parts = readCount(in, 0, 10_000);
        if (parts > 0 && (part < 1 || part > parts)) {
            throw new IOException("bad part");
        }
        int omitted = readCount(in, 0, CalculatorLimits.MAX_TREE_NODES);
        int childCount = readCount(in, 0, CalculatorLimits.MAX_TREE_NODES);
        List<OrderTreeData.Node> children = new ArrayList<OrderTreeData.Node>(Math.min(childCount, 32));
        for (int i = 0; i < childCount; i++) {
            children.add(readNode(in, resolver, depth + 1, nodes));
        }
        if (item == null && fluid == null) {
            throw new IOException("missing node item");
        }
        return new OrderTreeData.Node(
            item,
            fluid,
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
     * Encodes within {@code maxBytes}; cuts the largest list and then tree nodes until the
     * compressed answer fits. Omitted counts are kept in the answer.
     */
    public static byte[] encodeBounded(CalculatorAnswerData data, OrderWire.Resolver resolver, int maxBytes) {
        if (data == null || resolver == null || maxBytes <= 0) {
            throw new IllegalArgumentException("answer");
        }
        byte[] encoded = encode(data, resolver);
        if (encoded.length <= maxBytes) {
            return encoded;
        }
        int[] limits = new int[] { data.getBaseResources()
            .size(),
            data.getBaseFluids()
                .size(),
            data.getLeftovers()
                .size(),
            data.getSteps()
                .size(),
            data.getNodeCount() };
        while (true) {
            int largest = -1;
            for (int i = 0; i < limits.length; i++) {
                if (limits[i] > 0 && (largest < 0 || limits[i] > limits[largest])) {
                    largest = i;
                }
            }
            if (largest < 0) {
                throw new IllegalArgumentException("Calculator answer header exceeds " + maxBytes + " bytes");
            }
            int cut = Math.max(1, limits[largest] / 4);
            limits[largest] = Math.max(0, limits[largest] - cut);
            CalculatorAnswerData trial = data.withLimits(limits[0], limits[1], limits[2], limits[3], limits[4]);
            encoded = encode(trial, resolver);
            if (encoded.length <= maxBytes) {
                return encoded;
            }
        }
    }

    private static void writeString(DataOutputStream out, String value) throws IOException {
        if (value == null || value.isEmpty()) {
            out.writeBoolean(false);
            return;
        }
        if (value.length() > CalculatorLimits.MAX_TEXT_CHARS) {
            throw new IOException("text is too long");
        }
        out.writeBoolean(true);
        out.writeUTF(value);
    }

    private static String readString(DataInputStream in) throws IOException {
        if (!in.readBoolean()) {
            return null;
        }
        String value = in.readUTF();
        if (value.isEmpty() || value.length() > CalculatorLimits.MAX_TEXT_CHARS) {
            throw new IOException("text is empty or too long");
        }
        return value;
    }

    private static void writeId(DataOutputStream out, String id) throws IOException {
        if (id == null || id.isEmpty()) {
            out.writeByte(0);
            return;
        }
        if (id.length() > CalculatorLimits.MAX_ID_CHARS) {
            throw new IOException("id is too long");
        }
        if (id.length() == 64) {
            byte[] raw = parseHex64(id);
            if (raw != null) {
                out.writeByte(2);
                out.write(raw);
                return;
            }
        }
        out.writeByte(1);
        out.writeUTF(id);
    }

    private static String readId(DataInputStream in) throws IOException {
        int kind = in.readUnsignedByte();
        if (kind == 0) {
            return null;
        }
        if (kind == 2) {
            byte[] raw = new byte[32];
            in.readFully(raw);
            return hex(raw);
        }
        if (kind == 1) {
            String id = in.readUTF();
            if (id.length() > CalculatorLimits.MAX_ID_CHARS) {
                throw new IOException("id is too long");
            }
            return id;
        }
        throw new IOException("bad id marker");
    }

    private static byte[] parseHex64(String text) {
        byte[] result = new byte[32];
        for (int i = 0; i < 32; i++) {
            int high = Character.digit(text.charAt(i * 2), 16);
            int low = Character.digit(text.charAt(i * 2 + 1), 16);
            if (high < 0 || low < 0) {
                return null;
            }
            result[i] = (byte) ((high << 4) | low);
        }
        return result;
    }

    private static String hex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            builder.append(Character.forDigit((value >> 4) & 0xF, 16));
            builder.append(Character.forDigit(value & 0xF, 16));
        }
        return builder.toString();
    }

    private static int readCount(DataInputStream in, int max) throws IOException {
        return readCount(in, 0, max);
    }

    private static int readCount(DataInputStream in, int min, int max) throws IOException {
        int value = OrderWire.readVarInt(in);
        if (value < min || value > max) {
            throw new IOException("count out of range: " + value);
        }
        return value;
    }

    private static long readLong(DataInputStream in, long min, long max) throws IOException {
        long value = OrderWire.readVarLong(in);
        if (value < min || value > max) {
            throw new IOException("number out of range: " + value);
        }
        return value;
    }
}
