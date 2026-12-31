package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InnerClassNode;
import org.objectweb.asm.tree.MethodNode;

import cpw.mods.fml.common.eventhandler.Event;

/**
 * The event bus of 1.7.10 throws when a method with SubscribeEvent takes something that is no Event, as the server
 * starting and stopping states: the game would not start. Those belong into a Mod.EventHandler of the mod class.
 */
class SubscribedEventsTest {

    @Test
    void everySubscribedMethodTakesAnEvent() throws Exception {
        Map<String, ClassNode> classes = modClasses();
        int subscribed = 0;
        Set<String> wrong = new TreeSet<String>();
        for (ClassNode node : classes.values()) {
            for (MethodNode method : subscribedMethods(node)) {
                subscribed++;
                Type[] arguments = Type.getArgumentTypes(method.desc);
                if (arguments.length != 1 || !Event.class.isAssignableFrom(
                    Class.forName(arguments[0].getClassName(), false, getClass().getClassLoader()))) {
                    wrong.add(node.name + "." + method.name + method.desc);
                }
            }
        }
        assertTrue(subscribed >= 10, "only " + subscribed + " found");
        assertEquals(Collections.emptySet(), wrong);
    }

    @Test
    void everyListenerListenerMethodAndClassAroundThemArePublic() throws Exception {
        Map<String, ClassNode> classes = modClasses();
        Set<String> wrong = new TreeSet<String>();
        int subscribed = 0;
        ClassLoader loader = getClass().getClassLoader();
        for (ClassNode node : classes.values()) {
            for (MethodNode method : subscribedMethods(node)) {
                subscribed++;
                if ((method.access & Opcodes.ACC_PUBLIC) == 0) {
                    wrong.add("method " + node.name + "." + method.name + method.desc + " is not public");
                }
                checkClassAndOuter(classes, node.name, wrong, loader);
                Type[] arguments = Type.getArgumentTypes(method.desc);
                for (Type argument : arguments) {
                    if (argument.getSort() == Type.OBJECT || argument.getSort() == Type.ARRAY) {
                        checkType(classes, argument, wrong, loader, node.name + "." + method.name);
                    }
                }
                Type returnType = Type.getReturnType(method.desc);
                if (returnType.getSort() == Type.OBJECT || returnType.getSort() == Type.ARRAY) {
                    checkType(classes, returnType, wrong, loader, node.name + "." + method.name);
                }
            }
        }
        assertTrue(subscribed >= 10, "only " + subscribed + " listeners found");
        assertEquals(Collections.emptySet(), wrong);
    }

    private static Map<String, ClassNode> modClasses() throws Exception {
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
        Map<String, ClassNode> classes = new HashMap<String, ClassNode>();
        for (Path file : files) {
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(file)).accept(node, ClassReader.SKIP_CODE);
            classes.put(node.name, node);
        }
        return classes;
    }

    private static List<MethodNode> subscribedMethods(ClassNode node) {
        java.util.List<MethodNode> found = new java.util.ArrayList<MethodNode>();
        if (node.methods == null) {
            return found;
        }
        for (Object each : node.methods) {
            MethodNode method = (MethodNode) each;
            if (method.visibleAnnotations == null) {
                continue;
            }
            for (Object annotation : method.visibleAnnotations) {
                if (((AnnotationNode) annotation).desc.equals("Lcpw/mods/fml/common/eventhandler/SubscribeEvent;")) {
                    found.add(method);
                    break;
                }
            }
        }
        return found;
    }

    private static void checkClassAndOuter(Map<String, ClassNode> classes, String internalName, Set<String> wrong,
        ClassLoader loader) {
        String current = internalName;
        while (current != null) {
            ClassNode node = classes.get(current);
            if (node != null) {
                if ((node.access & Opcodes.ACC_PUBLIC) == 0) {
                    wrong.add("class " + current + " is not public");
                }
                current = outerName(node);
                continue;
            }
            try {
                checkLoadedType(current.replace('/', '.'), wrong, loader, "outer class");
            } catch (Throwable ignored) {
                // A class outside the mod that cannot be loaded here is not this check's business.
            }
            break;
        }
    }

    private static String outerName(ClassNode node) {
        if (node.innerClasses != null) {
            for (Object each : node.innerClasses) {
                InnerClassNode inner = (InnerClassNode) each;
                if (inner.name.equals(node.name) && inner.outerName != null) {
                    return inner.outerName;
                }
            }
        }
        int split = node.name.lastIndexOf('$');
        return split > 0 ? node.name.substring(0, split) : null;
    }

    private static void checkType(Map<String, ClassNode> classes, Type type, Set<String> wrong, ClassLoader loader,
        String where) {
        String internalName = type.getSort() == Type.ARRAY ? type.getElementType().getInternalName()
            : type.getInternalName();
        if (internalName.startsWith("io/github/miguelsilvaporto/sccport/")) {
            checkClassAndOuter(classes, internalName, wrong, loader);
            return;
        }
        try {
            checkLoadedType(internalName.replace('/', '.'), wrong, loader, where);
        } catch (Throwable ignored) {
            // Vanilla/Forge types are always on the test class path; a missing optional mod type is skipped.
        }
    }

    private static void checkLoadedType(String className, Set<String> wrong, ClassLoader loader, String where) {
        Class<?> type;
        try {
            type = Class.forName(className, false, loader);
        } catch (ClassNotFoundException e) {
            return;
        }
        for (Class<?> current = type; current != null; current = current.getEnclosingClass()) {
            if (!Modifier.isPublic(current.getModifiers())) {
                wrong.add(current.getName() + " around " + where + " is not public");
            }
        }
    }
}
