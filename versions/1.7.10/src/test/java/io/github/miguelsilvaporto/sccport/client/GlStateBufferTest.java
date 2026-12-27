package io.github.miguelsilvaporto.sccport.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** LWJGL 2 stops the game when a buffer given to glGetFloat or glGetInteger has room for fewer than 16 values. */
class GlStateBufferTest {

    private static final Pattern BUFFER = Pattern.compile("create(?:Direct)?(?:Float|Int|Double)Buffer\\((\\d+)\\)");

    @Test
    void buffersForTheGraphicsStateHaveRoomForSixteenValues() throws Exception {
        List<Path> files;
        try (Stream<Path> walk = Files.walk(Paths.get("src/main/java"))) {
            files = walk.filter(
                path -> path.toString()
                    .endsWith(".java"))
                .collect(Collectors.toList());
        }
        List<String> small = new ArrayList<String>();
        int seen = 0;
        for (Path file : files) {
            String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            Matcher matcher = BUFFER.matcher(text);
            while (matcher.find()) {
                seen++;
                if (Integer.parseInt(matcher.group(1)) < 16) {
                    small.add(file.getFileName() + ": " + matcher.group());
                }
            }
        }
        assertTrue(seen > 0, "no buffer found, is the source folder right?");
        assertEquals(Collections.emptyList(), small);
    }
}
