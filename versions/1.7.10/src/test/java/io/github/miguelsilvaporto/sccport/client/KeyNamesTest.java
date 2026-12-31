package io.github.miguelsilvaporto.sccport.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class KeyNamesTest {

    @Test
    void punctuationKeysShowTheirCharacterInsteadOfLwjglNames() {
        assertEquals("]", KeyNames.displayName("RBRACKET"));
        assertEquals("[", KeyNames.displayName("LBRACKET"));
        assertEquals("\\", KeyNames.displayName("BACKSLASH"));
        assertEquals("/", KeyNames.displayName("SLASH"));
        assertEquals(";", KeyNames.displayName("SEMICOLON"));
        assertEquals("'", KeyNames.displayName("APOSTROPHE"));
        assertEquals("`", KeyNames.displayName("GRAVE"));
        assertEquals(",", KeyNames.displayName("COMMA"));
        assertEquals(".", KeyNames.displayName("PERIOD"));
        assertEquals("-", KeyNames.displayName("MINUS"));
        assertEquals("=", KeyNames.displayName("EQUALS"));
    }

    @Test
    void ordinaryKeyNamesAndMissingNamesStayReadable() {
        assertEquals("G", KeyNames.displayName("G"));
        assertEquals("F5", KeyNames.displayName("F5"));
        assertEquals("", KeyNames.displayName(null));
    }
}
