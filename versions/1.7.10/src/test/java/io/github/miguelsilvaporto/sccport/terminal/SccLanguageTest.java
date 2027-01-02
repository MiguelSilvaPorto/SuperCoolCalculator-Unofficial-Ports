package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.util.Arrays;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

class SccLanguageTest {

    /** A new part of the mod brings its own folder of texts; it must not stay in the game's language. */
    @Test
    void everyFolderOfTextsIsSwitched() {
        TreeSet<String> folders = new TreeSet<String>();
        for (File domain : new File("src/main/resources/assets").listFiles()) {
            if (new File(domain, "lang/en_US.lang").isFile()) {
                folders.add(domain.getName());
            }
        }
        assertEquals(folders, new TreeSet<String>(Arrays.asList(SccLanguageTexts.DOMAINS)));
    }

    @Test
    void theChosenLanguageIsReadWithItsAccents() {
        assertEquals(
            "Idioma do SCC",
            SccLanguageTexts.load("pt_BR")
                .get("scc.settings.sccLanguage"));
        assertEquals(
            "Português",
            SccLanguageTexts.load("en_US")
                .get("scc.settings.sccLanguage.pt_BR"));
    }

    @Test
    void anUnknownChoiceIsTheLanguageOfTheGame() {
        TerminalPreferences preferences = new TerminalPreferences();
        preferences.setSccLanguage("xx_XX");
        assertEquals("game", preferences.getSccLanguage());
    }
}
