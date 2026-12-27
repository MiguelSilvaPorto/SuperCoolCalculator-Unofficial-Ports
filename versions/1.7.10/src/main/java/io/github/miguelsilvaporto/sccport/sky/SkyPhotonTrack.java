package io.github.miguelsilvaporto.sccport.sky;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Active photon harvesters of the running server, used for the sky sharing rule of the original
 * {@code Photons.track/share}: within photonRange + reach, a harvester behind a strictly better
 * raw rate (tie: lower block position) loses half of its output per harvester ahead.
 */
public final class SkyPhotonTrack {

    private static final Set<SkyHarvesterCore> ACTIVE = Collections
        .newSetFromMap(new IdentityHashMap<SkyHarvesterCore, Boolean>());

    private SkyPhotonTrack() {}

    public static synchronized void track(SkyHarvesterCore core, boolean active) {
        if (core == null) {
            return;
        }
        if (active && core.photonRaw() > 0.0D) {
            ACTIVE.add(core);
        } else {
            ACTIVE.remove(core);
        }
    }

    public static synchronized void remove(SkyHarvesterCore core) {
        if (core != null) {
            ACTIVE.remove(core);
        }
    }

    public static synchronized double share(SkyHarvesterCore self, double ownRaw, int range) {
        if (self == null || range <= 0 || ownRaw <= 0.0D) {
            return 1.0D;
        }
        Object key = self.worldKey();
        int limit = range; // single harvester reach is 0, like GreatHarvester.reach(1)
        List<Double> rates = new ArrayList<Double>();
        List<Long> positions = new ArrayList<Long>();
        for (SkyHarvesterCore other : ACTIVE) {
            if (other == self || other == null) {
                continue;
            }
            if (key != null ? !key.equals(other.worldKey()) : other.worldKey() != null) {
                continue;
            }
            long dx = other.x() - self.x();
            long dy = other.y() - self.y();
            long dz = other.z() - self.z();
            if (dx * dx + dy * dy + dz * dz > (long) limit * limit) {
                continue;
            }
            double raw = other.photonRaw();
            if (raw > 0.0D) {
                rates.add(raw);
                positions.add(other.packedPos());
            }
        }
        double[] rateArray = new double[rates.size()];
        long[] positionArray = new long[positions.size()];
        for (int i = 0; i < rateArray.length; i++) {
            rateArray[i] = rates.get(i);
            positionArray[i] = positions.get(i);
        }
        return Photons.share(ownRaw, self.packedPos(), rateArray, positionArray);
    }

    public static synchronized void clear() {
        ACTIVE.clear();
    }

    public static synchronized int activeCount() {
        return ACTIVE.size();
    }
}
