package io.github.miguelsilvaporto.sccport.controller;

/**
 * Narrow world seam for running an upgrade: live probe of one planned site and the actual block
 * replacement. The adapter resolves the site key (position + optional bus side) in the world.
 */
public interface UpgradeWorld {

    enum Presence {
        PRESENT,
        MISSING,
        UNLOADED
    }

    enum SwapResult {
        /** Block really changed to the next tier. Only this result consumes the stone. */
        CHANGED,
        /** Block is gone (broken, replaced, unloaded). */
        VANISHED,
        UNLOADED,
        /** Block is still there but refused or the replacement role failed. */
        REFUSED
    }

    final class SiteState {

        private final Presence presence;
        private final ControllerTier tier;

        private SiteState(Presence presence, ControllerTier tier) {
            this.presence = presence;
            this.tier = tier;
        }

        public static SiteState present(ControllerTier tier) {
            return new SiteState(Presence.PRESENT, tier);
        }

        public static SiteState missing() {
            return new SiteState(Presence.MISSING, null);
        }

        public static SiteState unloaded() {
            return new SiteState(Presence.UNLOADED, null);
        }

        public Presence presence() {
            return presence;
        }

        public ControllerTier tier() {
            return tier;
        }
    }

    SiteState probe(UpgradeSite site);

    /** Tries to raise the block/part to {@code to} (one tier step). Never lies about success. */
    SwapResult tryUpgrade(UpgradeSite site, ControllerTier to);
}
