package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * World.mapStorage is one storage for all dimensions. Orders with positions were kept there: the Nether and the End
 * worked on the orders of the overworld too, did not find the machine and cancelled them.
 */
class DimensionStorageTest {

    @Test
    void nothingWithAPositionIsKeptForAllDimensions() throws Exception {
        Path root = Paths.get(
            SccPort.class.getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
        List<Path> files;
        try (Stream<Path> all = Files.walk(root.resolve("io/github/miguelsilvaporto/sccport"))) {
            files = all.filter(
                file -> file.toString()
                    .endsWith(".class"))
                .collect(Collectors.toList());
        }
        assertTrue(files.size() > 100);
        Set<String> found = new TreeSet<String>();
        for (Path file : files) {
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(file)).accept(node, 0);
            for (Object each : node.methods) {
                MethodNode method = (MethodNode) each;
                for (AbstractInsnNode step = method.instructions.getFirst(); step != null; step = step.getNext()) {
                    // the recent orders and fixed recipe choices belong to a player, not to a place
                    if (step instanceof FieldInsnNode && ((FieldInsnNode) step).name.equals("mapStorage")
                        && !node.name.endsWith("/order/RecentOrders")
                        // every receiver in that table is kept together with its dimension
                        && !node.name.endsWith("/wireless/WirelessReceivers")
                        && !node.name.endsWith("/order/OrderChoices")) {
                        found.add(node.name + "." + method.name);
                    }
                }
            }
        }
        assertEquals(Collections.emptySet(), found);
    }
}
