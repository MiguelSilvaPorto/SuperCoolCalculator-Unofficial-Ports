package io.github.miguelsilvaporto.sccport.lang;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import javax.imageio.ImageIO;

import io.github.miguelsilvaporto.sccport.window.TextFit;

/**
 * Widths of the real Minecraft 1.7.10 default font, computed with the same pixel scan and
 * {@code glyph_sizes.bin} rules as {@code FontRenderer.readFontTexture} and
 * {@code FontRenderer.getCharWidth}. The glyph mapping comes from {@link FontGlyphTest}.
 */
public final class GameFontWidths implements TextFit.Width {

    private static final GameFontWidths SHARED = new GameFontWidths();

    private final String mapping = FontGlyphTest.GAME_FONT_CHARS;
    private final int[] charWidth = new int[256];
    private final byte[] glyphWidth = new byte[65536];

    private GameFontWidths() {
        try {
            BufferedImage image = ImageIO.read(open("assets/minecraft/textures/font/ascii.png"));
            if (image == null) {
                throw new IllegalStateException("Minecraft ascii.png is not an image");
            }
            int width = image.getWidth();
            int height = image.getHeight();
            int[] pixels = new int[width * height];
            image.getRGB(0, 0, width, height, pixels, 0, width);
            int cellHeight = height / 16;
            int cellWidth = width / 16;
            int gap = 1;
            float scale = 8.0F / (float) cellWidth;
            for (int index = 0; index < 256; index++) {
                int column = index % 16;
                int row = index / 16;
                if (index == 32) {
                    charWidth[index] = 3 + gap;
                }
                int right = cellWidth - 1;
                while (true) {
                    if (right >= 0) {
                        int x = column * cellWidth + right;
                        boolean empty = true;
                        for (int y = 0; y < cellHeight && empty; y++) {
                            int pixel = pixels[(row * cellHeight + y) * width + x];
                            if ((pixel >>> 24 & 255) != 0) {
                                empty = false;
                            }
                        }
                        if (empty) {
                            --right;
                            continue;
                        }
                    }
                    ++right;
                    charWidth[index] = (int) (0.5D + (double) ((float) right * scale)) + gap;
                    break;
                }
            }
            byte[] sizes = readBytes("assets/minecraft/font/glyph_sizes.bin", 65536);
            System.arraycopy(sizes, 0, glyphWidth, 0, Math.min(sizes.length, glyphWidth.length));
        } catch (IOException e) {
            throw new IllegalStateException("Could not read the Minecraft font resources", e);
        }
    }

    public static GameFontWidths shared() {
        return SHARED;
    }

    private static InputStream open(String resource) throws IOException {
        ClassLoader loader = GameFontWidths.class.getClassLoader();
        InputStream stream = loader == null ? null : loader.getResourceAsStream(resource);
        if (stream != null) {
            return stream;
        }
        stream = GameFontWidths.class.getResourceAsStream("/" + resource);
        if (stream != null) {
            return stream;
        }
        Path[] guesses = { Paths.get("build/resources/patchedMc", resource),
            Paths.get("versions/1.7.10/build/resources/patchedMc", resource) };
        for (Path guess : guesses) {
            if (Files.isReadable(guess)) {
                return Files.newInputStream(guess);
            }
        }
        throw new IOException("Resource not found: " + resource);
    }

    private static byte[] readBytes(String resource, int expected) throws IOException {
        InputStream stream = open(resource);
        try {
            byte[] buffer = new byte[expected];
            int at = 0;
            while (at < buffer.length) {
                int read = stream.read(buffer, at, buffer.length - at);
                if (read < 0) {
                    break;
                }
                at += read;
            }
            if (at == buffer.length) {
                return buffer;
            }
            byte[] shortBuffer = new byte[at];
            System.arraycopy(buffer, 0, shortBuffer, 0, at);
            return shortBuffer;
        } finally {
            stream.close();
        }
    }

    public int charWidth(char c) {
        if (c == '\u00a7') {
            return -1;
        }
        if (c == ' ') {
            return 4;
        }
        int mapped = mapping.indexOf(c);
        if (c > 0 && mapped != -1) {
            return charWidth[mapped];
        }
        int cIndex = c;
        if (cIndex >= 0 && cIndex < glyphWidth.length && glyphWidth[cIndex] != 0) {
            int left = glyphWidth[cIndex] >>> 4;
            int right = glyphWidth[cIndex] & 15;
            if (right > 7) {
                right = 15;
                left = 0;
            }
            ++right;
            return (right - left) / 2 + 1;
        }
        return 0;
    }

    @Override
    public int of(String text) {
        if (text == null) {
            return 0;
        }
        int width = 0;
        boolean bold = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            int part = charWidth(c);
            if (part < 0 && i < text.length() - 1) {
                ++i;
                c = text.charAt(i);
                if (c != 'l' && c != 'L') {
                    if (c == 'r' || c == 'R') {
                        bold = false;
                    }
                } else {
                    bold = true;
                }
                part = 0;
            }
            width += part;
            if (bold && part > 0) {
                ++width;
            }
        }
        return width;
    }
}
