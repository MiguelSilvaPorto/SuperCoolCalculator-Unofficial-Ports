package io.github.miguelsilvaporto.sccport.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** Painted places survive saving, on both sides of the zero lines, and the trip to the player. */
class BlockDesignsDataTest {

    @Test
    void placesAreTheSameAfterSaving() {
        BlockDesigns.Data data = new BlockDesigns.Data("test");
        int[][] places = { { 0, 0, 0 }, { -1, 255, -1 }, { 1234567, 64, -7654321 }, { -30000000 + 1, 3, 29999999 } };
        for (int[] at : places) {
            data.put(at[0], at[1], at[2], new BlockDesigns.Mark("emerald", "scc_unofficial:network_cable"));
        }
        NBTTagCompound saved = new NBTTagCompound();
        data.writeToNBT(saved);
        BlockDesigns.Data read = new BlockDesigns.Data("test");
        read.readFromNBT(saved);
        assertEquals(places.length, read.size());
        for (int[] at : places) {
            assertEquals("emerald", read.at(at[0], at[1], at[2]).design);
            assertEquals("scc_unofficial:network_cable", read.at(at[0], at[1], at[2]).block);
        }
        read.put(-1, 255, -1, null);
        assertNull(read.at(-1, 255, -1));
        assertEquals(places.length - 1, read.size());
    }

    @Test
    void theMessageCarriesAllMarksOfAChunk() {
        BlockDesigns.Data data = new BlockDesigns.Data("test");
        for (int i = 0; i < 300; i++) {
            data.put(
                -16 + i % 16,
                i,
                32 + i / 16 % 16,
                new BlockDesigns.Mark(i % 2 == 0 ? "copper" : "lapis", "scc:b" + i % 3));
        }
        BlockDesignsMessage sent = new BlockDesignsMessage(7, -1, 2, data.chunk(-1, 2));
        ByteBuf buf = Unpooled.buffer();
        sent.toBytes(buf);
        BlockDesignsMessage got = new BlockDesignsMessage();
        got.fromBytes(buf);
        assertEquals(7, got.dimension);
        assertEquals(300, got.marks.size());
        int place = BlockDesigns.placeKey(-16 + 5, 5, 32);
        assertEquals("lapis", got.marks.get(place).design);
        assertEquals("scc:b2", got.marks.get(place).block);
    }
}
