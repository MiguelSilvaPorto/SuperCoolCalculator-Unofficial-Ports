package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.client.SccButton;
import io.github.miguelsilvaporto.sccport.client.gear.GearPanel;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class GearSettingsTest {

    @BeforeAll
    static void lang() {
        GearLang.register();
    }

    private static ItemStack gear(StellarGearItem item, int tier) {
        ItemStack stack = new ItemStack((net.minecraft.item.Item) item, 1, tier);
        StellarGear.setTier(stack, tier);
        StellarGear.setEnergy(stack, StellarGear.CAPACITY[tier]);
        return stack;
    }

    private static Set<Integer> actions(GearPanel panel, ItemStack stack) {
        panel.layout(stack, 10, 10, 220, new java.util.function.IntConsumer() {

            @Override
            public void accept(int action) {}
        });
        Set<Integer> actions = new LinkedHashSet<Integer>();
        for (SccButton button : panel.buttons()) {
            assertTrue(
                button.role != null && button.role.startsWith("act_"),
                "button role carries its action: " + button.role);
            actions.add(Integer.valueOf(button.role.substring(4)));
        }
        return actions;
    }

    @Test
    void slotIdsMapToHandArmorAndInventoryOnly() {
        assertTrue(GearScreens.validWhere(GearScreens.MAIN_HAND));
        for (int slot = 2; slot <= 5; slot++) {
            assertTrue(GearScreens.validWhere(slot), "armor " + slot);
        }
        for (int slot = 10; slot < 46; slot++) {
            assertTrue(GearScreens.validWhere(slot), "inventory " + slot);
        }
        assertFalse(GearScreens.validWhere(-1));
        assertFalse(GearScreens.validWhere(1));
        assertFalse(GearScreens.validWhere(6));
        assertFalse(GearScreens.validWhere(9));
        assertFalse(GearScreens.validWhere(46));
        assertNull(GearScreens.stack(null, GearScreens.MAIN_HAND));
        assertFalse(GearActionMessage.apply(null, 0, 0));
        assertTrue(GearScreens.opensSettings(true));
        assertFalse(GearScreens.opensSettings(false));
    }

    @Test
    void actionMessageRoundTripsAndRejectsInvalidSlots() {
        ByteBuf buf = Unpooled.buffer();
        new GearActionMessage(12, StellarGear.ACT_SIZE).toBytes(buf);
        GearActionMessage read = new GearActionMessage();
        read.fromBytes(buf);
        assertEquals(12, read.where());
        assertEquals(StellarGear.ACT_SIZE, read.action());
        assertEquals(0, buf.readableBytes());
        assertFalse(GearActionMessage.apply(null, 12, StellarGear.ACT_SIZE));
        assertFalse(GearActionMessage.apply(null, 99, 0));
    }

    @Test
    void panelExposesEveryActionForEveryGearKind() {
        GearPanel panel = new GearPanel();

        ItemStack drill = gear(new StellarDrillItem(), 5);
        GearLink.setLink(drill, 0, 1, 2, 3);
        Set<Integer> drillActions = actions(panel, drill);
        for (int ordinal = 0; ordinal <= 7; ordinal++) {
            if (ordinal == GearEffect.WIDE.ordinal()) {
                continue;
            }
            assertTrue(drillActions.contains(Integer.valueOf(ordinal)), "drill toggle " + ordinal);
        }
        assertTrue(drillActions.contains(StellarGear.ACT_SIZE));
        assertTrue(drillActions.contains(StellarGear.ACT_DEPTH));
        assertTrue(drillActions.contains(StellarGear.ACT_DROPS));
        assertTrue(drillActions.contains(StellarGear.ACT_UNLINK));
        assertNotNull(panel.button(StellarGear.ACT_SIZE));
        assertNotNull(panel.button(StellarGear.ACT_DEPTH));
        assertNotNull(panel.button(StellarGear.ACT_DROPS));
        assertNotNull(panel.button(StellarGear.ACT_UNLINK));

        ItemStack blade = gear(new StellarBladeItem(), 5);
        GearLink.setLink(blade, 0, 1, 2, 3);
        Set<Integer> bladeActions = actions(panel, blade);
        for (int ordinal = GearEffect.RED_HARVEST.ordinal(); ordinal <= GearEffect.TIME_STOP.ordinal(); ordinal++) {
            assertTrue(bladeActions.contains(Integer.valueOf(ordinal)), "blade toggle " + ordinal);
        }
        assertTrue(bladeActions.contains(StellarGear.ACT_UNLINK));

        ItemStack bow = gear(new StellarBowItem(), 5);
        GearLink.setLink(bow, 0, 1, 2, 3);
        Set<Integer> bowActions = actions(panel, bow);
        for (int ordinal = GearEffect.EMBER_SHOT.ordinal(); ordinal <= GearEffect.SEEKING_STAR.ordinal(); ordinal++) {
            assertTrue(bowActions.contains(Integer.valueOf(ordinal)), "bow toggle " + ordinal);
        }
        assertTrue(bowActions.contains(StellarGear.ACT_BOW_FLIGHT));
        assertTrue(bowActions.contains(StellarGear.ACT_BOW_TARGETS));
        assertTrue(bowActions.contains(StellarGear.ACT_UNLINK));

        GearEffect.Kind[] exoKinds = { GearEffect.Kind.EXO_HELMET, GearEffect.Kind.EXO_CHEST, GearEffect.Kind.EXO_LEGS,
            GearEffect.Kind.EXO_BOOTS };
        int[] firstOrdinal = { GearEffect.NIGHT_VISION.ordinal(), GearEffect.PLASMA_SHIELD.ordinal(),
            GearEffect.CORE_HEAT.ordinal(), GearEffect.GRAVITY_BOOTS.ordinal() };
        for (int i = 0; i < exoKinds.length; i++) {
            ItemStack piece = gear(new StellarExoItem(exoKinds[i]), 5);
            GearLink.setLink(piece, 0, 1, 2, 3);
            Set<Integer> pieceActions = actions(panel, piece);
            assertTrue(pieceActions.contains(Integer.valueOf(firstOrdinal[i])), exoKinds[i] + " first effect");
            assertTrue(pieceActions.contains(StellarGear.ACT_UNLINK), exoKinds[i] + " unlink");
            if (exoKinds[i] == GearEffect.Kind.EXO_CHEST) {
                assertTrue(pieceActions.contains(Integer.valueOf(GearEffect.EVENT_HORIZON.ordinal())));
                assertTrue(pieceActions.contains(Integer.valueOf(GearEffect.FLIGHT.ordinal())));
                StellarGear.setMode(piece, StellarGear.MODE_WINGS);
                Set<Integer> wingActions = actions(panel, piece);
                assertTrue(wingActions.contains(StellarGear.ACT_WINGS_MODE));
                assertTrue(wingActions.contains(StellarGear.ACT_WINGS_BOOST));
            }
        }

        ItemStack shield = gear(new StarShieldItem(), 5);
        GearLink.setLink(shield, 0, 1, 2, 3);
        Set<Integer> shieldActions = actions(panel, shield);
        for (GearEffect effect : GearEffect.of(GearEffect.Kind.SHIELD)) {
            assertTrue(shieldActions.contains(Integer.valueOf(effect.ordinal())), "shield toggle " + effect.id);
        }
        assertTrue(shieldActions.contains(StellarGear.ACT_UNLINK));
    }

    @Test
    void panelShowsLockedEffectsWithoutButtonsAndLinkedRowOnlyWhenBound() {
        GearPanel panel = new GearPanel();
        ItemStack tier1 = gear(new StellarDrillItem(), 1);
        panel.layout(tier1, 10, 10, 220, new java.util.function.IntConsumer() {

            @Override
            public void accept(int action) {}
        });
        assertFalse(panel.linked());
        List<GearPanel.Row> rows = panel.rows();
        assertEquals(
            GearEffect.of(GearEffect.Kind.DRILL)
                .size(),
            rows.size());
        for (GearPanel.Row row : rows) {
            int tier = row.effect.tier;
            assertEquals(tier <= 1, row.unlocked, row.effect.id);
        }
        assertNull(panel.button(GearEffect.HAMMER.ordinal()));
        assertNotNull(panel.button(GearEffect.EMBER.ordinal()));
        assertNull(panel.button(StellarGear.ACT_SIZE));

        GearLink.setLink(tier1, 4, 10, 64, -3);
        panel.layout(tier1, 10, 10, 220, new java.util.function.IntConsumer() {

            @Override
            public void accept(int action) {}
        });
        assertTrue(panel.linked());
        assertEquals(new GearLink.Link(4, 10, 64, -3), panel.link());
        assertNotNull(panel.button(StellarGear.ACT_UNLINK));
        assertEquals(
            GearEffect.of(GearEffect.Kind.DRILL)
                .size() + 1,
            panel.rows()
                .size());
    }

    @Test
    void everyActActionChangesGearAndUnlinkWorksOnAllKinds() {
        assertEquals(0, StellarGear.ACT_TOGGLE);
        assertEquals(40, StellarGear.ACT_SIZE);
        assertEquals(41, StellarGear.ACT_DEPTH);
        assertEquals(42, StellarGear.ACT_DROPS);
        assertEquals(43, StellarGear.ACT_UNLINK);
        assertEquals(44, StellarGear.ACT_BOW_FLIGHT);
        assertEquals(45, StellarGear.ACT_BOW_TARGETS);
        assertEquals(46, StellarGear.ACT_WINGS_MODE);
        assertEquals(47, StellarGear.ACT_WINGS_BOOST);

        List<ItemStack> pieces = new ArrayList<ItemStack>();
        ItemStack drill = gear(new StellarDrillItem(), 5);
        ItemStack blade = gear(new StellarBladeItem(), 5);
        ItemStack bow = gear(new StellarBowItem(), 5);
        ItemStack chest = gear(new StellarExoItem(GearEffect.Kind.EXO_CHEST), 5);
        ItemStack shield = gear(new StarShieldItem(), 5);
        pieces.add(drill);
        pieces.add(blade);
        pieces.add(bow);
        pieces.add(chest);
        pieces.add(shield);
        for (ItemStack piece : pieces) {
            GearLink.setLink(piece, 0, 5, 6, 7);
            assertTrue(GearLink.linked(piece));
            assertTrue(StellarGear.apply(piece, StellarGear.ACT_UNLINK), piece.getUnlocalizedName());
            assertFalse(GearLink.linked(piece));
            assertFalse(StellarGear.apply(piece, StellarGear.ACT_UNLINK));
        }

        assertTrue(StellarGear.apply(drill, StellarGear.ACT_SIZE));
        assertEquals(5, StellarGear.areaSize(drill));
        assertTrue(StellarGear.apply(drill, StellarGear.ACT_DEPTH));
        assertTrue(StellarGear.deep(drill));
        assertTrue(StellarGear.apply(drill, StellarGear.ACT_DROPS));
        assertTrue(StellarGear.fortuneMode(drill));
        assertTrue(StellarGear.apply(drill, GearEffect.HAMMER.ordinal()));
        assertFalse(StellarGear.active(drill, GearEffect.HAMMER));

        assertTrue(StellarGear.apply(bow, StellarGear.ACT_BOW_FLIGHT));
        assertFalse(StellarGear.bowStraight(bow));
        assertTrue(StellarGear.apply(bow, StellarGear.ACT_BOW_TARGETS));
        assertEquals(1, StellarGear.bowTargets(bow));

        StellarGear.setMode(chest, StellarGear.MODE_WINGS);
        assertTrue(StellarGear.apply(chest, StellarGear.ACT_WINGS_MODE));
        assertTrue(StellarGear.wingsElytra(chest));
        assertTrue(StellarGear.apply(chest, StellarGear.ACT_WINGS_BOOST));
        assertEquals(3, StellarGear.wingsBoost(chest));

        ItemStack locked = gear(new StellarDrillItem(), 0);
        assertFalse(StellarGear.apply(locked, StellarGear.ACT_SIZE));
        assertFalse(StellarGear.apply(locked, GearEffect.HAMMER.ordinal()));
    }
}
