package io.github.miguelsilvaporto.sccport.logic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import org.junit.jupiter.api.Test;

import sun.misc.Unsafe;

class LogicAccessTest {

    private static final UUID OWNER = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID OTHER = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Test
    void ownerAndOperatorRule() {
        assertTrue(LogicAccess.mayEdit(OWNER, false, OWNER));
        assertFalse(LogicAccess.mayEdit(OTHER, false, OWNER));
        assertTrue(LogicAccess.mayEdit(OTHER, true, OWNER));
        assertTrue(LogicAccess.mayEdit(null, false, null));
        assertTrue(LogicAccess.mayEdit(OTHER, false, null));
        assertTrue(LogicAccess.mayEdit(null, true, OWNER));
        assertFalse(LogicAccess.mayEdit(null, false, OWNER));
    }

    @Test
    void reachUsesTwelveBlocksAndLoadedWorld() throws Exception {
        Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        Unsafe unsafe = (Unsafe) unsafeField.get(null);
        EntityPlayer player = (EntityPlayer) unsafe.allocateInstance(EntityPlayerMP.class);
        LogicTestWorld world = LogicTestWorld.create();
        player.worldObj = world;
        world.putBlock(0, 64, 0, LogicBlocks.BLOCK, 2);
        player.posX = 12.5D;
        player.posY = 64.5D;
        player.posZ = 0.5D;
        assertTrue(LogicAccess.inReach(player, 0, 64, 0));
        player.posX = 12.51D;
        assertFalse(LogicAccess.inReach(player, 0, 64, 0));
        player.posX = 0.5D;
        assertTrue(LogicAccess.inReach(player, 0, 64, 0));
        player.posY = 65.5D;
        assertTrue(LogicAccess.inReach(player, 0, 64, 0));
        player.posY = 77.0D;
        assertFalse(LogicAccess.inReach(player, 0, 64, 0));
        assertFalse(LogicAccess.inReach(null, 0, 64, 0));
        assertFalse(LogicAccess.inReach(player, 100, 64, 100));
        player.worldObj = null;
        assertFalse(LogicAccess.inReach(player, 0, 64, 0));
    }
}
