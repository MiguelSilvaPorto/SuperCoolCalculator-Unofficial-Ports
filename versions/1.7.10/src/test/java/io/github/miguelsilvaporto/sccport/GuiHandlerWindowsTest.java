package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** The handler of another package once took over the number of the terminal: the terminal did not open any more. */
class GuiHandlerWindowsTest {

    @Test
    void everyWindowHasItsOwnNumber() throws Exception {
        Map<Integer, String> names = new HashMap<Integer, String>();
        for (Field field : SccPort.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getName()
                .startsWith("GUI_")) {
                int id = field.getInt(null);
                assertTrue(id > GuiHandler.MAX_ID, field.getName() + " is a side of a cable");
                assertEquals(null, names.put(id, field.getName()), field.getName() + " has the number of another");
            }
        }
        assertTrue(names.size() >= 5);
    }

    @Test
    void theServerMakesTheWindowOfTheTerminalItself() throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = GuiHandler.class.getResourceAsStream("GuiHandler.class")) {
            new ClassReader(in).accept(node, 0);
        }
        Set<String> made = new HashSet<String>();
        for (Object each : node.methods) {
            MethodNode method = (MethodNode) each;
            if (method.name.equals("getServerGuiElement")) {
                for (AbstractInsnNode step = method.instructions.getFirst(); step != null; step = step.getNext()) {
                    if (step.getOpcode() == Opcodes.NEW) {
                        made.add(((TypeInsnNode) step).desc);
                    }
                }
            }
        }
        assertTrue(made.contains("io/github/miguelsilvaporto/sccport/terminal/ContainerTerminal"), made.toString());
    }
}
