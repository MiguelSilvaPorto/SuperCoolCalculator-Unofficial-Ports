package io.github.miguelsilvaporto.sccport.crafter;

/** Metadata bits shared by the crafter blocks (1.7.10 replaces block states with metadata). */
public final class CrafterMeta {

    public static final int ACTIVE = 1;
    public static final int FORMED = 2;

    private CrafterMeta() {}

    public static boolean active(int metadata) {
        return (metadata & ACTIVE) != 0;
    }

    public static boolean formed(int metadata) {
        return (metadata & FORMED) != 0;
    }
}
