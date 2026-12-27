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
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import cpw.mods.fml.common.eventhandler.Event;

/**
 * The event bus of 1.7.10 throws when a method with SubscribeEvent takes something that is no Event, as the server
 * starting and stopping states: the game would not start. Those belong into a Mod.EventHandler of the mod class.
 */
class SubscribedEventsTest {

    @Test
    void everySubscribedMethodTakesAnEvent() throws Exception {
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
        int subscribed = 0;
        Set<String> wrong = new TreeSet<String>();
        for (Path file : files) {
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(file)).accept(node, ClassReader.SKIP_CODE);
            for (Object each : node.methods) {
                MethodNode method = (MethodNode) each;
                if (method.visibleAnnotations == null) {
                    continue;
                }
                for (Object annotation : method.visibleAnnotations) {
                    if (!((AnnotationNode) annotation).desc
                        .equals("Lcpw/mods/fml/common/eventhandler/SubscribeEvent;")) {
                        continue;
                    }
                    subscribed++;
                    Type[] arguments = Type.getArgumentTypes(method.desc);
                    if (arguments.length != 1 || !Event.class.isAssignableFrom(
                        Class.forName(arguments[0].getClassName(), false, getClass().getClassLoader()))) {
                        wrong.add(node.name + "." + method.name + method.desc);
                    }
                }
            }
        }
        assertTrue(subscribed >= 10, "only " + subscribed + " found");
        assertEquals(Collections.emptySet(), wrong);
    }
}
