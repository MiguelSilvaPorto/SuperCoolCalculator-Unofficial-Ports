package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** A dedicated server has no client classes: common code may not create or call them. */
class ServerSideTest {

    private static final String OURS = "io/github/miguelsilvaporto/sccport/";
    /** Only run on the client and only return Object or call a static method: the server loads them without trouble. */
    private static final List<String> LAZY = Arrays
        .asList("GuiHandler.getClientGuiElement", "ConnectorInfoMessage$Handler.onMessage");

    @Test
    void commonCodeNeverUsesClientClasses() throws IOException, URISyntaxException {
        Path classes = Paths.get(
            SccPort.class.getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
        List<Path> files;
        try (Stream<Path> all = Files.walk(classes.resolve(OURS))) {
            files = all.filter(
                file -> file.toString()
                    .endsWith(".class"))
                .collect(Collectors.toList());
        }
        assertTrue(files.size() > 50, "only " + files.size() + " classes found");
        List<String> found = new ArrayList<String>();
        for (Path file : files) {
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(file)).accept(node, 0);
            if (isClient(node.name) || onlyClient(node.visibleAnnotations)) {
                continue;
            }
            for (Object each : node.methods) {
                MethodNode method = (MethodNode) each;
                if (onlyClient(method.visibleAnnotations)) {
                    continue;
                }
                for (AbstractInsnNode step = method.instructions.getFirst(); step != null; step = step.getNext()) {
                    String used = step instanceof MethodInsnNode ? ((MethodInsnNode) step).owner
                        : step instanceof TypeInsnNode ? ((TypeInsnNode) step).desc : "";
                    if (isClient(used) && !LAZY.contains(node.name.substring(OURS.length()) + "." + method.name)) {
                        found.add(node.name.substring(OURS.length()) + "." + method.name + " uses " + used);
                    }
                }
            }
        }
        assertEquals(Collections.emptyList(), found);
    }

    private static boolean isClient(String name) {
        if (name.startsWith("net/minecraft/client/")) {
            return true;
        }
        if (!name.startsWith(OURS)) {
            return false;
        }
        if (name.contains("/client/") || name.contains("/ClientProxy")) {
            return true;
        }
        String simple = name.substring(name.lastIndexOf('/') + 1);
        // A GUI screen class starts with Gui; Guide* classes are common manual content, not GUI screens.
        return simple.startsWith("Gui") && !simple.startsWith("Guide") && !simple.contains("GuiHandler");
    }

    private static boolean onlyClient(List<?> annotations) {
        if (annotations != null) {
            for (Object each : annotations) {
                if (((AnnotationNode) each).desc.endsWith("/SideOnly;")) {
                    return true;
                }
            }
        }
        return false;
    }
}
