/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Bounded plan payload shape adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file network/CraftPlanPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** Binary, GZIP-compressed codec for {@link OrderPlanData}; answers never exceed the packet cap. */
public final class OrderPlanCodec {

    private static final int MAGIC = 0x53434F50;
    private static final int VERSION = 6;
    private static final int MAX_DECOMPRESSED_BYTES = 8 * 1024 * 1024;
    private static final int MAX_LIST_ENTRIES = 1000000;
    private static final int MAX_TEXT_CHARS = 512;

    public static final class Encoded {

        private final byte[] data;
        private final OrderPlanData plan;

        private Encoded(byte[] data, OrderPlanData plan) {
            this.data = data;
            this.plan = plan;
        }

        public byte[] getData() {
            return data;
        }

        public OrderPlanData getPlan() {
            return plan;
        }
    }

    private OrderPlanCodec() {}

    public static byte[] encode(OrderPlanData data, OrderWire.Resolver resolver) {
        if (data == null) {
            throw new IllegalArgumentException("plan");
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
            out.writeBoolean(data.getTarget() != null);
            if (data.getTarget() != null) {
                OrderWire.writeKey(out, data.getTarget(), resolver);
            }
            out.writeInt(data.getAmount());
            OrderWire.writeVarInt(out, data.getMaxAmount());
            out.writeByte(
                data.getKind()
                    .ordinal());
            out.writeBoolean(data.isPossible());
            out.writeBoolean(data.isPinned());
            out.writeBoolean(data.isEnchantedAllowed());
            writeText(out, data.getReasonKey(), "reason");
            for (int i = 0; i < OrderPlanData.LIST_COUNT; i++) {
                OrderWire.writeVarInt(out, data.getOmitted(i));
            }
            writeMaterials(out, data.getMaterials(), resolver);
            writeTaken(out, data.getTaken(), resolver);
            writeItemAmounts(out, data.getMissingItems(), resolver);
            writeFluidAmounts(out, data.getMissingFluids(), resolver);
            writeSteps(out, data.getSteps(), resolver);
            writeTools(out, data.getTools(), resolver);
            writeFluidAmounts(out, data.getFluidsUsed(), resolver);
            out.flush();
            return TerminalItemCodec.compress(bytes.toByteArray());
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not encode order plan", e);
        }
    }

    private static void writeMaterials(DataOutputStream out, List<OrderPlanData.Material> list,
        OrderWire.Resolver resolver) throws IOException {
        OrderWire.writeVarInt(out, list.size());
        for (OrderPlanData.Material entry : list) {
            OrderWire.writeKey(out, entry.getItem(), resolver);
            OrderWire.writeVarLong(out, entry.getStored());
            OrderWire.writeVarLong(out, entry.getCrafted());
            OrderWire.writeVarLong(out, entry.getMissing());
        }
    }

    private static void writeTaken(DataOutputStream out, List<OrderPlanData.Taken> list, OrderWire.Resolver resolver)
        throws IOException {
        OrderWire.writeVarInt(out, list.size());
        for (OrderPlanData.Taken entry : list) {
            OrderWire.writeKey(out, entry.getItem(), resolver);
            OrderWire.writeVarLong(out, entry.getAmount());
            OrderWire.writeVarLong(out, entry.getInStock());
        }
    }

    private static void writeItemAmounts(DataOutputStream out, List<OrderPlanData.ItemAmount> list,
        OrderWire.Resolver resolver) throws IOException {
        OrderWire.writeVarInt(out, list.size());
        for (OrderPlanData.ItemAmount entry : list) {
            OrderWire.writeKey(out, entry.getItem(), resolver);
            OrderWire.writeVarLong(out, entry.getAmount());
            writeText(
                out,
                entry.getWhy()
                    .length() > MAX_TEXT_CHARS ? "" : entry.getWhy(),
                "why");
        }
    }

    private static void writeFluidAmounts(DataOutputStream out, List<OrderPlanData.FluidAmount> list,
        OrderWire.Resolver resolver) throws IOException {
        OrderWire.writeVarInt(out, list.size());
        for (OrderPlanData.FluidAmount entry : list) {
            OrderWire.writeFluid(out, entry.getFluid(), resolver);
            OrderWire.writeVarLong(out, entry.getAmount());
        }
    }

    private static void writeSteps(DataOutputStream out, List<OrderPlanData.Step> list, OrderWire.Resolver resolver)
        throws IOException {
        OrderWire.writeVarInt(out, list.size());
        for (OrderPlanData.Step step : list) {
            out.writeBoolean(step.isFluid());
            if (step.isFluid()) {
                OrderWire.writeFluid(out, step.getOutputFluid(), resolver);
                OrderWire.writeVarLong(out, step.getFluidAmount());
            } else {
                OrderWire.writeKey(out, step.getOutput(), resolver);
                OrderWire.writeVarInt(out, step.getOutputCount());
            }
            OrderWire.writeVarLong(out, step.getTimes());
        }
    }

    private static void writeTools(DataOutputStream out, List<OrderPlanData.Tool> list, OrderWire.Resolver resolver)
        throws IOException {
        OrderWire.writeVarInt(out, list.size());
        for (OrderPlanData.Tool tool : list) {
            OrderWire.writeKey(out, tool.getTemplate(), resolver);
            writeText(out, tool.getMaterial(), "tool material");
            OrderWire.writeVarLong(out, tool.getUsesNeeded());
            OrderWire.writeVarLong(out, tool.getToolsTaken());
            OrderWire.writeVarLong(out, tool.getToolsCrafted());
            OrderWire.writeVarLong(out, tool.getToolsBroken());
            OrderWire.writeVarLong(out, tool.getToolsReturned());
            writeItemAmounts(out, tool.getCost(), resolver);
        }
    }

    private static void writeText(DataOutputStream out, String text, String name) throws IOException {
        if (text == null) {
            out.writeBoolean(false);
            return;
        }
        if (text.length() > MAX_TEXT_CHARS) {
            throw new IOException(name + " is too long");
        }
        out.writeBoolean(true);
        out.writeUTF(text);
    }

    public static OrderPlanData decode(byte[] data, OrderWire.Resolver resolver) {
        if (data == null || data.length > OrderLimits.MAX_PLAN_BYTES) {
            throw new IllegalArgumentException("plan data is missing or too large");
        }
        if (resolver == null) {
            throw new IllegalArgumentException("resolver");
        }
        try {
            byte[] raw = TerminalItemCodec.decompress(data, MAX_DECOMPRESSED_BYTES);
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw));
            if (in.readInt() != MAGIC) {
                throw new IOException("bad magic");
            }
            if (in.readInt() != VERSION) {
                throw new IOException("unsupported version");
            }
            int nonce = in.readInt();
            ItemKey target = in.readBoolean() ? OrderWire.readKey(in, resolver) : null;
            int amount = in.readInt();
            if (amount < 0 || amount > OrderLimits.MAX_AMOUNT) {
                throw new IOException("amount out of range");
            }
            int maxAmount = OrderWire.readVarInt(in);
            if (maxAmount < 0 || maxAmount > OrderLimits.MAX_AMOUNT) {
                throw new IOException("max amount out of range");
            }
            byte kindOrdinal = in.readByte();
            if (kindOrdinal < 0 || kindOrdinal >= OrderPlanData.Kind.values().length) {
                throw new IOException("bad kind");
            }
            OrderPlanData.Kind kind = OrderPlanData.Kind.values()[kindOrdinal];
            boolean possible = in.readBoolean();
            boolean pinned = in.readBoolean();
            boolean enchanted = in.readBoolean();
            String reason = readText(in);
            int[] omitted = new int[OrderPlanData.LIST_COUNT];
            for (int i = 0; i < OrderPlanData.LIST_COUNT; i++) {
                omitted[i] = OrderWire.readVarInt(in);
                if (omitted[i] < 0) {
                    throw new IOException("negative omitted count");
                }
            }
            List<OrderPlanData.Material> materials = readMaterials(in, resolver);
            List<OrderPlanData.Taken> taken = readTaken(in, resolver);
            List<OrderPlanData.ItemAmount> missingItems = readItemAmounts(in, resolver);
            List<OrderPlanData.FluidAmount> missingFluids = readFluidAmounts(in, resolver);
            List<OrderPlanData.Step> steps = readSteps(in, resolver);
            List<OrderPlanData.Tool> tools = readTools(in, resolver);
            List<OrderPlanData.FluidAmount> fluidsUsed = readFluidAmounts(in, resolver);
            if (in.read() != -1) {
                throw new IOException("trailing bytes");
            }
            return new OrderPlanDataFactory()
                .create(
                    nonce,
                    target,
                    amount,
                    kind,
                    possible,
                    pinned,
                    reason,
                    materials,
                    taken,
                    missingItems,
                    missingFluids,
                    steps,
                    tools,
                    fluidsUsed,
                    maxAmount,
                    omitted)
                .withEnchanted(enchanted);
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid order plan data", e);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid order plan data", e);
        }
    }

    private static List<OrderPlanData.Material> readMaterials(DataInputStream in, OrderWire.Resolver resolver)
        throws IOException {
        int count = readCount(in);
        List<OrderPlanData.Material> list = new ArrayList<OrderPlanData.Material>(Math.min(count, 1024));
        for (int i = 0; i < count; i++) {
            list.add(
                new OrderPlanData.Material(
                    OrderWire.readKey(in, resolver),
                    readNonNegative(in),
                    readNonNegative(in),
                    readNonNegative(in)));
        }
        return list;
    }

    private static List<OrderPlanData.Taken> readTaken(DataInputStream in, OrderWire.Resolver resolver)
        throws IOException {
        int count = readCount(in);
        List<OrderPlanData.Taken> list = new ArrayList<OrderPlanData.Taken>(Math.min(count, 1024));
        for (int i = 0; i < count; i++) {
            list.add(
                new OrderPlanData.Taken(OrderWire.readKey(in, resolver), readNonNegative(in), readNonNegative(in)));
        }
        return list;
    }

    private static List<OrderPlanData.ItemAmount> readItemAmounts(DataInputStream in, OrderWire.Resolver resolver)
        throws IOException {
        int count = readCount(in);
        List<OrderPlanData.ItemAmount> list = new ArrayList<OrderPlanData.ItemAmount>(Math.min(count, 1024));
        for (int i = 0; i < count; i++) {
            list.add(new OrderPlanData.ItemAmount(OrderWire.readKey(in, resolver), readNonNegative(in), readText(in)));
        }
        return list;
    }

    private static List<OrderPlanData.FluidAmount> readFluidAmounts(DataInputStream in, OrderWire.Resolver resolver)
        throws IOException {
        int count = readCount(in);
        List<OrderPlanData.FluidAmount> list = new ArrayList<OrderPlanData.FluidAmount>(Math.min(count, 1024));
        for (int i = 0; i < count; i++) {
            FluidKey fluid = OrderWire.readFluid(in, resolver);
            if (fluid == null) {
                throw new IOException("missing fluid");
            }
            list.add(new OrderPlanData.FluidAmount(fluid, readNonNegative(in)));
        }
        return list;
    }

    private static List<OrderPlanData.Step> readSteps(DataInputStream in, OrderWire.Resolver resolver)
        throws IOException {
        int count = readCount(in);
        List<OrderPlanData.Step> list = new ArrayList<OrderPlanData.Step>(Math.min(count, 1024));
        for (int i = 0; i < count; i++) {
            boolean fluid = in.readBoolean();
            if (fluid) {
                FluidKey outputFluid = OrderWire.readFluid(in, resolver);
                long amount = OrderWire.readVarLong(in);
                long times = readNonNegative(in);
                if (outputFluid == null || amount <= 0L || times <= 0L) {
                    throw new IOException("fluid step out of range");
                }
                list.add(new OrderPlanData.Step(outputFluid, amount, times));
            } else {
                ItemKey output = OrderWire.readKey(in, resolver);
                int outputCount = OrderWire.readVarInt(in);
                long times = readNonNegative(in);
                if (output == null || outputCount <= 0 || times <= 0L) {
                    throw new IOException("output count out of range");
                }
                list.add(new OrderPlanData.Step(output, outputCount, times));
            }
        }
        return list;
    }

    private static List<OrderPlanData.Tool> readTools(DataInputStream in, OrderWire.Resolver resolver)
        throws IOException {
        int count = readCount(in);
        List<OrderPlanData.Tool> list = new ArrayList<OrderPlanData.Tool>(Math.min(count, 1024));
        for (int i = 0; i < count; i++) {
            ItemKey template = OrderWire.readKey(in, resolver);
            String material = readText(in);
            long uses = readNonNegative(in);
            long taken = readNonNegative(in);
            long crafted = readNonNegative(in);
            long broken = readNonNegative(in);
            long returned = readNonNegative(in);
            List<OrderPlanData.ItemAmount> cost = readItemAmounts(in, resolver);
            list.add(new OrderPlanData.Tool(template, material, uses, taken, crafted, broken, returned, cost));
        }
        return list;
    }

    private static int readCount(DataInputStream in) throws IOException {
        int count = OrderWire.readVarInt(in);
        if (count < 0 || count > MAX_LIST_ENTRIES) {
            throw new IOException("list count out of range");
        }
        return count;
    }

    private static long readNonNegative(DataInputStream in) throws IOException {
        long value = OrderWire.readVarLong(in);
        if (value < 0L) {
            throw new IOException("negative value");
        }
        return value;
    }

    private static String readText(DataInputStream in) throws IOException {
        if (!in.readBoolean()) {
            return null;
        }
        String text = in.readUTF();
        if (text.length() > MAX_TEXT_CHARS) {
            throw new IOException("text is too long");
        }
        return text;
    }

    /**
     * Encodes the answer, cutting the longest list until the compressed packet fits in
     * {@code maxBytes}. The omitted counts of every cut list are kept in the encoded answer.
     */
    public static Encoded encodeBounded(OrderPlanData data, OrderWire.Resolver resolver, int maxBytes) {
        if (data == null) {
            throw new IllegalArgumentException("plan");
        }
        if (maxBytes <= 0) {
            throw new IllegalArgumentException("maxBytes");
        }
        byte[] encoded = encode(data, resolver);
        if (encoded.length <= maxBytes) {
            return new Encoded(encoded, data);
        }
        int[] limits = new int[OrderPlanData.LIST_COUNT];
        for (int i = 0; i < OrderPlanData.LIST_COUNT; i++) {
            limits[i] = sizeOf(data, i);
        }
        while (true) {
            int largest = -1;
            for (int i = 0; i < OrderPlanData.LIST_COUNT; i++) {
                if (limits[i] > 0 && (largest < 0 || limits[i] > limits[largest])) {
                    largest = i;
                }
            }
            if (largest < 0) {
                throw new IllegalArgumentException("Order plan header exceeds " + maxBytes + " bytes");
            }
            int cut = Math.max(1, limits[largest] / 4);
            limits[largest] = Math.max(0, limits[largest] - cut);
            OrderPlanData trial = data.withLimits(limits);
            encoded = encode(trial, resolver);
            if (encoded.length <= maxBytes) {
                return new Encoded(encoded, trial);
            }
        }
    }

    private static int sizeOf(OrderPlanData data, int list) {
        switch (list) {
            case OrderPlanData.LIST_MATERIALS:
                return data.getMaterials()
                    .size();
            case OrderPlanData.LIST_TAKEN:
                return data.getTaken()
                    .size();
            case OrderPlanData.LIST_MISSING_ITEMS:
                return data.getMissingItems()
                    .size();
            case OrderPlanData.LIST_MISSING_FLUIDS:
                return data.getMissingFluids()
                    .size();
            case OrderPlanData.LIST_STEPS:
                return data.getSteps()
                    .size();
            case OrderPlanData.LIST_TOOLS:
                return data.getTools()
                    .size();
            case OrderPlanData.LIST_FLUIDS_USED:
                return data.getFluidsUsed()
                    .size();
            default:
                return 0;
        }
    }

    /** Package-private bridge so the codec can build the immutable data holder. */
    private static final class OrderPlanDataFactory {

        OrderPlanData create(int nonce, ItemKey target, int amount, OrderPlanData.Kind kind, boolean possible,
            String reason, List<OrderPlanData.Material> materials, List<OrderPlanData.Taken> taken,
            List<OrderPlanData.ItemAmount> missingItems, List<OrderPlanData.FluidAmount> missingFluids,
            List<OrderPlanData.Step> steps, List<OrderPlanData.Tool> tools, List<OrderPlanData.FluidAmount> fluidsUsed,
            int maxAmount, int[] omitted) {
            return create(
                nonce,
                target,
                amount,
                kind,
                possible,
                false,
                reason,
                materials,
                taken,
                missingItems,
                missingFluids,
                steps,
                tools,
                fluidsUsed,
                maxAmount,
                omitted);
        }

        OrderPlanData create(int nonce, ItemKey target, int amount, OrderPlanData.Kind kind, boolean possible,
            boolean pinned, String reason, List<OrderPlanData.Material> materials, List<OrderPlanData.Taken> taken,
            List<OrderPlanData.ItemAmount> missingItems, List<OrderPlanData.FluidAmount> missingFluids,
            List<OrderPlanData.Step> steps, List<OrderPlanData.Tool> tools, List<OrderPlanData.FluidAmount> fluidsUsed,
            int maxAmount, int[] omitted) {
            return OrderPlanData.createDecoded(
                nonce,
                target,
                amount,
                kind,
                possible,
                pinned,
                reason,
                materials,
                taken,
                missingItems,
                missingFluids,
                steps,
                tools,
                fluidsUsed,
                maxAmount,
                omitted);
        }
    }
}
