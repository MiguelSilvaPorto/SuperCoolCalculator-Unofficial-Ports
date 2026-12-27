package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Building the mod renames the methods of Minecraft. When an interface of ours has a method with the same name and a
 * class inherits both, only one of them is renamed and calls through our interface fail, but only in the built mod.
 */
class RenamedMethodsTest {

    private static final String OURS = "io/github/miguelsilvaporto/sccport/";
    private final Map<String, ClassNode> seen = new HashMap<String, ClassNode>();

    @Test
    void ourInterfacesNeverShareAMethodWithMinecraft() throws IOException, URISyntaxException {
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
        Set<String> clashes = new TreeSet<String>();
        int withMinecraft = 0;
        for (Path file : files) {
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(file)).accept(node, ClassReader.SKIP_CODE);
            Set<String> ours = new HashSet<String>();
            Set<String> minecraft = new HashSet<String>();
            collect(node, ours, minecraft, new HashSet<String>());
            if (!minecraft.isEmpty()) {
                withMinecraft++;
            }
            ours.retainAll(minecraft);
            for (String method : ours) {
                clashes.add(node.name.substring(OURS.length()) + "." + method);
            }
        }
        assertTrue(withMinecraft > 20, "only " + withMinecraft + " classes build on Minecraft");
        assertEquals(new ArrayList<String>(), new ArrayList<String>(clashes));
    }

    private void collect(ClassNode node, Set<String> ours, Set<String> minecraft, Set<String> done) {
        if (node == null || !done.add(node.name)) {
            return;
        }
        boolean mine = node.name.startsWith(OURS);
        boolean game = node.name.startsWith("net/minecraft/");
        if (game || mine && (node.access & Opcodes.ACC_INTERFACE) != 0) {
            for (Object each : node.methods) {
                MethodNode method = (MethodNode) each;
                if (!method.name.startsWith("<")
                    && (method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC)) == 0) {
                    (game ? minecraft : ours).add(method.name + method.desc);
                }
            }
        }
        collect(load(node.superName), ours, minecraft, done);
        for (Object each : node.interfaces) {
            collect(load((String) each), ours, minecraft, done);
        }
    }

    private ClassNode load(String name) {
        if (name == null || name.startsWith("java/")) {
            return null;
        }
        if (!seen.containsKey(name)) {
            ClassNode node = null;
            try (java.io.InputStream in = SccPort.class.getClassLoader()
                .getResourceAsStream(name + ".class")) {
                if (in != null) {
                    node = new ClassNode();
                    new ClassReader(in).accept(node, ClassReader.SKIP_CODE);
                }
            } catch (IOException e) {
                throw new IllegalStateException(name, e);
            }
            seen.put(name, node);
        }
        return seen.get(name);
    }
}
