package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Every effect and module listed to the player must be wired to code outside its enum. Removing
 * the last use of a constant makes this test fail instead of shipping a dead entry.
 */
class GearUsageTest {

    private static final Path SOURCE_ROOT = Paths.get("src/main/java");

    private static List<Path> sourceFiles() throws IOException {
        assertTrue(Files.isDirectory(SOURCE_ROOT), "source root exists: " + SOURCE_ROOT.toAbsolutePath());
        try (Stream<Path> stream = Files.walk(SOURCE_ROOT)) {
            return stream.filter(
                path -> path.toString()
                    .endsWith(".java"))
                .collect(Collectors.toList());
        }
    }

    private static String stripCommentsAndStrings(String source) {
        StringBuilder out = new StringBuilder(source.length());
        int length = source.length();
        for (int i = 0; i < length; i++) {
            char c = source.charAt(i);
            if (c == '/' && i + 1 < length && source.charAt(i + 1) == '/') {
                i += 2;
                while (i < length && source.charAt(i) != '\n') {
                    i++;
                }
                if (i < length) {
                    out.append('\n');
                }
            } else if (c == '/' && i + 1 < length && source.charAt(i + 1) == '*') {
                i += 2;
                while (i + 1 < length && !(source.charAt(i) == '*' && source.charAt(i + 1) == '/')) {
                    i++;
                }
                i++;
                out.append(' ');
            } else if (c == '"' || c == '\'') {
                char quote = c;
                i++;
                while (i < length) {
                    char d = source.charAt(i);
                    if (d == '\\') {
                        i += 2;
                        continue;
                    }
                    if (d == quote) {
                        break;
                    }
                    i++;
                }
                out.append(' ');
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static List<String> unusedNames(String enumName, String declarationFile, String[] names)
        throws IOException {
        List<String> combined = new ArrayList<String>();
        for (Path file : sourceFiles()) {
            if (file.getFileName()
                .toString()
                .equals(declarationFile)) {
                continue;
            }
            combined.add(stripCommentsAndStrings(new String(Files.readAllBytes(file), StandardCharsets.UTF_8)));
        }
        String all = combined.toString();
        List<String> unused = new ArrayList<String>();
        for (String name : names) {
            Pattern pattern = Pattern
                .compile("\\b" + Pattern.quote(enumName) + "\\s*\\.\\s*" + Pattern.quote(name) + "\\b");
            if (!pattern.matcher(all)
                .find()) {
                unused.add(name);
            }
        }
        return unused;
    }

    @Test
    void everyGearEffectIsUsedOutsideItsEnum() throws IOException {
        GearEffect[] effects = GearEffect.values();
        String[] names = new String[effects.length];
        for (int i = 0; i < effects.length; i++) {
            names[i] = effects[i].name();
        }
        List<String> unused = unusedNames("GearEffect", "GearEffect.java", names);
        assertEquals(new ArrayList<String>(), unused, "gear effects with no runtime use: " + unused);
    }

    @Test
    void everyStellarModuleIsUsedOutsideItsEnum() throws IOException {
        StellarModule[] modules = StellarModule.values();
        String[] names = new String[modules.length];
        for (int i = 0; i < modules.length; i++) {
            names[i] = modules[i].name();
        }
        List<String> unused = unusedNames("StellarModule", "StellarModule.java", names);
        assertEquals(new ArrayList<String>(), unused, "stellar modules with no runtime use: " + unused);
    }
}
