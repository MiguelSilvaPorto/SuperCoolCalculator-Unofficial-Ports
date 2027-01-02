package io.github.miguelsilvaporto.sccport.order;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.craft.AvailabilityChecker;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * What was worked out about the recipes of a network, for the next time a terminal opens or the network is read anew.
 * The answers themselves are checked against the stock and the machines by {@link AvailabilityChecker.Cache}.
 */
final class AvailabilityMemory {

    private static final int MOST = 8;
    /** An older list is not shown before it is worked out again. */
    private static final long SHOWN_NANOS = 120_000_000_000L;

    static final class Known {

        final AvailabilityChecker.Cache answers;
        final Set<ItemKey> shown;
        private final long when;

        Known(AvailabilityChecker.Cache answers, Set<ItemKey> shown, long when) {
            this.answers = answers;
            this.shown = shown;
            this.when = when;
        }
    }

    private final Map<String, Known> networks = new LinkedHashMap<String, Known>(16, 0.75F, true) {

        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Known> eldest) {
            return size() > MOST;
        }
    };

    /** The same for every reading of one network: its world and its controller, or else its lowest block. */
    static String nameOf(World world, NetworkView view) {
        String dimension = world == null || world.provider == null ? "0:"
            : world.provider.dimensionId + ":";
        TileEntity controller = SccSecurity.firstController(view);
        if (controller != null) {
            return dimension + "c" + controller.xCoord + "," + controller.yCoord + "," + controller.zCoord;
        }
        NetworkView.Site lowest = null;
        for (NetworkView.Site site : view.sites()) {
            if (lowest == null || before(site, lowest)) {
                lowest = site;
            }
        }
        return dimension + lowest;
    }

    private static boolean before(NetworkView.Site a, NetworkView.Site b) {
        int order = Integer.compare(a.y(), b.y());
        order = order != 0 ? order : Integer.compare(a.x(), b.x());
        return (order != 0 ? order : Integer.compare(a.z(), b.z())) < 0;
    }

    void keep(String name, AvailabilityChecker.Cache answers, Set<ItemKey> shown, long now) {
        networks.put(name, new Known(answers, shown, now));
    }

    Known recall(String name, long now) {
        Known known = networks.get(name);
        return known == null || now - known.when <= SHOWN_NANOS ? known : new Known(known.answers, null, known.when);
    }

    void clear() {
        networks.clear();
    }
}
