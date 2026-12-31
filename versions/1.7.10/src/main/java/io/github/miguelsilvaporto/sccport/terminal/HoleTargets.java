/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Lookup registry of the black hole on a network. The Stellar Cradle (its own task) registers
 * the finder; without one the terminal dialog reports that there is no active black hole and
 * never destroys anything.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Finds the black hole that belongs to a network, if any mod part registered one. */
public final class HoleTargets {

    /** Implemented by the part that owns a black hole (the Stellar Cradle). */
    public interface Finder {

        HoleTarget find(World world, NetworkView view);
    }

    private static final List<Finder> FINDERS = new ArrayList<Finder>();

    private HoleTargets() {}

    public static synchronized void register(Finder finder) {
        if (finder != null && !FINDERS.contains(finder)) {
            FINDERS.add(finder);
        }
    }

    public static synchronized void clear() {
        FINDERS.clear();
    }

    /** First black hole found on the network, or null. */
    public static HoleTarget find(World world, NetworkView view) {
        if (world == null || view == null) {
            return null;
        }
        Finder[] copy;
        synchronized (HoleTargets.class) {
            copy = FINDERS.toArray(new Finder[FINDERS.size()]);
        }
        for (Finder finder : copy) {
            HoleTarget target;
            try {
                target = finder.find(world, view);
            } catch (RuntimeException ignored) {
                target = null;
            }
            if (target != null) {
                return target;
            }
        }
        return null;
    }
}
