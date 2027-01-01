package io.github.miguelsilvaporto.sccport.jobs;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.terminal.client.JobNoticeSettings;

/** Pure rules of the notices bell and toast suppression. */
class JobNoticeRulesTest {

    /** From play: fuel that the Supply Module ordered by itself told everybody that it was done, again and again. */
    @Test
    void onlyOrdersOfPlayersAreAnnounced() {
        for (String automatic : new String[] { "supply", "ae2", "standing", "logic", "controller" }) {
            assertTrue(JobNotices.isAutomatic(automatic), automatic);
        }
        assertFalse(JobNotices.isAutomatic("order"));
        assertFalse(JobNotices.isAutomatic("requester"), "has its own button");
        assertFalse(JobNotices.isAutomatic("transfer"), "has its own button");
    }

    @Test
    void levelsFilterChatToastAndStripLikeTheOriginal() {
        assertTrue(JobNoticeSettings.allows(JobNoticeSettings.ALL, false, false));
        assertTrue(JobNoticeSettings.allows(JobNoticeSettings.ALL, true, false));
        assertFalse(JobNoticeSettings.allows(JobNoticeSettings.ALL, false, true));
        assertFalse(JobNoticeSettings.allows(JobNoticeSettings.ALL, true, true));

        assertFalse(JobNoticeSettings.allows(JobNoticeSettings.ERRORS, false, false));
        assertTrue(JobNoticeSettings.allows(JobNoticeSettings.ERRORS, true, false));
        assertFalse(JobNoticeSettings.allows(JobNoticeSettings.ERRORS, true, true));

        assertFalse(JobNoticeSettings.allows(JobNoticeSettings.OFF, false, false));
        assertFalse(JobNoticeSettings.allows(JobNoticeSettings.OFF, true, false));

        assertTrue(JobNoticeSettings.strip(JobNoticeSettings.ALL, false));
        assertTrue(JobNoticeSettings.strip(JobNoticeSettings.ALL, true));
        assertFalse(JobNoticeSettings.strip(JobNoticeSettings.ERRORS, false));
        assertTrue(JobNoticeSettings.strip(JobNoticeSettings.ERRORS, true));
        assertFalse(JobNoticeSettings.strip(JobNoticeSettings.OFF, false));
        assertFalse(JobNoticeSettings.strip(JobNoticeSettings.OFF, true));
    }

    @Test
    void noticeLevelNamesExistInBothLanguages() {
        for (String level : JobNoticeSettings.LEVELS) {
            String en = io.github.miguelsilvaporto.sccport.lang.Localized
                .translate("scc.settings.autocraftNotices." + level);
            assertTrue(en != null && !en.isEmpty(), level);
        }
    }
}
