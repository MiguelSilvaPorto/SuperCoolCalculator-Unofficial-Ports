package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** From play: a message on a channel that does not know it is thrown away without a word. */
class MessageChannelTest {

    private static final Pattern KNOWN = Pattern
        .compile("([\\w.]+)\\s*\\.registerMessage\\(\\s*[\\w.]+\\.class,\\s*([\\w.]+)\\.class");
    private static final Pattern SENT = Pattern.compile(
        "SccPort\\.network\\s*\\.sendTo\\w*\\(\\s*(?:new\\s+)?(?:[a-z]\\w*\\.)*([A-Z]\\w*Message)\\b");

    @Test
    void theMainChannelKnowsEveryMessageSentOnIt() throws IOException {
        List<Path> files;
        try (Stream<Path> all = Files.walk(Paths.get("src/main/java"))) {
            files = all.filter(
                path -> path.toString()
                    .endsWith(".java"))
                .collect(Collectors.toList());
        }
        Set<String> known = new HashSet<String>();
        List<String> sent = new ArrayList<String>();
        for (Path file : files) {
            String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            Matcher matcher = KNOWN.matcher(text);
            while (matcher.find()) {
                String channel = matcher.group(1);
                if (channel.equals("SccPort.network") || channel.equals("network") && file.endsWith("SccPort.java")) {
                    known.add(
                        matcher.group(2)
                            .substring(
                                matcher.group(2)
                                    .lastIndexOf('.') + 1));
                }
            }
            matcher = SENT.matcher(text);
            while (matcher.find()) {
                sent.add(matcher.group(1) + " in " + file.getFileName());
            }
        }
        assertTrue(known.size() > 10 && sent.size() > 3, known.size() + " known, " + sent.size() + " sent");
        sent.removeIf(each -> known.contains(each.substring(0, each.indexOf(' '))));
        assertEquals(Collections.<String>emptyList(), sent);
    }
}
