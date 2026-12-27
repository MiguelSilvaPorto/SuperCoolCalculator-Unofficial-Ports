package io.github.miguelsilvaporto.sccport.breaking;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Fields and methods of Minecraft have other names in a real game than in this project. Looking one up by its
 * readable name works in every test and fails for every player, as the Breaking Calculator did.
 */
class BreakingRealNamesTest {

    private static final Pattern LOOKUP = Pattern
        .compile("(\\w+)\\s*\\.class\\s*\\.get(?:Declared)?(?:Field|Method)\\(\\s*\"([^\"]+)\"");

    @Test
    void noMinecraftMemberIsLookedUpByItsReadableName() throws IOException {
        List<String> wrong = new ArrayList<String>();
        List<Path> files;
        try (Stream<Path> walk = Files.walk(Paths.get("src/main/java"))) {
            files = walk.filter(
                path -> path.toString()
                    .endsWith(".java"))
                .collect(Collectors.toList());
        }
        assertTrue(files.size() > 500, "the sources were found");
        for (Path file : files) {
            String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            Matcher found = LOOKUP.matcher(text);
            while (found.find()) {
                boolean minecraft = Pattern.compile("import net\\.minecraft\\.[\\w.]*\\b" + found.group(1) + ";")
                    .matcher(text)
                    .find();
                if (minecraft && !found.group(2)
                    .startsWith("field_")
                    && !found.group(2)
                        .startsWith("func_")) {
                    wrong.add(file.getFileName() + ": " + found.group(1) + "." + found.group(2));
                }
            }
        }
        assertTrue(wrong.isEmpty(), "names that do not exist in a real game: " + wrong);
    }
}
