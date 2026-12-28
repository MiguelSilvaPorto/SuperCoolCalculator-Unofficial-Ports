/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Common proxy of the SCC Manual package; never loads client classes.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.guide;

/** Server (and common) proxy of the guide package; never loads client classes. */
public class GuideCommonProxy {

    public void preInit() {}

    /** Client-only screen opening; a no-op on a dedicated server. */
    public void openGuide(String chapter, String head) {}
}
