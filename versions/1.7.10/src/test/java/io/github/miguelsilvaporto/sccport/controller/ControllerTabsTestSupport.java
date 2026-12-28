package io.github.miguelsilvaporto.sccport.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.window.TextFit;

/** Font widths close to the 1.7.10 bitmap font and language strings for controller layout tests. */
final class ControllerTabsTestSupport {

    private ControllerTabsTestSupport() {}

    static final class Font implements TextFit.Width {

        @Override
        public int of(String text) {
            if (text == null) {
                return 0;
            }
            int width = 0;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c == '\u00a7' && i + 1 < text.length()) {
                    i++;
                    continue;
                }
                if (c == ' ') {
                    width += 4;
                } else if ("il!.,:;|'`".indexOf(c) >= 0) {
                    width += 2;
                } else if (c == 'l' || c == '\u00ed') {
                    width += 3;
                } else if (c == 't' || c == 'I') {
                    width += 4;
                } else if (c == 'f' || c == 'k') {
                    width += 5;
                } else {
                    width += 6;
                }
            }
            return width;
        }
    }

    static final class Lang {

        private final Map<String, String> values = new HashMap<String, String>();

        Lang(String language) {
            Path file = moduleRoot().resolve("src/main/resources/assets/scc_unofficial/lang/" + language + ".lang");
            try {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    int at = line.indexOf('=');
                    if (at > 0 && !line.startsWith("#")) {
                        values.put(line.substring(0, at), line.substring(at + 1));
                    }
                }
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }

        Map<String, String> all() {
            return values;
        }

        String text(String key) {
            String value = values.get(key);
            if (value == null) {
                throw new AssertionError("Missing language key " + key);
            }
            return value;
        }

        String text(String key, Object... args) {
            String value = text(key);
            try {
                return String.format(Locale.ROOT, value, args);
            } catch (RuntimeException e) {
                String result = value;
                for (Object arg : args) {
                    int at = result.indexOf("%s");
                    if (at < 0) {
                        break;
                    }
                    result = result.substring(0, at) + arg + result.substring(at + 2);
                }
                return result;
            }
        }
    }

    static Path moduleRoot() {
        Path direct = Paths.get("")
            .toAbsolutePath();
        if (Files.isDirectory(direct.resolve("src/main/resources/assets"))) {
            return direct;
        }
        Path nested = direct.resolve("versions/1.7.10");
        if (Files.isDirectory(nested.resolve("src/main/resources/assets"))) {
            return nested;
        }
        throw new IllegalStateException("Cannot find module root from " + direct);
    }
}
