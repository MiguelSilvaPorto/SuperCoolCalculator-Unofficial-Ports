package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.C17PacketCustomPayload;
import net.minecraft.network.play.server.S3FPacketCustomPayload;

import org.junit.jupiter.api.Test;

import io.netty.buffer.Unpooled;

/**
 * Minecraft 1.7.10 reads at most 20 characters of a channel name and throws the player out otherwise. A single player
 * world hands packets over without writing them, so only a real server shows it.
 */
class ChannelNameTest {

    private static final Path SOURCES = Paths.get("src/main/java");
    private static final Pattern CHANNEL = Pattern
        .compile("(?:newSimpleChannel|newEventDrivenChannel|newChannel)\\(\\s*([^)]+?)\\s*\\)");

    @Test
    void everyChannelNamePassesThroughTheGamesOwnPackets() throws IOException {
        Set<String> names = new HashSet<String>();
        int found = 0;
        for (Path file : javaFiles()) {
            String source = read(file);
            Matcher matcher = CHANNEL.matcher(source);
            while (matcher.find()) {
                String name = resolve(matcher.group(1), source);
                found++;
                assertTrue(name.length() <= 20, "channel name has more than 20 letters: " + name);
                assertTrue(names.add(name), "two channels with the name " + name);
                sendBothWays(name);
            }
        }
        assertTrue(found >= 15, "only " + found + " channels found, the search is broken");
    }

    @Test
    void theGameRefusesTheNameThatThrewPlayersOut() {
        assertThrows(IOException.class, () -> sendBothWays("scc_unofficial_sparks"));
    }

    private static void sendBothWays(String name) throws IOException {
        PacketBuffer down = new PacketBuffer(Unpooled.buffer());
        new S3FPacketCustomPayload(name, new byte[] { 1 }).writePacketData(down);
        S3FPacketCustomPayload atClient = new S3FPacketCustomPayload();
        atClient.readPacketData(down);
        assertEquals(name, atClient.func_149169_c());
        PacketBuffer up = new PacketBuffer(Unpooled.buffer());
        new C17PacketCustomPayload(name, new byte[] { 1 }).writePacketData(up);
        C17PacketCustomPayload atServer = new C17PacketCustomPayload();
        atServer.readPacketData(up);
        assertEquals(name, atServer.func_149559_c());
    }

    /** A literal, a constant of the same file or {@code SomeClass.CONSTANT}. */
    private static String resolve(String expression, String source) throws IOException {
        if (expression.startsWith("\"")) {
            return expression.substring(1, expression.length() - 1);
        }
        String constant = expression;
        String text = source;
        int dot = expression.lastIndexOf('.');
        if (dot > 0) {
            constant = expression.substring(dot + 1);
            String owner = expression.substring(0, dot) + ".java";
            for (Path file : javaFiles()) {
                if (file.getFileName()
                    .toString()
                    .equals(owner)) {
                    text = read(file);
                }
            }
        }
        Matcher matcher = Pattern.compile("String " + constant + "\\s*=\\s*\"([^\"]+)\"")
            .matcher(text);
        assertTrue(matcher.find(), "cannot read the channel name " + expression);
        return matcher.group(1);
    }

    private static List<Path> javaFiles() throws IOException {
        try (Stream<Path> files = Files.walk(SOURCES)) {
            return files.filter(
                file -> file.toString()
                    .endsWith(".java"))
                .collect(Collectors.toList());
        }
    }

    private static String read(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }
}
