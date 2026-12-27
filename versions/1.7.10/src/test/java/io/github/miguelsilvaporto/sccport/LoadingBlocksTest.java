package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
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
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A tile entity that asks the world for a block while its own chunk is being loaded makes the world load that chunk
 * again, without end: the server cannot start any more. It has to ask World.blockExists first.
 */
class LoadingBlocksTest {

    private static final String OURS = "io/github/miguelsilvaporto/sccport/";
    private static final String TILE = "net/minecraft/tileentity/TileEntity";
    private static final List<String> LOADING = Arrays
        .asList("validate", "readFromNBT", "setWorldObj", "onChunkUnload");
    private static final Set<String> ASKS = new HashSet<String>(
        Arrays.asList(
            "getBlock",
            "getBlockMetadata",
            "getTileEntity",
            "isAirBlock",
            "setBlock",
            "setBlockMetadataWithNotify",
            "isBlockIndirectlyGettingPowered",
            "getChunkFromBlockCoords",
            "getChunkFromChunkCoords",
            "notifyBlocksOfNeighborChange"));
    private final Map<String, ClassNode> classes = new HashMap<String, ClassNode>();

    @Test
    void loadingATileEntityNeverAsksForItsOwnChunk() throws IOException, URISyntaxException {
        Path root = Paths.get(
            SccPort.class.getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
        List<Path> files;
        try (Stream<Path> all = Files.walk(root.resolve(OURS))) {
            files = all.filter(
                file -> file.toString()
                    .endsWith(".class"))
                .collect(Collectors.toList());
        }
        for (Path file : files) {
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(file)).accept(node, 0);
            classes.put(node.name, node);
        }
        Set<String> found = new TreeSet<String>();
        int tiles = 0;
        for (ClassNode node : classes.values()) {
            if (isTile(node)) {
                tiles++;
                for (String name : LOADING) {
                    for (ClassNode at = node; at != null; at = classes.get(at.superName)) {
                        for (Object each : at.methods) {
                            if (((MethodNode) each).name.equals(name)) {
                                walk(node, at, (MethodNode) each, false, new HashSet<String>(), found);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(tiles >= 6, "only " + tiles + " tile entities found");
        assertEquals(Collections.emptySet(), found);
    }

    private boolean isTile(ClassNode node) {
        for (ClassNode at = node; at != null; at = classes.get(at.superName)) {
            if (TILE.equals(at.superName)) {
                return true;
            }
        }
        return false;
    }

    /** Follows the calls inside the tile entity in the order of the code; returns whether blockExists was asked. */
    private boolean walk(ClassNode self, ClassNode owner, MethodNode method, boolean asked, Set<String> path,
        Set<String> found) {
        if (!path.add(owner.name + method.name + method.desc)) {
            return asked;
        }
        for (AbstractInsnNode step = method.instructions.getFirst(); step != null; step = step.getNext()) {
            if (!(step instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) step;
            if (call.owner.equals("net/minecraft/world/World")) {
                if (call.name.equals("blockExists")) {
                    asked = true;
                } else if (ASKS.contains(call.name) && !asked) {
                    found.add(owner.name.substring(OURS.length()) + "." + method.name + " calls World." + call.name);
                }
            } else if (isPartOf(self, call.owner)) {
                ClassNode at = call.getOpcode() == org.objectweb.asm.Opcodes.INVOKESPECIAL ? classes.get(call.owner)
                    : self;
                for (; at != null; at = classes.get(at.superName)) {
                    MethodNode target = null;
                    for (Object each : at.methods) {
                        MethodNode candidate = (MethodNode) each;
                        if (candidate.name.equals(call.name) && candidate.desc.equals(call.desc)) {
                            target = candidate;
                        }
                    }
                    if (target != null) {
                        walk(self, at, target, asked, path, found);
                        break;
                    }
                }
            }
        }
        path.remove(owner.name + method.name + method.desc);
        return asked;
    }

    private boolean isPartOf(ClassNode self, String name) {
        for (ClassNode at = self; at != null; at = classes.get(at.superName)) {
            if (at.name.equals(name)) {
                return true;
            }
        }
        return false;
    }
}
