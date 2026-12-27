package io.github.miguelsilvaporto.sccport.block;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

class BlockStorageTerminalTest {

    @Test
    void allFourFacingsMapToTheirModelRotation() {
        assertEquals(ForgeDirection.NORTH.ordinal(), BlockStorageTerminal.facingOf(ForgeDirection.NORTH.ordinal()));
        assertEquals(0, BlockStorageTerminal.rotationOf(BlockStorageTerminal.facingOf(ForgeDirection.NORTH.ordinal())));
        assertEquals(1, BlockStorageTerminal.rotationOf(BlockStorageTerminal.facingOf(ForgeDirection.EAST.ordinal())));
        assertEquals(2, BlockStorageTerminal.rotationOf(BlockStorageTerminal.facingOf(ForgeDirection.SOUTH.ordinal())));
        assertEquals(3, BlockStorageTerminal.rotationOf(BlockStorageTerminal.facingOf(ForgeDirection.WEST.ordinal())));
        assertEquals(ForgeDirection.NORTH.ordinal(), BlockStorageTerminal.facingOf(0));
        assertEquals(ForgeDirection.NORTH.ordinal(), BlockStorageTerminal.facingOf(99));
    }
}
