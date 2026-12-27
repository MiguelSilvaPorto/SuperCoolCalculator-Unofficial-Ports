package io.github.miguelsilvaporto.sccport.gear;

/**
 * Flight state decision adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * ExoEvents.flight. The port remembers only flight that it granted itself ("scc_exo_flight"),
 * so flight from creative mode or another mod is never taken away.
 */
public final class ExoFlight {

    public static final class Plan {

        public final boolean grantAbility;
        public final boolean setFlag;
        public final boolean clearFlag;
        public final boolean revokeAbility;
        public final boolean charge;

        Plan(boolean grantAbility, boolean setFlag, boolean clearFlag, boolean revokeAbility, boolean charge) {
            this.grantAbility = grantAbility;
            this.setFlag = setFlag;
            this.clearFlag = clearFlag;
            this.revokeAbility = revokeAbility;
            this.charge = charge;
        }
    }

    private ExoFlight() {}

    /** Full Singularity set, active Flight effect and at least 50 FE in the chestplate. */
    public static boolean canFly(boolean fullSet, boolean activeFlight, boolean hasEnergy) {
        return fullSet && activeFlight && hasEnergy;
    }

    public static Plan plan(boolean canFly, boolean creative, boolean currentlyAllowed, boolean flying,
        boolean ourFlag) {
        boolean grant = false;
        boolean setFlag = false;
        boolean clearFlag = false;
        boolean revoke = false;
        boolean charge = false;
        if (canFly) {
            if (!currentlyAllowed) {
                grant = true;
                setFlag = true;
            } else if (ourFlag) {
                setFlag = true;
            }
            if (flying) {
                charge = true;
            }
        } else if (ourFlag) {
            clearFlag = true;
            if (!creative) {
                revoke = true;
            }
        }
        return new Plan(grant, setFlag, clearFlag, revoke, charge);
    }
}
