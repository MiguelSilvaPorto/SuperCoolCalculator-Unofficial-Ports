package io.github.miguelsilvaporto.sccport.craft;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.nbt.NBTTagShort;
import net.minecraft.nbt.NBTTagString;

/**
 * Canonical binary form of NBT compounds: compound keys are sorted so equal tags always produce
 * equal bytes, independent of map order. The same codec is used for fingerprints and cache files.
 */
final class NbtCodec {

    private static final int MAX_DEPTH = 512;
    private static final int MAX_LIST_ENTRIES = 10_000_000;
    private static final int MAX_ARRAY_LENGTH = 64 * 1024 * 1024;
    private static final int MAX_STRING_BYTES = 16 * 1024 * 1024;

    private static final String TAG_LIST_DEV_NAME = "tagList";
    private static final String TAG_LIST_SRG_NAME = "field_74747_a";
    private static final Field TAG_LIST = resolveTagListField(NBTTagList.class);

    private NbtCodec() {}

    /**
     * Resolves {@code NBTTagList.tagList} in both the development environment (MCP name) and the
     * obfuscated production runtime (SRG name). Package-visible so a test can prove the fallback.
     */
    static Field resolveTagListField(Class<?> type) {
        Field field = findField(type, TAG_LIST_DEV_NAME);
        if (field != null) {
            return field;
        }
        return findField(type, TAG_LIST_SRG_NAME);
    }

    private static Field findField(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (Exception e) {
            return null;
        }
    }

    static byte[] encode(NBTTagCompound compound) {
        if (compound == null) {
            return null;
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            writeTag(out, compound, 0);
            out.flush();
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("could not encode NBT", e);
        } catch (RuntimeException e) {
            throw new IllegalStateException("could not encode NBT", e);
        }
    }

    static NBTTagCompound decode(byte[] data) throws IOException {
        if (data == null) {
            return null;
        }
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        NBTBase tag = readTag(in, 0);
        if (!(tag instanceof NBTTagCompound)) {
            throw new IOException("root NBT tag is not a compound");
        }
        if (in.available() != 0) {
            throw new IOException("trailing bytes after NBT tag");
        }
        return (NBTTagCompound) tag;
    }

    private static void writeTag(DataOutputStream out, NBTBase tag, int depth) throws IOException {
        if (tag == null) {
            out.writeByte(0);
            return;
        }
        if (depth > MAX_DEPTH) {
            throw new IOException("NBT is too deep");
        }
        int id = tag.getId() & 0xFF;
        out.writeByte(id);
        switch (id) {
            case 0:
                break;
            case 1:
                out.writeByte(((NBTTagByte) tag).func_150290_f());
                break;
            case 2:
                out.writeShort(((NBTTagShort) tag).func_150289_e());
                break;
            case 3:
                out.writeInt(((NBTTagInt) tag).func_150287_d());
                break;
            case 4:
                out.writeLong(((NBTTagLong) tag).func_150291_c());
                break;
            case 5:
                out.writeInt(Float.floatToIntBits(((NBTTagFloat) tag).func_150288_h()));
                break;
            case 6:
                out.writeLong(Double.doubleToLongBits(((NBTTagDouble) tag).func_150286_g()));
                break;
            case 7: {
                byte[] value = ((NBTTagByteArray) tag).func_150292_c();
                out.writeInt(value.length);
                out.write(value);
                break;
            }
            case 8:
                writeString(out, ((NBTTagString) tag).func_150285_a_());
                break;
            case 9: {
                NBTTagList list = (NBTTagList) tag;
                List<?> tags = listTags(list);
                int type = list.func_150303_d() & 0xFF;
                if (tags.isEmpty()) {
                    type = 0;
                }
                out.writeByte(type);
                out.writeInt(tags.size());
                for (Object element : tags) {
                    if (!(element instanceof NBTBase)) {
                        throw new IOException("invalid NBT list element");
                    }
                    writeTag(out, (NBTBase) element, depth + 1);
                }
                break;
            }
            case 10: {
                NBTTagCompound compound = (NBTTagCompound) tag;
                Set<String> keySet = compound.func_150296_c();
                List<String> keys = new ArrayList<String>(keySet);
                Collections.sort(keys);
                out.writeInt(keys.size());
                for (String key : keys) {
                    writeString(out, key);
                    writeTag(out, compound.getTag(key), depth + 1);
                }
                break;
            }
            case 11: {
                int[] value = ((NBTTagIntArray) tag).func_150302_c();
                out.writeInt(value.length);
                for (int element : value) {
                    out.writeInt(element);
                }
                break;
            }
            default:
                throw new IOException("unknown NBT tag id " + id);
        }
    }

    private static NBTBase readTag(DataInputStream in, int depth) throws IOException {
        if (depth > MAX_DEPTH) {
            throw new IOException("NBT is too deep");
        }
        int id = in.readUnsignedByte();
        switch (id) {
            case 0:
                return new NBTTagByte((byte) 0) {

                    @Override
                    public byte getId() {
                        return 0;
                    }
                };
            case 1:
                return new NBTTagByte(in.readByte());
            case 2:
                return new NBTTagShort(in.readShort());
            case 3:
                return new NBTTagInt(in.readInt());
            case 4:
                return new NBTTagLong(in.readLong());
            case 5:
                return new NBTTagFloat(Float.intBitsToFloat(in.readInt()));
            case 6:
                return new NBTTagDouble(Double.longBitsToDouble(in.readLong()));
            case 7: {
                int length = readLength(in, 1, MAX_ARRAY_LENGTH);
                byte[] value = new byte[length];
                in.readFully(value);
                return new NBTTagByteArray(value);
            }
            case 8:
                return new NBTTagString(readString(in));
            case 9: {
                int type = in.readUnsignedByte();
                int count = readLength(in, 1, MAX_LIST_ENTRIES);
                if (type == 0 && count != 0) {
                    throw new IOException("non-empty NBT list has no element type");
                }
                NBTTagList list = new NBTTagList();
                for (int i = 0; i < count; i++) {
                    NBTBase element = readTag(in, depth + 1);
                    if ((element.getId() & 0xFF) != type) {
                        throw new IOException("NBT list element type mismatch");
                    }
                    list.appendTag(element);
                }
                return list;
            }
            case 10: {
                int count = readLength(in, 1, MAX_LIST_ENTRIES);
                NBTTagCompound compound = new NBTTagCompound();
                for (int i = 0; i < count; i++) {
                    String key = readString(in);
                    compound.setTag(key, readTag(in, depth + 1));
                }
                return compound;
            }
            case 11: {
                int length = readLength(in, 4, MAX_ARRAY_LENGTH);
                int[] value = new int[length];
                for (int i = 0; i < length; i++) {
                    value[i] = in.readInt();
                }
                return new NBTTagIntArray(value);
            }
            default:
                throw new IOException("unknown NBT tag id " + id);
        }
    }

    private static int readLength(DataInputStream in, int bytesPerItem, int max) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > max) {
            throw new IOException("invalid NBT length " + length);
        }
        long remaining = in.available();
        if ((long) length * (long) bytesPerItem > remaining) {
            throw new IOException("NBT length exceeds remaining data");
        }
        return length;
    }

    private static List<?> listTags(NBTTagList list) throws IOException {
        if (TAG_LIST == null) {
            throw new IOException("cannot access NBT list contents");
        }
        try {
            Object value = TAG_LIST.get(list);
            if (!(value instanceof List)) {
                throw new IOException("invalid NBT list contents");
            }
            return (List<?>) value;
        } catch (IllegalAccessException e) {
            throw new IOException("cannot access NBT list contents", e);
        }
    }

    static void writeString(DataOutputStream out, String value) throws IOException {
        if (value == null) {
            out.writeInt(-1);
            return;
        }
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    static String readString(DataInputStream in) throws IOException {
        int length = in.readInt();
        if (length == -1) {
            return null;
        }
        if (length < 0 || length > MAX_STRING_BYTES || length > in.available()) {
            throw new IOException("invalid string length " + length);
        }
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
