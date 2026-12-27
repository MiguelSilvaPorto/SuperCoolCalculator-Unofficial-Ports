package io.github.miguelsilvaporto.sccport.terminal.fluid;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

/** Encodes and decodes terminal fluid lists independently of the network and the game. */
public final class TerminalFluidCodec {

    public static final int MAX_NAME_LENGTH = 256;
    public static final int MAX_TAG_BYTES = 16384;
    public static final int MAX_ENTRIES = 4096;

    private static final int MAGIC = 0x53434631;

    public interface FluidNameResolver {

        String nameOf(Fluid fluid);

        Fluid fluidFor(String name);
    }

    public static final FluidNameResolver REGISTRY = new FluidNameResolver() {

        @Override
        public String nameOf(Fluid fluid) {
            if (fluid == null) {
                return null;
            }
            String name = FluidRegistry.getFluidName(fluid);
            if (name != null && !name.isEmpty()) {
                return name;
            }
            String fallback = fluid.getName();
            return fallback == null || fallback.isEmpty() ? null : fallback;
        }

        @Override
        public Fluid fluidFor(String name) {
            if (name == null || name.isEmpty()) {
                return null;
            }
            return FluidRegistry.getFluid(name);
        }
    };

    public static final class FailedEntry {

        private final TerminalFluidKey key;
        private final Exception error;

        FailedEntry(TerminalFluidKey key, Exception error) {
            this.key = key;
            this.error = error;
        }

        public TerminalFluidKey getKey() {
            return key;
        }

        public Exception getError() {
            return error;
        }
    }

    public static final class EncodeResult {

        private final byte[] data;
        private final List<TerminalFluidAmount> included;
        private final List<FailedEntry> failures;
        private final boolean limitReached;

        EncodeResult(byte[] data, List<TerminalFluidAmount> included, List<FailedEntry> failures,
            boolean limitReached) {
            this.data = data;
            this.included = included;
            this.failures = failures;
            this.limitReached = limitReached;
        }

        public byte[] getData() {
            return data;
        }

        public List<TerminalFluidAmount> getIncluded() {
            return included;
        }

        public List<FailedEntry> getFailures() {
            return failures;
        }

        public boolean isLimitReached() {
            return limitReached;
        }
    }

    private TerminalFluidCodec() {}

    public static byte[] encode(List<TerminalFluidAmount> entries) {
        return encodeResult(entries, REGISTRY, Integer.MAX_VALUE).getData();
    }

    public static byte[] encode(List<TerminalFluidAmount> entries, FluidNameResolver resolver) {
        return encodeResult(entries, resolver, Integer.MAX_VALUE).getData();
    }

    public static EncodeResult encodeResult(List<TerminalFluidAmount> entries, FluidNameResolver resolver,
        int maxBytes) {
        if (entries == null) {
            throw new IllegalArgumentException("entries");
        }
        if (resolver == null) {
            throw new IllegalArgumentException("resolver");
        }
        int cap = maxBytes <= 0 ? Integer.MAX_VALUE : maxBytes;
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        List<TerminalFluidAmount> included = new ArrayList<TerminalFluidAmount>();
        List<FailedEntry> failures = new ArrayList<FailedEntry>();
        boolean limitReached = false;
        int written = 0;
        for (TerminalFluidAmount entry : entries) {
            if (entry == null || entry.getKey() == null || entry.getAmount() <= 0L) {
                continue;
            }
            if (included.size() >= MAX_ENTRIES) {
                limitReached = true;
                break;
            }
            try {
                ByteArrayOutputStream one = new ByteArrayOutputStream();
                DataOutputStream out = new DataOutputStream(one);
                writeEntry(out, entry, resolver);
                out.flush();
                byte[] encodedEntry = one.toByteArray();
                // Header is MAGIC + count, i.e. 8 bytes.
                if ((long) 8 + body.size() + encodedEntry.length > cap) {
                    limitReached = true;
                    break;
                }
                body.write(encodedEntry, 0, encodedEntry.length);
                included.add(entry);
                written++;
            } catch (Exception e) {
                failures.add(new FailedEntry(entry.getKey(), e));
            }
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(MAGIC);
            out.writeInt(written);
            out.write(body.toByteArray());
            out.flush();
            return new EncodeResult(bytes.toByteArray(), included, failures, limitReached);
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not encode terminal fluid list", e);
        }
    }

    private static void writeEntry(DataOutputStream out, TerminalFluidAmount entry, FluidNameResolver resolver)
        throws IOException {
        TerminalFluidKey key = entry.getKey();
        String name = resolver.nameOf(key.getFluid());
        if (name == null || name.isEmpty()) {
            throw new IOException("Unregistered fluid");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new IOException("Fluid name too long");
        }
        out.writeUTF(name);
        out.writeLong(entry.getAmount());
        NBTTagCompound tag = key.getTag();
        out.writeBoolean(tag != null);
        if (tag != null) {
            ByteArrayOutputStream tagBytes = new ByteArrayOutputStream();
            CompressedStreamTools.write(tag, new DataOutputStream(tagBytes));
            byte[] encodedTag = tagBytes.toByteArray();
            if (encodedTag.length > MAX_TAG_BYTES) {
                throw new IOException("Fluid tag too large");
            }
            out.writeInt(encodedTag.length);
            out.write(encodedTag);
        }
    }

    public static List<TerminalFluidAmount> decode(byte[] data) {
        return decode(data, REGISTRY);
    }

    public static List<TerminalFluidAmount> decode(byte[] data, FluidNameResolver resolver) {
        if (data == null) {
            throw new IllegalArgumentException("data");
        }
        if (resolver == null) {
            throw new IllegalArgumentException("resolver");
        }
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            int magic = in.readInt();
            if (magic != MAGIC) {
                throw new IllegalArgumentException("Bad terminal fluid list header");
            }
            int count = in.readInt();
            if (count < 0 || count > MAX_ENTRIES) {
                throw new IllegalArgumentException("Bad terminal fluid list size " + count);
            }
            List<TerminalFluidAmount> result = new ArrayList<TerminalFluidAmount>(count);
            for (int i = 0; i < count; i++) {
                String name = in.readUTF();
                if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) {
                    throw new IllegalArgumentException("Bad fluid name");
                }
                long amount = in.readLong();
                if (amount <= 0L) {
                    throw new IllegalArgumentException("Bad fluid amount " + amount);
                }
                boolean hasTag = in.readBoolean();
                NBTTagCompound tag = null;
                if (hasTag) {
                    int length = in.readInt();
                    if (length < 0 || length > MAX_TAG_BYTES || in.available() < length) {
                        throw new IllegalArgumentException("Bad fluid tag length " + length);
                    }
                    byte[] tagData = new byte[length];
                    in.readFully(tagData);
                    tag = CompressedStreamTools.read(new DataInputStream(new ByteArrayInputStream(tagData)));
                }
                Fluid fluid = resolver.fluidFor(name);
                if (fluid == null) {
                    continue;
                }
                TerminalFluidKey key = TerminalFluidKey.of(fluid, tag);
                if (key != null) {
                    result.add(new TerminalFluidAmount(key, amount));
                }
            }
            if (in.read() != -1) {
                throw new IllegalArgumentException("Trailing bytes in terminal fluid list");
            }
            return result;
        } catch (IOException e) {
            throw new IllegalArgumentException("Corrupt terminal fluid list", e);
        } catch (RuntimeException e) {
            if (e instanceof IllegalArgumentException) {
                throw (IllegalArgumentException) e;
            }
            throw new IllegalArgumentException("Corrupt terminal fluid list", e);
        }
    }

    /** Map form used by the client state; later rows replace earlier ones for the same key. */
    public static Map<TerminalFluidKey, Long> decodeMap(byte[] data, FluidNameResolver resolver) {
        Map<TerminalFluidKey, Long> result = new LinkedHashMap<TerminalFluidKey, Long>();
        for (TerminalFluidAmount entry : decode(data, resolver)) {
            result.put(entry.getKey(), Long.valueOf(entry.getAmount()));
        }
        return result;
    }
}
