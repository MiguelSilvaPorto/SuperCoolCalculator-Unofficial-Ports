package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class NeiSearchLinkTest {

    @Test
    void onlyWhatIsTypedInNeiComesBack() {
        NeiSearchLink link = new NeiSearchLink();
        assertNull(link.heard("left from before"), "opening the window takes nothing over");
        assertNull(link.heard("left from before"));
        assertEquals("iron", link.heard("iron"));
        assertNull(link.heard("iron"));
        link.sent("gold");
        assertNull(link.heard("gold"), "the terminal's own text does not come back");
        assertEquals("", link.heard(""), "clearing counts as well");
        assertNull(link.heard(null));
    }
}
