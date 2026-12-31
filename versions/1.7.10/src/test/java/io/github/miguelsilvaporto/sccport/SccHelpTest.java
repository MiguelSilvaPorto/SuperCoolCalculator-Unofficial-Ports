package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;

import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

import org.junit.jupiter.api.Test;

class SccHelpTest {

    @Test
    void everyWordHasHelpInBothLanguages() throws Exception {
        for (String language : new String[] { "en_US", "pt_BR" }) {
            Properties texts = new Properties();
            try (InputStream in = getClass().getResourceAsStream("/assets/scc_unofficial/lang/" + language + ".lang");
                InputStream processing = getClass()
                    .getResourceAsStream("/assets/scc_processing/lang/" + language + ".lang")) {
                texts.load(new InputStreamReader(in, StandardCharsets.UTF_8));
                texts.load(new InputStreamReader(processing, StandardCharsets.UTF_8));
            }
            try (InputStream in = getClass().getResourceAsStream("/assets/scc_guide/lang/" + language + ".lang")) {
                texts.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
            assertEquals("SCC - Super Cool Calculator", texts.getProperty("itemGroup.scc_unofficial"));
            check(SccHelp.lines(null, true), texts);
            check(SccHelp.lines(null, false), texts);
            check(SccHelp.lines("settings", true), texts);
            for (String word : SccHelp.suggestions(true)) {
                check(SccHelp.lines(word, true), texts);
            }
        }
    }

    @Test
    void playersSeeOnlyWhatTheyMayUse() {
        assertEquals(6, SccHelp.suggestions(false).length);
        assertEquals(
            8,
            SccHelp.lines(null, false)
                .size());
        assertEquals(
            "scc.help.unknown",
            ((ChatComponentTranslation) SccHelp.lines("power", false)
                .get(0)).getKey());
        assertEquals("/scc power ", SccHelp.fill(SccHelp.TOPICS[2]));
        assertEquals("/scc profile ", SccHelp.fill(SccHelp.TOPICS[SccHelp.TOPICS.length - 1]));
        for (String word : new String[] { "trust", "untrust", "rights" }) {
            assertEquals(
                "scc.help.head",
                ((ChatComponentTranslation) SccHelp.lines(word, false)
                    .get(0)).getKey(),
                word);
        }
    }

    private static void check(List<IChatComponent> lines, Properties texts) {
        assertTrue(!lines.isEmpty());
        for (IChatComponent line : lines) {
            check(line, texts);
        }
    }

    private static void check(IChatComponent component, Properties texts) {
        if (component instanceof ChatComponentTranslation) {
            String key = ((ChatComponentTranslation) component).getKey();
            assertTrue(texts.containsKey(key), key);
        }
        for (Object sibling : component.getSiblings()) {
            check((IChatComponent) sibling, texts);
        }
    }
}
