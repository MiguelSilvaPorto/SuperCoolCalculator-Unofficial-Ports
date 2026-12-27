package io.github.miguelsilvaporto.sccport.craft;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.ItemStack;

/** Raw ingredient entry as read from a recipe before confirmation and conversion. */
final class RawInput {

    enum Kind {
        NULL,
        STACK,
        LIST,
        OTHER
    }

    static final RawInput NULL = new RawInput(Kind.NULL, null, null, null);

    final Kind kind;
    final StackData stack;
    final List<RawInput> elements;
    final String other;
    private List<String> oreNames = Collections.emptyList();

    private RawInput(Kind kind, StackData stack, List<RawInput> elements, String other) {
        this.kind = kind;
        this.stack = stack;
        this.elements = elements == null ? null : Collections.unmodifiableList(elements);
        this.other = other;
    }

    static RawInput stack(StackData stack) {
        return new RawInput(Kind.STACK, stack, null, null);
    }

    static RawInput list(List<RawInput> elements) {
        return new RawInput(Kind.LIST, null, elements, null);
    }

    static RawInput capture(Object value, ItemNames names) {
        if (value == null) {
            return NULL;
        }
        if (value instanceof ItemStack) {
            return new RawInput(Kind.STACK, StackData.capture((ItemStack) value, names), null, null);
        }
        if (value instanceof List) {
            List<?> list = (List<?>) value;
            List<RawInput> elements = new ArrayList<RawInput>(list.size());
            for (Object element : list) {
                elements.add(capture(element, names));
            }
            return new RawInput(Kind.LIST, null, elements, null);
        }
        String text = value instanceof String ? (String) value : "";
        return new RawInput(
            Kind.OTHER,
            null,
            null,
            value.getClass()
                .getName() + ":"
                + text);
    }

    void setOreNames(List<String> names) {
        if (names == null || names.isEmpty()) {
            this.oreNames = Collections.emptyList();
        } else {
            List<String> copy = new ArrayList<String>(names);
            Collections.sort(copy);
            this.oreNames = Collections.unmodifiableList(copy);
        }
    }

    void addOreNames(List<String> names) {
        if (names == null || names.isEmpty()) {
            return;
        }
        List<String> combined = new ArrayList<String>(oreNames);
        combined.addAll(names);
        setOreNames(combined);
    }

    List<String> getOreNames() {
        return oreNames;
    }

    byte[] canonicalBytes() {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(kind.ordinal());
            switch (kind) {
                case STACK:
                    byte[] stackBytes = stack.canonicalBytes();
                    out.writeInt(stackBytes.length);
                    out.write(stackBytes);
                    break;
                case LIST: {
                    List<byte[]> encoded = new ArrayList<byte[]>(elements.size());
                    for (RawInput element : elements) {
                        encoded.add(element.canonicalBytes());
                    }
                    sortUnsigned(encoded);
                    out.writeInt(encoded.size());
                    for (byte[] item : encoded) {
                        out.writeInt(item.length);
                        out.write(item);
                    }
                    break;
                }
                case OTHER:
                    NbtCodec.writeString(out, other);
                    break;
                case NULL:
                default:
                    break;
            }
            out.flush();
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("could not encode raw ingredient", e);
        }
    }

    static void sortUnsigned(List<byte[]> values) {
        Collections.sort(values, RawInput::compareUnsigned);
    }

    static int compareUnsigned(byte[] first, byte[] second) {
        int length = Math.min(first.length, second.length);
        for (int i = 0; i < length; i++) {
            int a = first[i] & 0xFF;
            int b = second[i] & 0xFF;
            if (a != b) {
                return a < b ? -1 : 1;
            }
        }
        return Integer.compare(first.length, second.length);
    }

}
