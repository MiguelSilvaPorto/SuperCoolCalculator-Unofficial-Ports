package io.github.miguelsilvaporto.sccport.sky;

/** Pure decision rules for installing the client sky handler on a dimension's WorldProvider. */
public final class SkyInstallPolicy {

    private SkyInstallPolicy() {}

    /**
     * True only when the sky has not failed, the dimension is enabled in the client config and the provider does
     * not already have a sky renderer of its own.
     */
    public static boolean canInstall(boolean failed, SkySettings settings, int dimensionId,
        boolean hasExistingRenderer) {
        if (failed || settings == null || hasExistingRenderer) {
            return false;
        }
        return settings.isEnabledFor(dimensionId);
    }
}
