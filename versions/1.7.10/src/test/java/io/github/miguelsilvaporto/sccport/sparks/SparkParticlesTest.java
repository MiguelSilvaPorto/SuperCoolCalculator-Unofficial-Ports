package io.github.miguelsilvaporto.sccport.sparks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** Pure contract tests for the star bursts, packet limits, particle math and nearby rule. */
class SparkParticlesTest {

    @Test
    void starBurstTableMatchesTheOriginalCountsSpreadsAndSpeeds() {
        StarBurstPayload.Emission[] kind0 = StarBurstPayload.emissions(StarBurstPayload.HARVESTER_FORMED);
        assertEquals(1, kind0.length);
        assertEmission(kind0[0], SparkKind.END_ROD, 0.0D, 24, 0.3D, 1.0D, 0.3D, 0.02D);

        StarBurstPayload.Emission[] kind1 = StarBurstPayload.emissions(StarBurstPayload.FORGE_FORMED);
        assertEquals(2, kind1.length);
        assertEmission(kind1[0], SparkKind.ELECTRIC_SPARK, 0.0D, 60, 1.2D, 0.3D, 1.2D, 0.05D);
        assertEmission(kind1[1], SparkKind.END_ROD, 0.6D, 30, 0.8D, 0.6D, 0.8D, 0.02D);

        StarBurstPayload.Emission[] kind2 = StarBurstPayload.emissions(StarBurstPayload.FORGE_DONE);
        assertEquals(1, kind2.length);
        assertEmission(kind2[0], SparkKind.END_ROD, 0.0D, 24, 0.15D, 0.15D, 0.15D, 0.12D);

        StarBurstPayload.Emission[] kind3 = StarBurstPayload.emissions(StarBurstPayload.SUPERNOVA);
        assertEquals(3, kind3.length);
        assertEmission(kind3[0], SparkKind.FLASH, 0.0D, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        assertEmission(kind3[1], SparkKind.END_ROD, 0.0D, 80, 0.2D, 0.2D, 0.2D, 0.35D);
        assertEmission(kind3[2], SparkKind.EXPLOSION, 0.0D, 1, 0.0D, 0.0D, 0.0D, 0.0D);

        StarBurstPayload.Emission[] kind4 = StarBurstPayload.emissions(StarBurstPayload.COLLAPSE);
        assertEquals(3, kind4.length);
        assertEmission(kind4[0], SparkKind.REVERSE_PORTAL, 0.0D, 120, 1.2D, 1.2D, 1.2D, 0.02D);
        assertEmission(kind4[1], SparkKind.LARGE_SMOKE, 0.0D, 40, 0.3D, 0.2D, 0.3D, 0.12D);
        assertEmission(kind4[2], SparkKind.SQUID_INK, 0.0D, 20, 0.2D, 0.2D, 0.2D, 0.15D);

        assertEmission(StarBurstPayload.emissions(99)[0], SparkKind.END_ROD, 0.0D, 24, 0.15D, 0.15D, 0.15D, 0.12D);
        assertTrue(StarBurstPayload.isKnownKind(0));
        assertTrue(StarBurstPayload.isKnownKind(4));
        assertFalse(StarBurstPayload.isKnownKind(-1));
        assertFalse(StarBurstPayload.isKnownKind(5));
    }

    private static void assertEmission(StarBurstPayload.Emission emission, SparkKind kind, double offsetY, int count,
        double spreadX, double spreadY, double spreadZ, double speed) {
        assertNotNull(emission);
        assertEquals(kind, emission.kind);
        assertEquals(offsetY, emission.offsetY, 0.0D);
        assertEquals(count, emission.count);
        assertEquals(spreadX, emission.spreadX, 0.0D);
        assertEquals(spreadY, emission.spreadY, 0.0D);
        assertEquals(spreadZ, emission.spreadZ, 0.0D);
        assertEquals(speed, emission.speed, 0.0D);
    }

    @Test
    void sparkKindIdsRoundTripAndUnknownIdsAreNull() {
        assertEquals(16, SparkKind.values().length);
        for (SparkKind kind : SparkKind.values()) {
            assertEquals(kind, SparkKind.byId(kind.id));
            assertEquals(kind, SparkKind.byName(kind.name));
        }
        assertEquals(SparkKind.END_ROD, SparkKind.byId(0));
        assertEquals(SparkKind.ELECTRIC_SPARK, SparkKind.byId(1));
        assertEquals(SparkKind.REVERSE_PORTAL, SparkKind.byId(2));
        assertEquals(SparkKind.FLASH, SparkKind.byId(3));
        assertNull(SparkKind.byId(-1));
        assertNull(SparkKind.byId(16));
        assertNull(SparkKind.byName(null));
        assertNull(SparkKind.byName("missing"));
    }

    @Test
    void particleLifetimesScalesAndMovementMatchTheOriginalNumbers() {
        assertEquals(6, SparkMath.endRodLifetime(0.0F));
        assertEquals(9, SparkMath.endRodLifetime(0.9999F));
        assertEquals(4, SparkMath.electricSparkLifetime(0.0F));
        assertEquals(7, SparkMath.electricSparkLifetime(0.9999F));
        assertEquals(30, SparkMath.reversePortalLifetime(0.0F));
        assertEquals(39, SparkMath.reversePortalLifetime(0.9999F));
        assertEquals(4, SparkMath.flashLifetime());

        assertEquals(40, SparkMath.dustLifetime(0.0F, 1.0F));
        assertEquals(8, SparkMath.dustLifetime(1.0F, 1.0F));
        assertEquals(1, SparkMath.dustLifetime(1.0F, 0.05F));
        assertEquals(4 * 0 + 40, SparkMath.dustLifetime(-1.0F, 1.0F));

        assertEquals(0.75F, SparkMath.endRodScale(1.0F), 0.0F);
        assertEquals(0.75F, SparkMath.electricSparkScale(1.0F), 0.0F);
        assertEquals(0.375F, SparkMath.reversePortalScale(0.0F), 0.0001F);
        assertEquals(0.525F, SparkMath.reversePortalScale(1.0F), 0.0001F);
        assertEquals(0.525F, SparkMath.dustScale(1.0F, 0.7F), 0.0001F);

        assertEquals(1.0F, SparkMath.reversePortalScaleFactor(0.0F), 0.0F);
        assertEquals(0.25F, SparkMath.reversePortalScaleFactor(0.5F), 0.0F);
        assertEquals(0.0F, SparkMath.reversePortalScaleFactor(1.0F), 0.0F);
        assertEquals(1.0F, SparkMath.flashScaleFactor(0.0F), 0.0F);
        assertEquals(0.5F, SparkMath.flashScaleFactor(0.5F), 0.0F);
        assertEquals(0.5F, SparkMath.flashAlpha(0.5F), 0.0F);
        assertEquals(0.0F, SparkMath.flashAlpha(1.0F), 0.0F);

        assertEquals(1.0F, SparkMath.sparkAlpha(0, 10), 0.0F);
        assertEquals(1.0F, SparkMath.sparkAlpha(5, 10), 0.0F);
        assertEquals(0.4F, SparkMath.sparkAlpha(8, 10), 0.0001F);
        assertEquals(0.0F, SparkMath.sparkAlpha(10, 10), 0.0F);

        assertEquals(0.96D, SparkMath.SPARK_FRICTION, 0.0D);
        assertEquals(0.0D, SparkMath.END_ROD_GRAVITY, 0.0D);
        assertEquals(0.0D, SparkMath.ELECTRIC_SPARK_GRAVITY, 0.0D);
        assertEquals(0.0D, SparkMath.REVERSE_PORTAL_GRAVITY, 0.0D);
        assertEquals(0.0D, SparkMath.DUST_GRAVITY, 0.0D);
        assertEquals(0.96D, SparkMath.frictionStep(1.0D), 0.0D);
        assertEquals(0.96D, SparkMath.dustFrictionStep(1.0D), 0.0D);
        assertEquals(0.1D, SparkMath.dustVelocity(1.0D), 0.0D);

        assertEquals(0.0D, SparkMath.reversePortalEase(0.0F), 0.0D);
        assertEquals(0.25D, SparkMath.reversePortalEase(0.5F), 0.0D);
        assertEquals(1.0D, SparkMath.reversePortalEase(1.0F), 0.0D);
        assertEquals(0.0D, SparkMath.reversePortalOffset(2.0D, 0.0F), 0.0D);
        assertEquals(0.5D, SparkMath.reversePortalOffset(2.0D, 0.5F), 0.0D);
        assertEquals(2.0D, SparkMath.reversePortalOffset(2.0D, 1.0F), 0.0D);
        assertEquals(5.0D, SparkMath.nextPosition(3.0D, 2.0D), 0.0D);
        assertEquals(0.25F, SparkMath.transitionFactor(0.5F), 0.0F);
    }

    @Test
    void coloursFadeFromWhiteAndParticleSettingMatches11710() {
        assertEquals(0xFFFFFF, SparkMath.fadeFromWhite(0x9B4DFF, 0.0F));
        assertEquals(0x9B4DFF, SparkMath.fadeFromWhite(0x9B4DFF, 1.0F));
        assertEquals(0xCDA6FF, SparkMath.fadeFromWhite(0x9B4DFF, 0.5F));
        assertEquals(0x000000, SparkMath.lerpRgb(0x000000, 0x000000, 2.0F));
        assertEquals(0x000000, SparkMath.lerpRgb(0x000000, 0xFFFFFF, -1.0F));

        assertTrue(SparkMath.particleAllowed(0, 0));
        assertTrue(SparkMath.particleAllowed(0, 2));
        assertFalse(SparkMath.particleAllowed(1, 0));
        assertFalse(SparkMath.particleAllowed(1, 3));
        assertTrue(SparkMath.particleAllowed(1, 1));
        assertTrue(SparkMath.particleAllowed(1, 2));
        assertFalse(SparkMath.particleAllowed(2, 1));
        assertFalse(SparkMath.particleAllowed(3, 1));

        assertEquals(0, SparkMath.limitCount(-3));
        assertEquals(0, SparkMath.limitCount(0));
        assertEquals(7, SparkMath.limitCount(7));
        assertEquals(512, SparkMath.limitCount(9999));
        assertEquals(3.0D, SparkMath.limitSpread(3.0D), 0.0D);
        assertEquals(32.0D, SparkMath.limitSpread(100.0D), 0.0D);
        assertEquals(-32.0D, SparkMath.limitSpread(-100.0D), 0.0D);
        assertEquals(0.0D, SparkMath.limitSpread(Double.NaN), 0.0D);
        assertEquals(0.0D, SparkMath.limitSpeed(-1.0D), 0.0D);
        assertEquals(4.0D, SparkMath.limitSpeed(99.0D), 0.0D);
        assertEquals(0.0D, SparkMath.limitSpeed(Double.POSITIVE_INFINITY), 0.0D);
        assertEquals(0.05F, SparkMath.limitSize(0.0F), 0.0F);
        assertEquals(8.0F, SparkMath.limitSize(99.0F), 0.0F);
        assertEquals(1.0F, SparkMath.limitSize(Float.NaN), 0.0F);
        assertEquals(0xABCDEF, SparkMath.maskRgb(0xFFABCDEF));
        assertTrue(SparkMath.validCoordinate(SparkMath.MAX_COORD));
        assertFalse(SparkMath.validCoordinate(SparkMath.MAX_COORD + 1.0D));
        assertFalse(SparkMath.validCoordinate(Double.NaN));
    }

    @Test
    void sparkMessageRoundTripsAndRejectsEveryInvalidLimit() {
        SparkMessage message = new SparkMessage(
            SparkKind.REVERSE_PORTAL.id,
            1.25D,
            -64.5D,
            30000000.0D,
            120,
            1.2D,
            -0.25D,
            32.0D,
            4.0D,
            0x9B4DFF,
            8.0F,
            true);
        assertTrue(message.isValid());
        assertEquals(SparkKind.REVERSE_PORTAL, message.kind());
        assertEquals(1.25D, message.x(), 0.0D);
        assertEquals(120, message.count());
        assertEquals(0x9B4DFF, message.color());
        assertEquals(8.0F, message.size(), 0.0F);
        assertTrue(message.star());

        ByteBuf buffer = Unpooled.buffer();
        try {
            message.toBytes(buffer);
            assertEquals(SparkMessage.BYTES, buffer.readableBytes());
            assertEquals(73, SparkMessage.BYTES);
            SparkMessage decoded = new SparkMessage();
            decoded.fromBytes(buffer);
            assertTrue(decoded.isValid());
            assertEquals(message.kindId(), decoded.kindId());
            assertEquals(message.x(), decoded.x(), 0.0D);
            assertEquals(message.y(), decoded.y(), 0.0D);
            assertEquals(message.z(), decoded.z(), 0.0D);
            assertEquals(message.count(), decoded.count());
            assertEquals(message.spreadX(), decoded.spreadX(), 0.0D);
            assertEquals(message.spreadY(), decoded.spreadY(), 0.0D);
            assertEquals(message.spreadZ(), decoded.spreadZ(), 0.0D);
            assertEquals(message.speed(), decoded.speed(), 0.0D);
            assertEquals(message.color(), decoded.color());
            assertEquals(message.size(), decoded.size(), 0.0F);
            assertEquals(message.star(), decoded.star());
        } finally {
            buffer.release();
        }
    }

    @Test
    void sparkMessageRejectsWrongLengthsAndOutOfRangeNumbers() {
        assertTrue(SparkMessage.validate(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1));
        assertTrue(SparkMessage.validate(1, 0, 0, 0, 512, 32, 32, 32, 4, 0xFFFFFF, 0.05F));

        assertFalse(SparkMessage.validate(-1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1));
        assertFalse(SparkMessage.validate(16, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1));
        assertFalse(SparkMessage.validate(0, Double.NaN, 0, 0, 0, 0, 0, 0, 0, 0, 1));
        assertFalse(SparkMessage.validate(0, 0, Double.POSITIVE_INFINITY, 0, 0, 0, 0, 0, 0, 0, 1));
        assertFalse(SparkMessage.validate(0, 0, 0, 30000001.0D, 0, 0, 0, 0, 0, 0, 1));
        assertFalse(SparkMessage.validate(0, 0, 0, 0, -1, 0, 0, 0, 0, 0, 1));
        assertFalse(SparkMessage.validate(0, 0, 0, 0, 513, 0, 0, 0, 0, 0, 1));
        assertFalse(SparkMessage.validate(0, 0, 0, 0, 0, 32.01D, 0, 0, 0, 0, 1));
        assertFalse(SparkMessage.validate(0, 0, 0, 0, 0, 0, -32.01D, 0, 0, 0, 1));
        assertFalse(SparkMessage.validate(0, 0, 0, 0, 0, 0, 0, Double.NaN, 0, 0, 1));
        assertFalse(SparkMessage.validate(0, 0, 0, 0, 0, 0, 0, 0, -0.1D, 0, 1));
        assertFalse(SparkMessage.validate(0, 0, 0, 0, 0, 0, 0, 0, 4.01D, 0, 1));
        assertFalse(SparkMessage.validate(0, 0, 0, 0, 0, 0, 0, 0, 0, -1, 1));
        assertFalse(SparkMessage.validate(0, 0, 0, 0, 0, 0, 0, 0, 0, 0x1000000, 1));
        assertFalse(SparkMessage.validate(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0.04F));
        assertFalse(SparkMessage.validate(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 8.01F));
        assertFalse(SparkMessage.validate(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, Float.NaN));

        SparkMessage built = new SparkMessage(0, 0, 0, 0, -1, 0, 0, 0, 0, 0, 1, false);
        assertFalse(built.isValid());

        ByteBuf shortBuffer = Unpooled.buffer();
        ByteBuf longBuffer = Unpooled.buffer();
        try {
            shortBuffer.writeByte(0);
            SparkMessage shortMessage = new SparkMessage();
            shortMessage.fromBytes(shortBuffer);
            assertFalse(shortMessage.isValid());

            longBuffer.writeBytes(new byte[SparkMessage.BYTES + 4]);
            SparkMessage longMessage = new SparkMessage();
            longMessage.fromBytes(longBuffer);
            assertFalse(longMessage.isValid());
        } finally {
            shortBuffer.release();
            longBuffer.release();
        }

        ByteBuf badKind = Unpooled.buffer();
        ByteBuf badSize = Unpooled.buffer();
        try {
            new SparkMessage(0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 1.0F, false).toBytes(badKind);
            badKind.setInt(0, 99);
            SparkMessage decodedBadKind = new SparkMessage();
            decodedBadKind.fromBytes(badKind);
            assertFalse(decodedBadKind.isValid());

            new SparkMessage(0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 1.0F, false).toBytes(badSize);
            badSize.setFloat(68, Float.NaN);
            SparkMessage decodedBadSize = new SparkMessage();
            decodedBadSize.fromBytes(badSize);
            assertFalse(decodedBadSize.isValid());
        } finally {
            badKind.release();
            badSize.release();
        }
    }

    @Test
    void upgradeFxMessageRoundTripsAndValidatesCoordinatesAndColours() {
        UpgradeFxMessage message = new UpgradeFxMessage(10, -20, 30000000, 0x112233, 0x445566);
        assertTrue(message.isValid());
        assertEquals(20, UpgradeFxMessage.BYTES);
        assertEquals(10, message.x());
        assertEquals(-20, message.y());
        assertEquals(30000000, message.z());
        assertEquals(0x112233, message.fromRgb());
        assertEquals(0x445566, message.toRgb());

        ByteBuf buffer = Unpooled.buffer();
        try {
            message.toBytes(buffer);
            assertEquals(20, buffer.readableBytes());
            UpgradeFxMessage decoded = new UpgradeFxMessage();
            decoded.fromBytes(buffer);
            assertTrue(decoded.isValid());
            assertEquals(10, decoded.x());
            assertEquals(-20, decoded.y());
            assertEquals(30000000, decoded.z());
            assertEquals(0x112233, decoded.fromRgb());
            assertEquals(0x445566, decoded.toRgb());
        } finally {
            buffer.release();
        }

        assertFalse(new UpgradeFxMessage(30000001, 0, 0, 0, 0).isValid());
        assertFalse(new UpgradeFxMessage(0, -30000001, 0, 0, 0).isValid());
        assertFalse(UpgradeFxMessage.validPosition(0, 0, Integer.MIN_VALUE));

        ByteBuf wrongLength = Unpooled.buffer();
        ByteBuf badColour = Unpooled.buffer();
        try {
            wrongLength.writeBytes(new byte[19]);
            UpgradeFxMessage shortMessage = new UpgradeFxMessage();
            shortMessage.fromBytes(wrongLength);
            assertFalse(shortMessage.isValid());

            message.toBytes(badColour);
            badColour.setInt(12, -1);
            UpgradeFxMessage badColourMessage = new UpgradeFxMessage();
            badColourMessage.fromBytes(badColour);
            assertFalse(badColourMessage.isValid());
        } finally {
            wrongLength.release();
            badColour.release();
        }
    }

    @Test
    void networkNearbyBoundaryAcceptsExactlySixtyFourBlocksAndRejectsNonFinite() {
        assertEquals(64.0D, SparkNetwork.NEARBY_RADIUS, 0.0D);
        assertTrue(SparkNetwork.within(64.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 64.0D));
        assertTrue(SparkNetwork.within(0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 64.0D));
        assertFalse(SparkNetwork.within(64.0001D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 64.0D));
        assertFalse(SparkNetwork.within(Double.NaN, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 64.0D));
        assertFalse(SparkNetwork.within(0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, -1.0D));
        assertFalse(SparkNetwork.within(0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, Double.POSITIVE_INFINITY));
    }
}
