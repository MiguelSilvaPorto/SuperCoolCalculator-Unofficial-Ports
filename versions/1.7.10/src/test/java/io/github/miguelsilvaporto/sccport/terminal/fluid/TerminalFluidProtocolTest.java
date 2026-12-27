package io.github.miguelsilvaporto.sccport.terminal.fluid;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.network.ByteBufUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class TerminalFluidProtocolTest {

    private static final Fluid WATER = new Fluid("water");
    private static final Fluid LAVA = new Fluid("lava");
    private static final Fluid MOD = new Fluid("modfluid");
    private static final FluidTagged TAGGED = new FluidTagged("tagged");

    private static final TerminalFluidCodec.FluidNameResolver RESOLVER = new TerminalFluidCodec.FluidNameResolver() {

        @Override
        public String nameOf(Fluid fluid) {
            if (fluid == WATER) {
                return "water";
            }
            if (fluid == LAVA) {
                return "lava";
            }
            if (fluid == MOD) {
                return "mod:fluid";
            }
            if (fluid == TAGGED) {
                return "tagged";
            }
            if (fluid != null && fluid.getName()
                .startsWith("unknown")) {
                return null;
            }
            return fluid == null ? null : fluid.getName();
        }

        @Override
        public Fluid fluidFor(String name) {
            if ("water".equals(name)) {
                return WATER;
            }
            if ("lava".equals(name)) {
                return LAVA;
            }
            if ("mod:fluid".equals(name)) {
                return MOD;
            }
            if ("tagged".equals(name)) {
                return TAGGED;
            }
            return null;
        }
    };

    private static final class FluidTagged extends Fluid {

        FluidTagged(String name) {
            super(name);
        }
    }

    @Test
    void fluidKeyKeepsFluidAndNbtApartAndCopiesTheTag() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("kind", 7);
        TerminalFluidKey first = TerminalFluidKey.of(WATER, tag);
        tag.setInteger("kind", 8);
        assertEquals(
            7,
            first.getTag()
                .getInteger("kind"),
            "constructor must copy the tag");
        NBTTagCompound copy = first.getTag();
        copy.setInteger("kind", 99);
        assertEquals(
            7,
            first.getTag()
                .getInteger("kind"),
            "getter must copy the tag");

        TerminalFluidKey same = TerminalFluidKey.of(WATER, first.getTag());
        TerminalFluidKey untagged = TerminalFluidKey.of(
            WATER,
            TerminalFluidKey.of(WATER)
                .getTag());
        TerminalFluidKey tagged = TerminalFluidKey.of(WATER, new NBTTagCompound());
        assertEquals(first, same);
        assertEquals(first.hashCode(), same.hashCode());
        assertNotEquals(first, TerminalFluidKey.of(WATER));
        assertNotEquals(first, tagged);
        assertEquals(TerminalFluidKey.of(WATER), untagged);
        assertNull(TerminalFluidKey.of((Fluid) null));
        assertNull(TerminalFluidKey.of((net.minecraftforge.fluids.FluidStack) null));
        assertFalse(first.matches(null));
    }

    @Test
    void codecRoundTripsAmountsFluidNamesAndNbt() throws Exception {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("kind", 7);
        List<TerminalFluidAmount> entries = Arrays.asList(
            new TerminalFluidAmount(TerminalFluidKey.of(WATER), 1234567890123L),
            new TerminalFluidAmount(TerminalFluidKey.of(LAVA), 1000L),
            new TerminalFluidAmount(TerminalFluidKey.of(TAGGED, tag), 250L));
        byte[] data = TerminalFluidCodec.encode(entries, RESOLVER);
        List<TerminalFluidAmount> decoded = TerminalFluidCodec.decode(data, RESOLVER);
        assertEquals(entries, decoded);
        assertEquals(
            7,
            decoded.get(2)
                .getKey()
                .getTag()
                .getInteger("kind"));

        Map<TerminalFluidKey, Long> map = TerminalFluidCodec.decodeMap(data, RESOLVER);
        assertEquals(3, map.size());
        assertEquals(Long.valueOf(1234567890123L), map.get(TerminalFluidKey.of(WATER)));
    }

    @Test
    void codecSkipsUnknownFluidsAndRejectsCorruptData() {
        List<TerminalFluidAmount> entries = Arrays.asList(
            new TerminalFluidAmount(TerminalFluidKey.of(new Fluid("unknownfluid")), 500L),
            new TerminalFluidAmount(TerminalFluidKey.of(MOD), 800L));
        byte[] data = TerminalFluidCodec.encode(entries, RESOLVER);
        List<TerminalFluidAmount> decoded = TerminalFluidCodec.decode(data, RESOLVER);
        assertEquals(1, decoded.size());
        assertEquals(
            TerminalFluidKey.of(MOD),
            decoded.get(0)
                .getKey());
        assertEquals(
            800L,
            decoded.get(0)
                .getAmount());

        assertThrows(IllegalArgumentException.class, () -> TerminalFluidCodec.decode(null, RESOLVER));
        assertThrows(IllegalArgumentException.class, () -> TerminalFluidCodec.decode(new byte[0], RESOLVER));
        byte[] badMagic = data.clone();
        badMagic[0] = 0;
        assertThrows(IllegalArgumentException.class, () -> TerminalFluidCodec.decode(badMagic, RESOLVER));
        byte[] trailing = Arrays.copyOf(data, data.length + 1);
        assertThrows(IllegalArgumentException.class, () -> TerminalFluidCodec.decode(trailing, RESOLVER));
        byte[] negativeCount = new byte[] { 0x53, 0x43, 0x46, 0x31, -1, -1, -1, -1 };
        assertThrows(IllegalArgumentException.class, () -> TerminalFluidCodec.decode(negativeCount, RESOLVER));
    }

    @Test
    void codecRespectsTheByteLimitAndRecordsFailures() throws Exception {
        List<TerminalFluidAmount> entries = new ArrayList<TerminalFluidAmount>();
        entries.add(new TerminalFluidAmount(TerminalFluidKey.of(WATER), 1000L));
        entries.add(new TerminalFluidAmount(TerminalFluidKey.of(LAVA), 2000L));
        TerminalFluidCodec.EncodeResult limited = TerminalFluidCodec.encodeResult(entries, RESOLVER, 24);
        assertTrue(limited.isLimitReached());
        assertEquals(
            1,
            limited.getIncluded()
                .size());
        assertEquals(
            1,
            TerminalFluidCodec.decode(limited.getData(), RESOLVER)
                .size());

        NBTTagCompound huge = new NBTTagCompound();
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 30000; i++) {
            text.append('x');
        }
        huge.setString("big", text.toString());
        List<TerminalFluidAmount> withHugeTag = Arrays
            .asList(new TerminalFluidAmount(TerminalFluidKey.of(WATER, huge), 1000L));
        TerminalFluidCodec.EncodeResult failed = TerminalFluidCodec.encodeResult(withHugeTag, RESOLVER, 30000);
        assertEquals(
            1,
            failed.getFailures()
                .size());
        assertEquals(
            TerminalFluidKey.of(WATER, huge),
            failed.getFailures()
                .get(0)
                .getKey());
        assertEquals(
            0,
            failed.getIncluded()
                .size());
    }

    @Test
    void codecRejectsAbsurdAmountsAndCounts() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(0x53434631);
        out.writeInt(1);
        out.writeUTF("water");
        out.writeLong(0L);
        out.writeBoolean(false);
        out.flush();
        assertThrows(IllegalArgumentException.class, () -> TerminalFluidCodec.decode(bytes.toByteArray(), RESOLVER));

        ByteArrayOutputStream count = new ByteArrayOutputStream();
        DataOutputStream countOut = new DataOutputStream(count);
        countOut.writeInt(0x53434631);
        countOut.writeInt(TerminalFluidCodec.MAX_ENTRIES + 1);
        countOut.flush();
        assertThrows(IllegalArgumentException.class, () -> TerminalFluidCodec.decode(count.toByteArray(), RESOLVER));
    }

    @Test
    void listTrackerSortsAndOnlyReportsChanges() {
        TerminalFluidListTracker tracker = new TerminalFluidListTracker(3);
        Map<TerminalFluidKey, Long> map = new LinkedHashMap<TerminalFluidKey, Long>();
        map.put(TerminalFluidKey.of(WATER), Long.valueOf(1000L));
        map.put(TerminalFluidKey.of(LAVA), Long.valueOf(2000L));
        map.put(TerminalFluidKey.of(MOD), Long.valueOf(1000L));
        map.put(TerminalFluidKey.of(TAGGED), Long.valueOf(5000L));

        TerminalFluidListTracker.Update first = tracker.next(map);
        assertEquals(TerminalFluidListTracker.Kind.FULL, first.getKind());
        assertTrue(first.isLimitReached());
        assertEquals(
            3,
            first.getEntries()
                .size());
        assertEquals(
            5000L,
            first.getEntries()
                .get(0)
                .getAmount());
        assertEquals(
            TerminalFluidKey.of(LAVA),
            first.getEntries()
                .get(1)
                .getKey());
        assertEquals(
            TerminalFluidKey.of(MOD),
            first.getEntries()
                .get(2)
                .getKey());
        assertTrue(tracker.matches(map));
        assertTrue(tracker.isStarted());
        assertEquals(1, first.getVersion());

        TerminalFluidListTracker.Update same = tracker.next(map);
        assertEquals(TerminalFluidListTracker.Kind.NONE, same.getKind());
        assertTrue(
            same.getEntries()
                .isEmpty());

        map.put(TerminalFluidKey.of(WATER), Long.valueOf(6000L));
        TerminalFluidListTracker.Update changed = tracker.next(map);
        assertEquals(TerminalFluidListTracker.Kind.FULL, changed.getKind());
        assertEquals(2, changed.getVersion());
        assertEquals(
            TerminalFluidKey.of(WATER),
            changed.getEntries()
                .get(0)
                .getKey());
        assertTrue(tracker.matches(map));

        map.remove(TerminalFluidKey.of(TAGGED));
        map.put(TerminalFluidKey.of(WATER), Long.valueOf(0L));
        TerminalFluidListTracker.Update removed = tracker.next(map);
        assertEquals(
            2,
            removed.getEntries()
                .size());
        assertFalse(removed.isLimitReached());
        assertEquals(
            TerminalFluidKey.of(LAVA),
            removed.getEntries()
                .get(0)
                .getKey());
    }

    @Test
    void listTrackerExcludeRemovesFailedEntriesFromTheSentSnapshot() {
        TerminalFluidListTracker tracker = new TerminalFluidListTracker(10);
        Map<TerminalFluidKey, Long> map = new LinkedHashMap<TerminalFluidKey, Long>();
        map.put(TerminalFluidKey.of(WATER), Long.valueOf(1000L));
        map.put(TerminalFluidKey.of(LAVA), Long.valueOf(500L));
        tracker.next(map);
        tracker.exclude(Arrays.asList(TerminalFluidKey.of(LAVA)));
        assertEquals(
            1,
            tracker.snapshot()
                .size());
        map.remove(TerminalFluidKey.of(LAVA));
        assertEquals(
            TerminalFluidListTracker.Kind.NONE,
            tracker.next(map)
                .getKind());
    }

    @Test
    void listMessageRoundTripsAndRejectsMalformedBuffers() {
        byte[] data = new byte[] { 1, 2, 3, 4 };
        ByteBuf buf = Unpooled.buffer();
        new TerminalFluidListMessage(1, 2, 3, 7, true, data).toBytes(buf);
        TerminalFluidListMessage in = new TerminalFluidListMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertEquals(1, in.getX());
        assertEquals(2, in.getY());
        assertEquals(3, in.getZ());
        assertEquals(7, in.getSequence());
        assertTrue(in.isLimitReached());
        assertArrayEquals(data, in.getData());

        TerminalFluidListMessage empty = new TerminalFluidListMessage();
        empty.fromBytes(Unpooled.buffer());
        assertFalse(empty.isValid());

        ByteBuf truncated = Unpooled.buffer();
        new TerminalFluidListMessage(1, 2, 3, 7, true, data).toBytes(truncated);
        ByteBuf shortBuf = Unpooled.buffer();
        shortBuf.writeBytes(truncated.copy(), 0, truncated.readableBytes() - 1);
        TerminalFluidListMessage shortMessage = new TerminalFluidListMessage();
        shortMessage.fromBytes(shortBuf);
        assertFalse(shortMessage.isValid());

        ByteBuf huge = Unpooled.buffer();
        huge.writeInt(0);
        huge.writeInt(0);
        huge.writeInt(0);
        huge.writeInt(0);
        huge.writeBoolean(false);
        huge.writeInt(TerminalFluidListMessage.MAX_DATA_BYTES + 1);
        TerminalFluidListMessage hugeMessage = new TerminalFluidListMessage();
        hugeMessage.fromBytes(huge);
        assertFalse(hugeMessage.isValid());

        ByteBuf trailing = Unpooled.buffer();
        new TerminalFluidListMessage(1, 2, 3, 7, false, data).toBytes(trailing);
        trailing.writeByte(1);
        TerminalFluidListMessage trailingMessage = new TerminalFluidListMessage();
        trailingMessage.fromBytes(trailing);
        assertFalse(trailingMessage.isValid());
    }

    @Test
    void clickMessageRoundTripsBothModes() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("kind", 7);
        TerminalFluidKey tagged = TerminalFluidKey.of(WATER, tag);

        ByteBuf rowBuf = Unpooled.buffer();
        new TerminalFluidClickMessage(10, 64, -7, TerminalFluidClickMessage.MODE_ROW, 1, true, false, "water", tag, 0)
            .toBytes(rowBuf);
        TerminalFluidClickMessage row = new TerminalFluidClickMessage();
        row.fromBytes(rowBuf);
        assertTrue(row.isValid());
        assertTrue(row.isWellFormed(RESOLVER));
        assertEquals(10, row.getX());
        assertEquals(64, row.getY());
        assertEquals(-7, row.getZ());
        assertEquals(TerminalFluidClickMessage.MODE_ROW, row.getMode());
        assertEquals(1, row.getButton());
        assertTrue(row.isShift());
        assertFalse(row.isCtrl());
        assertEquals("water", row.getFluidName());
        assertEquals(
            7,
            row.getTag()
                .getInteger("kind"));
        assertEquals(0, row.getAmount());
        assertEquals(tagged, row.getFluidKey(RESOLVER));

        ByteBuf carriedBuf = Unpooled.buffer();
        TerminalFluidClickMessage.carried(1, 2, 3, null, 0, false, true, TerminalFluidClickMessage.LIMIT_ALL)
            .toBytes(carriedBuf);
        TerminalFluidClickMessage carried = new TerminalFluidClickMessage();
        carried.fromBytes(carriedBuf);
        assertTrue(carried.isValid());
        assertTrue(carried.isWellFormed(RESOLVER));
        assertNull(carried.getFluidKey(RESOLVER));
        assertTrue(carried.isCtrl());
        assertEquals(TerminalFluidClickMessage.MODE_CARRIED, carried.getMode());
    }

    @Test
    void falseClickPacketsAreRejectedByStructureAndFieldChecks() {
        TerminalFluidClickMessage truncated = new TerminalFluidClickMessage();
        truncated.fromBytes(Unpooled.buffer());
        assertFalse(truncated.isValid());

        ByteBuf valid = Unpooled.buffer();
        TerminalFluidClickMessage.row(1, 2, 3, TerminalFluidKey.of(WATER), 0, false, false)
            .toBytes(valid);
        ByteBuf shortBuf = Unpooled.buffer();
        shortBuf.writeBytes(valid.copy(), 0, valid.readableBytes() - 1);
        TerminalFluidClickMessage shortMessage = new TerminalFluidClickMessage();
        shortMessage.fromBytes(shortBuf);
        assertFalse(shortMessage.isValid());

        ByteBuf trailing = Unpooled.buffer();
        valid.copy()
            .resetReaderIndex()
            .readBytes(trailing, valid.readableBytes());
        trailing.writeByte(1);
        TerminalFluidClickMessage trailingMessage = new TerminalFluidClickMessage();
        trailingMessage.fromBytes(trailing);
        assertFalse(trailingMessage.isValid());

        ByteBuf oversized = Unpooled.buffer();
        oversized.writeZero(TerminalFluidClickMessage.MAX_WIRE_BYTES + 1);
        TerminalFluidClickMessage oversizedMessage = new TerminalFluidClickMessage();
        oversizedMessage.fromBytes(oversized);
        assertFalse(oversizedMessage.isValid());

        ByteBuf longName = Unpooled.buffer();
        new TerminalFluidClickMessage(0, 0, 0, 1, 0, false, false, repeat('a', 257), null, 0).toBytes(longName);
        TerminalFluidClickMessage longNameMessage = new TerminalFluidClickMessage();
        longNameMessage.fromBytes(longName);
        assertFalse(longNameMessage.isValid());

        ByteBuf missingTag = Unpooled.buffer();
        missingTag.writeInt(0);
        missingTag.writeInt(0);
        missingTag.writeInt(0);
        missingTag.writeInt(1);
        missingTag.writeInt(0);
        missingTag.writeBoolean(false);
        missingTag.writeBoolean(false);
        ByteBufUtils.writeUTF8String(missingTag, "water");
        missingTag.writeBoolean(true);
        missingTag.writeBoolean(false);
        missingTag.writeInt(0);
        TerminalFluidClickMessage missingTagMessage = new TerminalFluidClickMessage();
        missingTagMessage.fromBytes(missingTag);
        // A missing tag is followed by the amount field, which readTag may consume as garbage;
        // either way the message is malformed or rejected by field validation.
        if (missingTagMessage.isValid()) {
            assertFalse(missingTagMessage.isWellFormed(RESOLVER));
        }
    }

    @Test
    void clickMessageFieldValidationRejectsUnknownFluidsAndWrongAmounts() {
        assertTrue(
            TerminalFluidClickMessage.row(0, 0, 0, TerminalFluidKey.of(WATER), 0, false, false)
                .isWellFormed(RESOLVER));
        assertTrue(
            TerminalFluidClickMessage.row(0, 0, 0, TerminalFluidKey.of(LAVA), 1, true, true)
                .isWellFormed(RESOLVER));

        assertFalse(
            new TerminalFluidClickMessage(0, 0, 0, 1, 0, false, false, "unknownfluid", null, 0).isWellFormed(RESOLVER));
        assertFalse(new TerminalFluidClickMessage(0, 0, 0, 1, 0, false, false, "", null, 0).isWellFormed(RESOLVER));
        assertFalse(
            new TerminalFluidClickMessage(0, 0, 0, 1, 0, false, false, "water", null, 1).isWellFormed(RESOLVER));
        assertFalse(
            new TerminalFluidClickMessage(0, 0, 0, 1, 0, false, false, "water", null, -1).isWellFormed(RESOLVER));
        assertFalse(new TerminalFluidClickMessage(0, 0, 0, 2, 0, false, false, "", null, 999).isWellFormed(RESOLVER));
        assertFalse(new TerminalFluidClickMessage(0, 0, 0, 2, 0, false, false, "", null, 1001).isWellFormed(RESOLVER));
        assertFalse(new TerminalFluidClickMessage(0, 0, 0, 2, 0, false, false, "", null, -1).isWellFormed(RESOLVER));
        assertFalse(
            new TerminalFluidClickMessage(0, 0, 0, 2, 0, false, false, "", new NBTTagCompound(), 0)
                .isWellFormed(RESOLVER));
        assertFalse(
            new TerminalFluidClickMessage(0, 0, 0, 3, 0, false, false, "water", null, 0).isWellFormed(RESOLVER));
        assertFalse(new TerminalFluidClickMessage(0, 0, 0, 2, 2, false, false, "", null, 0).isWellFormed(RESOLVER));
        assertFalse(new TerminalFluidClickMessage(0, 0, 0, 2, -1, false, false, "", null, 0).isWellFormed(RESOLVER));
        assertTrue(
            new TerminalFluidClickMessage(0, 0, 0, 2, 1, true, false, "water", null, 1000).isWellFormed(RESOLVER));
        assertTrue(new TerminalFluidClickMessage(0, 0, 0, 2, 0, false, true, "", null, 0).isWellFormed(RESOLVER));
        assertTrue(new TerminalFluidClickMessage(0, 0, 0, 2, 0, false, false, "", null, 0).isWellFormed(RESOLVER));
        assertFalse(
            new TerminalFluidClickMessage(0, 0, 0, 2, 0, false, false, "unknownfluid", null, 0).isWellFormed(RESOLVER));
        // Wrong amount for the modifiers: Shift-right alone is limited to one bucket.
        assertFalse(new TerminalFluidClickMessage(0, 0, 0, 2, 0, false, false, "", null, 1000).isWellFormed(RESOLVER));
        assertFalse(new TerminalFluidClickMessage(0, 0, 0, 2, 0, true, false, "", null, 0).isWellFormed(RESOLVER));
        assertFalse(new TerminalFluidClickMessage(0, 0, 0, 2, 0, true, true, "", null, 1000).isWellFormed(RESOLVER));
    }

    private static String repeat(char c, int count) {
        StringBuilder builder = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            builder.append(c);
        }
        return builder.toString();
    }

}
