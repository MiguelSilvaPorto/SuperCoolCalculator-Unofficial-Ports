package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Method;

import net.minecraft.client.gui.FontRenderer;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Section headings keep their letters free: the line starts after the label like the original. */
class SccGuiSectionTest {

    private static final String HEADING_DESC = "(Lnet/minecraft/client/gui/FontRenderer;Ljava/lang/String;IIII)V";
    private static final String SCC_GUI = "io/github/miguelsilvaporto/sccport/terminal/client/SccGui";

    @Test
    void headingLineStartsAfterTheLabelLikeTheOriginal() throws Exception {
        Method lineX = SccGui.class.getDeclaredMethod("sectionLineX", int.class, int.class);
        lineX.setAccessible(true);
        assertEquals(
            10,
            ((Integer) lineX.invoke(null, Integer.valueOf(10), Integer.valueOf(0))).intValue(),
            "without a label the line starts at x");
        assertEquals(
            10,
            ((Integer) lineX.invoke(null, Integer.valueOf(10), Integer.valueOf(-3))).intValue(),
            "negative widths are treated as no label");
        assertEquals(
            39,
            ((Integer) lineX.invoke(null, Integer.valueOf(10), Integer.valueOf(25))).intValue(),
            "the line starts 4 px after the label");
        assertTrue(
            ((Integer) lineX.invoke(null, Integer.valueOf(10), Integer.valueOf(25))).intValue() > 10 + 25,
            "the line must leave the heading text free");
        Method heading = SccGui.class
            .getDeclaredMethod("section", FontRenderer.class, String.class, int.class, int.class, int.class, int.class);
        assertNotNull(heading);
    }

    @Test
    void transmitterAndSurveyHeadingsUseTheLabelledSectionHelper() throws Exception {
        assertLabelledSections(
            "io/github/miguelsilvaporto/sccport/terminal/client/TransmitterScreen.class",
            2,
            "transmitter list and result headings");
        assertLabelledSections(
            "io/github/miguelsilvaporto/sccport/sky/client/QuarrySurveyScreen.class",
            2,
            "survey offset and size headings");
    }

    private static void assertLabelledSections(String resource, int minimum, String where) throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = SccGuiSectionTest.class.getClassLoader()
            .getResourceAsStream(resource)) {
            assertNotNull(in, "class not found: " + resource);
            new ClassReader(in).accept(node, 0);
        }
        int calls = 0;
        for (Object each : node.methods) {
            MethodNode method = (MethodNode) each;
            for (AbstractInsnNode step = method.instructions.getFirst(); step != null; step = step.getNext()) {
                if (step.getOpcode() != Opcodes.INVOKESTATIC) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) step;
                if (SCC_GUI.equals(call.owner) && "section".equals(call.name) && HEADING_DESC.equals(call.desc)) {
                    calls++;
                }
            }
        }
        assertTrue(calls >= minimum, where + " must use the labelled section helper, found " + calls);
    }
}
