package io.github.miguelsilvaporto.sccport.wireless;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

class WirelessLinkTest {

    @Test
    void packedPositionRoundTripsSignedAndBoundaryCoordinates() {
        int[][] positions = { { 0, 0, 0 }, { 1, 64, -1 }, { -30000000, 0, 29999999 }, { 29999999, 255, -30000000 },
            { -12345678, 123, 23456789 } };
        for (int[] pos : positions) {
            long packed = WirelessLink.packPosition(pos[0], pos[1], pos[2]);
            assertEquals(pos[0], WirelessLink.unpackX(packed), "x for " + pos[0]);
            assertEquals(pos[1], WirelessLink.unpackY(packed), "y for " + pos[1]);
            assertEquals(pos[2], WirelessLink.unpackZ(packed), "z for " + pos[2]);
        }
    }

    @Test
    void itemLinkUsesOriginalKeysAndKeepsUnrelatedTags() {
        ItemStack stack = new ItemStack(new Item(), 1, 0);
        NBTTagCompound other = new NBTTagCompound();
        other.setString("other", "keep");
        stack.setTagCompound(other);
        WirelessLink.write(stack, -12, 70, 345, -5);
        assertEquals(
            WirelessLink.packPosition(-12, 70, 345),
            stack.getTagCompound()
                .getLong(WirelessLink.TAG_POS));
        assertEquals(
            -5,
            stack.getTagCompound()
                .getInteger(WirelessLink.TAG_DIM));
        assertEquals(
            "keep",
            stack.getTagCompound()
                .getString("other"));

        WirelessLink link = WirelessLink.read(stack);
        assertNotNull(link);
        assertTrue(link.matches(-12, 70, 345, -5));
        assertEquals(345, link.z());
        assertNull(WirelessLink.readReceiver(stack), "a terminal link is not a receiver link");

        WirelessLink.clear(stack);
        assertNull(WirelessLink.read(stack));
        assertFalse(
            stack.getTagCompound()
                .hasKey(WirelessLink.TAG_POS));
        assertEquals(
            "keep",
            stack.getTagCompound()
                .getString("other"));

        ItemStack onlyLink = new ItemStack(new Item(), 1, 0);
        WirelessLink.write(onlyLink, 1, 2, 3, 0);
        WirelessLink.clear(onlyLink);
        assertNull(onlyLink.getTagCompound(), "empty tag is removed like vanilla item NBT");
    }

    @Test
    void receiverLinkUsesItsOwnKeysAndDoesNotReadTerminalLink() {
        ItemStack stack = new ItemStack(new Item(), 1, 0);
        WirelessLink.writeReceiver(stack, 4, 5, 6, 2);
        assertNotNull(stack.getTagCompound());
        assertEquals(
            WirelessLink.packPosition(4, 5, 6),
            stack.getTagCompound()
                .getLong(WirelessLink.RECEIVER_TAG_POS));
        assertEquals(
            2,
            stack.getTagCompound()
                .getInteger(WirelessLink.RECEIVER_TAG_DIM));
        WirelessLink link = WirelessLink.readReceiver(stack);
        assertNotNull(link);
        assertEquals(4, link.x());
        assertEquals(5, link.y());
        assertEquals(6, link.z());
        assertEquals(2, link.dimension());
        assertNull(WirelessLink.read(stack));

        NBTTagCompound partial = new NBTTagCompound();
        partial.setLong(WirelessLink.RECEIVER_TAG_POS, WirelessLink.packPosition(1, 2, 3));
        ItemStack partialStack = new ItemStack(new Item(), 1, 0);
        partialStack.setTagCompound(partial);
        assertNull(WirelessLink.readReceiver(partialStack), "dimension is required");
    }

    @Test
    void linksCompareByPositionAndDimension() {
        WirelessLink a = new WirelessLink(1, 2, 3, 4);
        WirelessLink b = new WirelessLink(1, 2, 3, 4);
        WirelessLink c = new WirelessLink(1, 2, 3, 5);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertFalse(a.equals(c));
    }
}
