/*
 * Part of Super Cool Calculator (Unofficial Port).
 */
package io.github.miguelsilvaporto.sccport.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.gear.GearDesign;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.gear.StellarExoItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.tools.ToolsTestSupport.TestPlayer;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class BrushTest {

    private static ItemStack gear() {
        ItemStack drill = new ItemStack(new StellarDrillItem(), 1, 3);
        StellarGear.setEnergy(drill, 12345);
        return drill;
    }

    @Test
    void theWindowListsStandardAndEveryGearDesignWithItsColour() {
        List<String> expected = new ArrayList<String>();
        expected.add("");
        for (String id : GearDesign.DESIGN_IDS) {
            expected.add(id);
        }
        assertEquals(28, expected.size());
        assertEquals(expected, BrushDesigns.entries());
        assertEquals(12107464, BrushDesigns.color(null));
        assertEquals(3818064, BrushDesigns.swatch("")[1]);
        assertEquals(2239032, BrushDesigns.color("dark"));
        assertEquals(8000532, BrushDesigns.swatch("signal_red")[1]);
        assertEquals(8421504, BrushDesigns.color("no_such_design"));
    }

    @Test
    void brushKeepsOnlyKnownDesigns() {
        TestPlayer player = ToolsTestSupport.player(ToolsTestSupport.world());
        assertFalse(BrushDesignHandler.handle(player, "rose"), "no brush in the hand");
        ItemStack brush = new ItemStack(ToolsTestSupport.BRUSH);
        player.inventory.mainInventory[0] = brush;
        assertTrue(BrushDesignHandler.handle(player, "rose"));
        assertEquals("rose", DesignBrushItem.design(brush));
        assertFalse(BrushDesignHandler.handle(player, "Rose"));
        assertFalse(BrushDesignHandler.handle(player, "no_such_design"));
        assertEquals("rose", DesignBrushItem.design(brush));
        assertTrue(BrushDesignHandler.handle(player, ""));
        assertNull(DesignBrushItem.design(brush));
        assertNull(brush.getTagCompound(), "a plain brush again");
        NBTTagCompound foreign = new NBTTagCompound();
        foreign.setString(DesignBrushItem.TAG_DESIGN, "gone");
        brush.setTagCompound(foreign);
        assertNull(DesignBrushItem.design(brush));
    }

    @Test
    void everyDesignPaintsCarriedAndWornGearAndNothingElse() {
        TestPlayer player = ToolsTestSupport.player(ToolsTestSupport.world());
        ItemStack brush = new ItemStack(ToolsTestSupport.BRUSH);
        ItemStack worn = new ItemStack(new StellarExoItem(GearEffect.Kind.EXO_CHEST), 1, 2);
        ItemStack drill = gear();
        player.inventory.mainInventory[0] = brush;
        player.inventory.mainInventory[35] = drill;
        player.inventory.mainInventory[3] = new ItemStack(ToolsTestSupport.PICK);
        player.inventory.armorInventory[2] = worn;
        for (String id : GearDesign.DESIGN_IDS) {
            DesignBrushItem.setDesign(brush, id);
            assertTrue(BrushPaintHandler.handle(player, 2));
            assertTrue(BrushPaintHandler.handle(player, BrushPaintMessage.ARMOR_SLOTS + 35));
            assertEquals(id, GearDesign.design(worn));
            assertEquals(id, GearDesign.design(drill));
        }
        assertEquals(12345, StellarGear.energy(drill));
        assertEquals(3, StellarGear.tier(drill));
        assertEquals(54, player.actionBars.size());
        assertTrue(player.messages.isEmpty());
        BrushPaintHandler.handle(player, 2);
        assertEquals("scc.brush.gear_same", player.actionBars.get(54));
        assertFalse(BrushPaintHandler.handle(player, BrushPaintMessage.ARMOR_SLOTS + 3), "a foreign tool");
        assertFalse(BrushPaintHandler.handle(player, 0), "nothing worn there");
        assertFalse(BrushPaintHandler.handle(player, 40));
        assertFalse(BrushPaintHandler.handle(player, -1));
        DesignBrushItem.setDesign(brush, "");
        BrushPaintHandler.handle(player, 2);
        assertNull(GearDesign.design(worn));
        player.inventory.mainInventory[0] = null;
        assertFalse(BrushPaintHandler.handle(player, 2), "without a brush");
    }

    @Test
    void messagesSurviveThePacket() {
        ByteBuf buffer = Unpooled.buffer();
        new BrushDesignMessage("royal_blue").toBytes(buffer);
        BrushDesignMessage read = new BrushDesignMessage();
        read.fromBytes(buffer);
        assertTrue(read.isValid());
        assertEquals("royal_blue", read.design());
        buffer = Unpooled.buffer();
        new BrushPaintMessage(39).toBytes(buffer);
        BrushPaintMessage paint = new BrushPaintMessage();
        paint.fromBytes(buffer);
        assertTrue(paint.isValid());
        assertEquals(39, paint.slot());
        paint.fromBytes(Unpooled.buffer());
        assertFalse(paint.isValid());
    }
}
