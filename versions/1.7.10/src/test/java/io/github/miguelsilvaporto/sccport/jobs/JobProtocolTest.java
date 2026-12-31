package io.github.miguelsilvaporto.sccport.jobs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** Packet round trips, content checks and compressed size limits of the job protocol. */
class JobProtocolTest {

    private static ByteBuf copy(JobDetailRequestMessage message) {
        ByteBuf buf = Unpooled.buffer();
        message.toBytes(buf);
        assertEquals(JobDetailRequestMessage.SIZE, buf.readableBytes());
        return buf;
    }

    @Test
    void requestRoundTripsAndRejectsShortTrailingAndInvalidContent() {
        JobDetailRequestMessage ask = new JobDetailRequestMessage(
            1,
            64,
            -3,
            JobDetailRequestMessage.VIA_TERMINAL,
            42L,
            JobSource.PROCESSING,
            JobDetailRequestMessage.OP_ASK,
            0x12345678);
        assertTrue(ask.isValid());
        ByteBuf buf = copy(ask);
        JobDetailRequestMessage back = new JobDetailRequestMessage();
        back.fromBytes(buf);
        assertTrue(back.isValid());
        assertEquals(1, back.getX());
        assertEquals(64, back.getY());
        assertEquals(-3, back.getZ());
        assertEquals(42L, back.getJob());
        assertTrue(back.getSource() == JobSource.PROCESSING);
        assertEquals(0x12345678, back.getHash());
        assertEquals(0, buf.readableBytes());

        JobDetailRequestMessage shortMessage = new JobDetailRequestMessage();
        shortMessage.fromBytes(Unpooled.wrappedBuffer(new byte[JobDetailRequestMessage.SIZE - 1]));
        assertFalse(shortMessage.isValid());
        ByteBuf trailing = copy(ask);
        trailing.writeByte(1);
        JobDetailRequestMessage extra = new JobDetailRequestMessage();
        extra.fromBytes(trailing);
        assertFalse(extra.isValid());

        assertFalse(
            new JobDetailRequestMessage(0, 0, 0, (byte) 9, 0L, null, JobDetailRequestMessage.OP_ASK, 0).isValid());
        assertFalse(
            new JobDetailRequestMessage(
                0,
                0,
                0,
                JobDetailRequestMessage.VIA_MONITOR,
                0L,
                null,
                JobDetailRequestMessage.OP_ASK,
                0).isValid());
        assertFalse(
            new JobDetailRequestMessage(0, 0, 0, JobDetailRequestMessage.VIA_TERMINAL, 0L, null, (byte) 77, 0)
                .isValid());
        assertFalse(
            new JobDetailRequestMessage(
                0,
                0,
                0,
                JobDetailRequestMessage.VIA_TERMINAL,
                0L,
                null,
                JobDetailRequestMessage.OP_CANCEL,
                0).isValid());
        assertFalse(
            new JobDetailRequestMessage(
                0,
                0,
                0,
                JobDetailRequestMessage.VIA_TERMINAL,
                5L,
                null,
                JobDetailRequestMessage.OP_ASK,
                0).isValid());
        assertFalse(
            new JobDetailRequestMessage(
                0,
                0,
                0,
                JobDetailRequestMessage.VIA_TOAST,
                5L,
                JobSource.CRAFTER,
                JobDetailRequestMessage.OP_CANCEL,
                0).isValid());
        assertFalse(
            new JobDetailRequestMessage(
                0,
                0,
                0,
                JobDetailRequestMessage.VIA_TOAST,
                0L,
                null,
                JobDetailRequestMessage.OP_STOP_ALL,
                0).isValid());
        assertTrue(
            new JobDetailRequestMessage(
                0,
                0,
                0,
                JobDetailRequestMessage.VIA_TERMINAL,
                0L,
                null,
                JobDetailRequestMessage.OP_STOP_ALL,
                0).isValid());
    }

    @Test
    void responseCompressesDecodesAndRejectsBadLengths() {
        String overview = "job|abc|4|1|2|start|7|alice|0|0|0||0|0|0|order\n";
        String detail = "d|7|abc|4|start|1|2|1|0|0|order\n";
        JobDetailResponseMessage response = new JobDetailResponseMessage(
            1,
            64,
            -3,
            JobDetailRequestMessage.VIA_TOAST,
            7L,
            JobSource.PROCESSING,
            99,
            overview,
            detail);
        assertTrue(response.isValid());
        assertTrue(response.fitsPacketLimit());
        assertEquals(overview, response.decodeOverview());
        assertEquals(detail, response.decodeDetail());
        assertTrue(response.encodedSize() < 1000);
        assertTrue(response.encodedSize() <= NetworkMessageGuard.MAX_BYTES);

        ByteBuf buf = Unpooled.buffer();
        response.toBytes(buf);
        JobDetailResponseMessage back = new JobDetailResponseMessage();
        back.fromBytes(buf);
        assertTrue(back.isValid());
        assertEquals(overview, back.decodeOverview());
        assertEquals(detail, back.decodeDetail());
        assertEquals(7L, back.getJob());
        assertEquals(JobSource.PROCESSING, back.getSource());
        assertEquals(JobDetailRequestMessage.VIA_TOAST, back.getVia());

        JobDetailResponseMessage shortHeader = new JobDetailResponseMessage();
        shortHeader.fromBytes(Unpooled.wrappedBuffer(new byte[29]));
        assertFalse(shortHeader.isValid());

        ByteBuf trailing = Unpooled.buffer();
        response.toBytes(trailing);
        trailing.writeByte(1);
        JobDetailResponseMessage extra = new JobDetailResponseMessage();
        extra.fromBytes(trailing);
        assertFalse(extra.isValid());

        ByteBuf wrongVia = Unpooled.buffer();
        wrongVia.writeInt(0);
        wrongVia.writeInt(0);
        wrongVia.writeInt(0);
        wrongVia.writeByte(99);
        wrongVia.writeLong(0L);
        wrongVia.writeByte(0);
        wrongVia.writeInt(0);
        wrongVia.writeInt(0);
        wrongVia.writeInt(0);
        JobDetailResponseMessage badVia = new JobDetailResponseMessage();
        badVia.fromBytes(wrongVia);
        assertFalse(badVia.isValid());
    }

    @Test
    void textCodecEnforcesRawAndCompressedLimits() {
        String text = "job|item|1|1|1|start|1|alice|0|0\n";
        assertEquals(text, JobTextCodec.decompress(JobTextCodec.compress(text, 4096), 4096));
        assertThrows(IllegalArgumentException.class, () -> JobTextCodec.compress(text, 4));
        byte[] packed = JobTextCodec.compress(text + text + text, 4096);
        assertThrows(IllegalArgumentException.class, () -> JobTextCodec.decompress(packed, 8));
        assertThrows(IllegalArgumentException.class, () -> JobTextCodec.decompress(new byte[] { 1, 2, 3 }, 4096));
        assertThrows(IllegalArgumentException.class, () -> JobTextCodec.compress(new String(new char[300000]), 262144));
    }

    @Test
    void toastAndNoticeRoundTripAndRejectGarbage() {
        Item item = JobTestSupport.item();
        ItemKey key = JobTestSupport.key(item);
        JobToastMessage toast = new JobToastMessage(5L, JobSource.CRAFTER, key, 12L, 3, 4500L, false, "done", 1, 2, 3);
        assertTrue(toast.isValid());
        ByteBuf buf = Unpooled.buffer();
        toast.toBytes(buf);
        assertTrue(buf.readableBytes() <= JobToastMessage.MAX_BYTES);
        JobToastMessage back = new JobToastMessage();
        back.fromBytes(buf);
        assertTrue(back.isValid());
        assertEquals(5L, back.getJob());
        assertEquals(key, back.getItem());
        assertEquals(12L, back.getCount());
        assertEquals(4500L, back.getMillis());
        assertFalse(back.isFailed());

        JobToastMessage shortToast = new JobToastMessage();
        shortToast.fromBytes(Unpooled.wrappedBuffer(new byte[3]));
        assertFalse(shortToast.isValid());
        assertFalse(new JobToastMessage(5L, JobSource.CRAFTER, null, 1L, 1, 1L, false, "", 0, 0, 0).isValid());

        JobNoticeMessage notice = new JobNoticeMessage(JobNoticeMessage.KIND_FAILED, key, 4L, "missing", 1, 2, 3);
        assertTrue(notice.isValid());
        ByteBuf noticeBuf = Unpooled.buffer();
        notice.toBytes(noticeBuf);
        JobNoticeMessage noticeBack = new JobNoticeMessage();
        noticeBack.fromBytes(noticeBuf);
        assertTrue(noticeBack.isValid());
        assertEquals(JobNoticeMessage.KIND_FAILED, noticeBack.getKind());
        assertEquals("missing", noticeBack.getReason());
        assertEquals(4L, noticeBack.getCount());

        ByteBuf extra = Unpooled.buffer();
        notice.toBytes(extra);
        extra.writeByte(0);
        JobNoticeMessage extraBack = new JobNoticeMessage();
        extraBack.fromBytes(extra);
        assertFalse(extraBack.isValid());
    }

    @Test
    void sourceCodesAreStableAndUnknownCodesAreRejected() {
        assertEquals(JobSource.PROCESSING, JobSource.byCode(0));
        assertEquals(JobSource.CRAFTER, JobSource.byCode(1));
        assertEquals(JobSource.ACTIVITY, JobSource.byCode(2));
        assertEquals(null, JobSource.byCode(-1));
        assertEquals(null, JobSource.byCode(99));
    }
}
