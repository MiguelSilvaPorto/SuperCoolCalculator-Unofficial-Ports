package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.nbt.NBTTagShort;
import net.minecraft.nbt.NBTTagString;

import org.junit.jupiter.api.Test;

class NbtCodecTest {

    /**
     * Simulates the obfuscated production class: only the SRG field name is present. If NbtCodec
     * only looked up the development name "tagList" this resolver would return null and this test
     * would fail.
     */
    private static final class SrgNamedList {

        @SuppressWarnings("unused")
        private final List<Object> field_74747_a = new ArrayList<Object>();
    }

    private static final class DevNamedList {

        @SuppressWarnings("unused")
        private final List<Object> tagList = new ArrayList<Object>();
    }

    @Test
    void fieldLookupUsesBothDevelopmentAndSrgNames() throws Exception {
        Field srg = NbtCodec.resolveTagListField(SrgNamedList.class);
        assertNotNull(srg, "NBTTagList.tagList must also be found by its SRG name field_74747_a");
        assertEquals("field_74747_a", srg.getName());

        Field dev = NbtCodec.resolveTagListField(DevNamedList.class);
        assertNotNull(dev, "the development name must still work in dev/tests");
        assertEquals("tagList", dev.getName());
    }

    @Test
    void encodesAndDecodesNbtListsOfEveryCommonType() throws Exception {
        NBTTagCompound root = new NBTTagCompound();
        root.setByte("b", (byte) 7);
        root.setShort("s", (short) 321);
        root.setInteger("i", 123456);
        root.setLong("l", 9876543210L);
        root.setFloat("f", 1.5F);
        root.setDouble("d", 2.75D);
        root.setString("str", "hello \u00e9");
        root.setByteArray("ba", new byte[] { 1, 2, 3 });
        root.setIntArray("ia", new int[] { 4, 5, 6 });

        NBTTagList compounds = new NBTTagList();
        for (int i = 0; i < 3; i++) {
            NBTTagCompound child = new NBTTagCompound();
            child.setInteger("id", i);
            NBTTagList nested = new NBTTagList();
            nested.appendTag(new NBTTagString("n" + i));
            nested.appendTag(new NBTTagInt(i * 10));
            child.setTag("nested", nested);
            compounds.appendTag(child);
        }
        root.setTag("compounds", compounds);

        NBTTagList strings = new NBTTagList();
        strings.appendTag(new NBTTagString("x"));
        strings.appendTag(new NBTTagString("y"));
        root.setTag("strings", strings);

        NBTTagList ints = new NBTTagList();
        ints.appendTag(new NBTTagInt(1));
        ints.appendTag(new NBTTagInt(2));
        root.setTag("ints", ints);

        NBTTagList bytes = new NBTTagList();
        bytes.appendTag(new NBTTagByte((byte) 1));
        bytes.appendTag(new NBTTagByte((byte) 2));
        root.setTag("bytes", bytes);

        NBTTagList shorts = new NBTTagList();
        shorts.appendTag(new NBTTagShort((short) 3));
        root.setTag("shorts", shorts);

        NBTTagList longs = new NBTTagList();
        longs.appendTag(new NBTTagLong(4L));
        root.setTag("longs", longs);

        NBTTagList floats = new NBTTagList();
        floats.appendTag(new NBTTagFloat(5.5F));
        root.setTag("floats", floats);

        NBTTagList doubles = new NBTTagList();
        doubles.appendTag(new NBTTagDouble(6.5D));
        root.setTag("doubles", doubles);

        NBTTagList intArrays = new NBTTagList();
        intArrays.appendTag(new NBTTagIntArray(new int[] { 7, 8 }));
        root.setTag("intArrays", intArrays);

        NBTTagList empty = new NBTTagList();
        root.setTag("empty", empty);

        byte[] encoded = NbtCodec.encode(root);
        NBTTagCompound decoded = NbtCodec.decode(encoded);
        assertEquals(root, decoded);
        assertEquals(NbtCodec.encode(root).length, encoded.length);
        assertEquals(root.getInteger("i"), decoded.getInteger("i"));
        assertEquals(
            3,
            decoded.getTagList("compounds", 10)
                .tagCount());
    }

    @Test
    void tooDeepNbtIsRejectedWithTheExpectedEncodeError() {
        NBTTagCompound root = new NBTTagCompound();
        NBTTagCompound current = root;
        for (int i = 0; i < NbtCodecTest.DEPTH_LIMIT; i++) {
            NBTTagCompound child = new NBTTagCompound();
            current.setTag("nested", child);
            current = child;
        }
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> NbtCodec.encode(root));
        assertEquals("could not encode NBT", error.getMessage());
    }

    private static final int DEPTH_LIMIT = 600;
}
