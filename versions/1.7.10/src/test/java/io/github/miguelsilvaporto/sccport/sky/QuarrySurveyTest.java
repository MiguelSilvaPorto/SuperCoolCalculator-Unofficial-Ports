package io.github.miguelsilvaporto.sccport.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

class QuarrySurveyTest {

    @BeforeAll
    static void bootstrap() {
        SkyTestSupport.init();
    }

    private static QuarrySurveyItem.Survey base(int[] fields) {
        return new QuarrySurveyItem.Survey(
            0,
            10,
            64,
            20,
            2,
            SccTier.BASIC.ordinal(),
            32,
            64,
            48,
            0,
            255,
            fields,
            null,
            null,
            false);
    }

    @Test
    void reachFitsBoxesAndAreaFollowTheOriginalOrientation() {
        QuarrySurveyItem.Survey survey = base(new int[] { 8, 8, 8, 1, -3, 0 });
        // facing 2 = front faces south, the area lies north (back 0) and right is east (1).
        assertEquals(0, survey.back());
        assertEquals(1, survey.right());
        assertTrue(survey.reaches(new QuarrySurveyItem.Pos(10 - 3, 64, 20 - 1)));
        assertTrue(survey.reaches(new QuarrySurveyItem.Pos(10 + 4, 64, 20 - 8)));
        assertTrue(survey.reaches(new QuarrySurveyItem.Pos(10 + 5, 64, 20 - 1)));
        assertFalse(survey.reaches(new QuarrySurveyItem.Pos(10 + 80, 64, 20 - 1)));
        assertFalse(survey.reaches(new QuarrySurveyItem.Pos(10, 64, 20 + 33)));
        assertFalse(survey.reaches(new QuarrySurveyItem.Pos(10, 256, 20)));
        int reachMin = survey.reachMin();
        int reachMax = survey.reachMax();
        assertEquals(-32, reachMin);
        assertEquals(79, reachMax);
        assertEquals(64, survey.reachMin() * -2);
        assertEquals(48, survey.maxSize());
        assertEquals(0, survey.lowestTop());
        assertEquals(191, survey.maxHeight());

        QuarryEngine.Area area = survey.area();
        assertEquals(10 - 3, area.minX());
        assertEquals(10 - 3 + 7, area.maxX());
        assertEquals(20 - 1 - 7, area.minZ());
        assertEquals(20 - 1, area.maxZ());
        assertEquals(64, area.maxY());
        assertEquals(64 - 8 + 1, area.minY());

        AxisAlignedBB reach = survey.reachBox(70);
        assertEquals(10 - 32, (int) reach.minX);
        assertEquals(10 + 80, (int) reach.maxX);
        assertEquals(20 - 79, (int) reach.minZ);
        assertEquals(20 + 32 + 1, (int) reach.maxZ);
        assertEquals(0.0D, reach.minY, 0.0D);
        assertEquals(71.0D, reach.maxY, 0.0D);

        AxisAlignedBB box = survey.box(0, 0, 0, 0, 64, 64);
        assertEquals(10.0D, box.minX, 0.0D);
        assertEquals(20.0D, box.minZ, 0.0D);
        assertEquals(11.0D, box.maxX, 0.0D);
        assertEquals(21.0D, box.maxZ, 0.0D);
    }

    @Test
    void cornerFieldsAndClampingFollowTheTierLimits() {
        QuarrySurveyItem.Survey survey = base(new int[] { 8, 8, 8, 1, -3, 0 });
        QuarrySurveyItem.Pos a = new QuarrySurveyItem.Pos(10, 64, 20 - 1);
        QuarrySurveyItem.Pos b = new QuarrySurveyItem.Pos(10 + 4, 67, 20 - 5);
        assertTrue(survey.fitsB(a, b));
        int[] fields = survey.fieldsFor(a, b);
        assertEquals(5, fields[QuarryEngine.F_WIDTH]);
        assertEquals(5, fields[QuarryEngine.F_LENGTH]);
        assertEquals(1, fields[QuarryEngine.F_AHEAD]);
        assertEquals(0, fields[QuarryEngine.F_SIDE]);
        assertEquals(3, fields[QuarryEngine.F_HEIGHT]);
        assertEquals(64, fields[QuarryEngine.F_DEPTH]);

        assertFalse(survey.fitsB(a, new QuarrySurveyItem.Pos(10, 64, 20 - 1 - 48)));
        int[] clamped = survey.clampAll(new int[] { 1000, 1000, 1000, 1000, -1000, 1000 });
        assertEquals(48, clamped[QuarryEngine.F_WIDTH]);
        assertEquals(48, clamped[QuarryEngine.F_LENGTH]);
        assertEquals(64, clamped[QuarryEngine.F_DEPTH]);
        assertEquals(32, clamped[QuarryEngine.F_AHEAD]);
        assertEquals(-32, clamped[QuarryEngine.F_SIDE]);
        assertEquals(191, clamped[QuarryEngine.F_HEIGHT]);

        QuarrySurveyItem.Survey wrongFacing = new QuarrySurveyItem.Survey(
            0,
            10,
            64,
            20,
            0,
            SccTier.BASIC.ordinal(),
            32,
            64,
            48,
            0,
            255,
            new int[] { 8, 8, 8, 1, -3, 0 },
            null,
            null,
            false);
        // facing 0 = north, area lies south (back 2) and right is west (3).
        assertEquals(2, wrongFacing.back());
        assertEquals(3, wrongFacing.right());
        assertTrue(wrongFacing.reaches(new QuarrySurveyItem.Pos(10 - 3, 64, 20 + 1)));
    }

    @Test
    void itemNbtKeepsPointsCustomFlagAndEveryField() {
        ItemStack stack = new ItemStack(SkyTestBlocks.SURVEY_ITEM, 1, 0);
        assertNull(QuarrySurveyItem.survey(stack));
        QuarrySurveyItem.Pos a = new QuarrySurveyItem.Pos(10, 64, 19);
        QuarrySurveyItem.Pos b = new QuarrySurveyItem.Pos(14, 67, 15);
        QuarrySurveyItem.Survey written = base(new int[] { 5, 5, 64, 1, 0, 3 });
        written = written.withPoints(a, b, written.fields(), true);
        QuarrySurveyItem.write(stack, written);
        QuarrySurveyItem.Survey read = QuarrySurveyItem.survey(stack);
        assertNotNull(read);
        assertEquals(0, read.dimension());
        assertEquals(10, read.coreX());
        assertEquals(64, read.coreY());
        assertEquals(20, read.coreZ());
        assertEquals(2, read.facing());
        assertEquals(32, read.maxSide());
        assertEquals(64, read.maxDepth());
        assertEquals(48, read.maxSize());
        assertEquals(0, read.minY());
        assertEquals(255, read.maxY());
        assertEquals(5, read.fields()[0]);
        assertEquals(3, read.fields()[5]);
        assertEquals(a, read.a());
        assertEquals(b, read.b());
        assertTrue(read.custom());
        assertEquals(SccTier.BASIC, read.sccTier());

        QuarrySurveyItem.setFields(stack, new int[] { 1, 2, 3, 4, 5, 6 });
        QuarrySurveyItem.Survey changed = QuarrySurveyItem.survey(stack);
        assertNotNull(changed);
        assertEquals(6, changed.fields()[5]);
        assertNull(changed.a(), "editing fields clears the marked points");
        assertNull(changed.b());
        assertTrue(changed.custom());
        assertNotNull(changed.fields());

        QuarrySurveyItem.write(stack, null);
        assertNull(stack.stackTagCompound);
    }

    @Test
    void malformedSurveyTagsAreRejected() {
        ItemStack stack = new ItemStack(SkyTestBlocks.SURVEY_ITEM, 1, 0);
        NBTTagCompound root = new NBTTagCompound();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setIntArray("f", new int[] { 1, 2, 3 });
        root.setTag("SccSurvey", tag);
        stack.stackTagCompound = root;
        assertNull(QuarrySurveyItem.survey(stack));
        tag.setIntArray("f", new int[] { 1, 2, 3, 4, 5, 6 });
        assertNotNull(QuarrySurveyItem.survey(stack));
    }

    @Test
    void cornerMarkingAndResetWorkThroughTheItemCallbacks() {
        FakeWorld world = FakeWorld.create();
        FakePlayer player = FakePlayer.create(world, "Surveyor", "60000000-0000-0000-0000-000000000001", false);
        player.sneaking = true;
        world.put(10, 64, 20, SkyTestBlocks.STONE, 0);
        ItemStack stack = new ItemStack(SkyTestBlocks.SURVEY_ITEM, 1, 0);
        QuarrySurveyItem.write(stack, base(new int[] { 8, 8, 8, 1, -3, 0 }));
        QuarrySurveyItem item = (QuarrySurveyItem) stack.getItem();
        // Point A, then the opposite corner B.
        assertTrue(item.onItemUse(stack, player, world, 10, 64, 19, 1, 0.5F, 0.5F, 0.5F));
        assertNotNull(
            QuarrySurveyItem.survey(stack)
                .a());
        assertNull(
            QuarrySurveyItem.survey(stack)
                .b());
        assertTrue(player.actionBars.contains("scc.msg.survey.a"));
        assertTrue(item.onItemUse(stack, player, world, 14, 67, 15, 1, 0.5F, 0.5F, 0.5F));
        QuarrySurveyItem.Survey marked = QuarrySurveyItem.survey(stack);
        assertNotNull(marked.b());
        assertEquals(5, marked.fields()[0]);
        assertEquals(5, marked.fields()[1]);
        assertTrue(marked.custom());
        assertTrue(player.actionBars.contains("scc.msg.survey.b"));

        // Shift + right click in the air clears the points.
        assertTrue(item.onItemRightClick(stack, world, player) == stack);
        assertNull(
            QuarrySurveyItem.survey(stack)
                .a());
        assertNull(
            QuarrySurveyItem.survey(stack)
                .b());
        assertTrue(player.actionBars.contains("scc.msg.survey.reset"));

        // A point outside the reach says so and leaves the points untouched.
        assertTrue(item.onItemUse(stack, player, world, 10 + 200, 64, 20, 1, 0.5F, 0.5F, 0.5F) == false);
        assertTrue(player.actionBars.contains("scc.msg.survey.reach"));
    }
}
