package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class WindowSizeLangTest {

    private static final String[] KEYS = new String[] { "scc.gui.window.size", "scc.gui.terminal.bar.scale",
        "scc.gui.terminal.bar.scale.auto", "scc.gui.terminal.bar.scale.tip" };

    @Test
    void windowSizeTextsExistInBothLanguagesWithTheOriginalPlaceholders() throws Exception {
        String english = resource("assets/scc_window/lang/en_US.lang");
        String portuguese = resource("assets/scc_window/lang/pt_BR.lang");
        for (String key : KEYS) {
            String en = value(english, key);
            String pt = value(portuguese, key);
            assertNotNull(en, "missing English text " + key);
            assertNotNull(pt, "missing Portuguese text " + key);
            assertFalse(
                en.trim()
                    .isEmpty(),
                "empty English text " + key);
            assertFalse(
                pt.trim()
                    .isEmpty(),
                "empty Portuguese text " + key);
            assertEquals(placeholders(en), placeholders(pt), "placeholder count differs for " + key);
        }
        assertEquals("Drag to resize  (GUI scale %s of %s)", value(english, "scc.gui.window.size"));
        assertEquals(
            "Arraste para redimensionar  (escala da interface %s de %s)",
            value(portuguese, "scc.gui.window.size"));
        assertEquals("Window scale", value(english, "scc.gui.terminal.bar.scale"));
        assertEquals("Escala da janela", value(portuguese, "scc.gui.terminal.bar.scale"));
        assertEquals("As set", value(english, "scc.gui.terminal.bar.scale.auto"));
        assertEquals("Como definido", value(portuguese, "scc.gui.terminal.bar.scale.auto"));
    }

    private static int placeholders(String text) {
        int count = 0;
        for (int i = 0; i + 1 < text.length(); i++) {
            if (text.charAt(i) == '%' && text.charAt(i + 1) == 's') {
                count++;
            }
        }
        return count;
    }

    private static String value(String file, String key) {
        for (String line : file.replace("\r\n", "\n")
            .split("\n")) {
            if (line.startsWith(key + "=")) {
                return line.substring(key.length() + 1);
            }
        }
        return null;
    }

    private static String resource(String path) throws Exception {
        ClassLoader loader = WindowSizeLangTest.class.getClassLoader();
        InputStream stream = loader.getResourceAsStream(path);
        assertNotNull(stream, "missing resource " + path);
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[1024];
            int read;
            while ((read = stream.read(buffer)) >= 0) {
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            stream.close();
        }
    }
}
