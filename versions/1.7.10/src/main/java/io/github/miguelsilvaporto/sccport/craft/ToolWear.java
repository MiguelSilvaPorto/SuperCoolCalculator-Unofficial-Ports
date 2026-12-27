package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Wear blocks of a concrete tool stack inside one planning search. The container callback is
 * simulated once per distinct starting stack, in blocks of {@link #BLOCK} uses, and cached.
 * Moving a tool forward by N uses then costs at most one block simulation instead of N container
 * calls. The cache is local to one search and is never shared between planning requests.
 */
final class ToolWear {

    static final long UNKNOWN = -1L;
    static final long UNLIMITED = Long.MAX_VALUE;
    static final long BLOCK = 32L;

    static final class Advance {

        final ItemStack state;
        final long used;
        final boolean broken;
        final boolean unknown;

        private Advance(ItemStack state, long used, boolean broken, boolean unknown) {
            this.state = state;
            this.used = used;
            this.broken = broken;
            this.unknown = unknown;
        }
    }

    private final Map<Key, Track> tracks = new HashMap<Key, Track>();

    long remainingUses(ItemStack stack, ToolKind kind) {
        if (kind == null || !ToolLogic.isValid(stack)) {
            return UNKNOWN;
        }
        if (kind.getMode() == ToolKind.WearMode.REUSABLE) {
            return UNLIMITED;
        }
        if (kind.getMode() == ToolKind.WearMode.ONE_USE) {
            return 1L;
        }
        return track(stack, kind).remaining();
    }

    Advance advance(ItemStack stack, ToolKind kind, long uses) {
        if (uses <= 0L) {
            return new Advance(ToolLogic.copySingle(stack), 0L, false, false);
        }
        if (kind == null || !ToolLogic.isValid(stack)) {
            return new Advance(null, 0L, true, false);
        }
        if (kind.getMode() == ToolKind.WearMode.REUSABLE) {
            return new Advance(ToolLogic.copySingle(stack), uses, false, false);
        }
        if (kind.getMode() == ToolKind.WearMode.ONE_USE) {
            return new Advance(null, 1L, true, false);
        }
        Track track = track(stack, kind);
        long remaining = track.remaining();
        if (remaining == UNKNOWN) {
            return new Advance(null, 0L, false, true);
        }
        if (uses < remaining) {
            return new Advance(track.stateAt(uses), uses, false, false);
        }
        return new Advance(null, remaining, true, false);
    }

    private Track track(ItemStack stack, ToolKind kind) {
        Key key = new Key(kind, ItemKey.of(stack));
        Track track = tracks.get(key);
        if (track == null) {
            track = new Track(ToolLogic.copySingle(stack), kind);
            tracks.put(key, track);
        }
        return track;
    }

    private static final class Key {

        final ToolKind kind;
        final ItemKey stack;

        Key(ToolKind kind, ItemKey stack) {
            this.kind = kind;
            this.stack = stack;
        }

        @Override
        public int hashCode() {
            return 31 * kind.hashCode() + (stack == null ? 0 : stack.hashCode());
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof Key)) {
                return false;
            }
            Key other = (Key) obj;
            return kind.equals(other.kind) && (stack == null ? other.stack == null : stack.equals(other.stack));
        }
    }

    private static final class Track {

        final ToolKind kind;
        final List<ItemStack> checkpoints = new ArrayList<ItemStack>();
        ItemStack current;
        long simulated;
        long lifespan = -2L;

        Track(ItemStack start, ToolKind kind) {
            this.kind = kind;
            this.current = start;
            this.checkpoints.add(start.copy());
        }

        void simulateUntil(long targetUses) {
            while (lifespan == -2L && simulated < targetUses) {
                if (simulated >= ToolLogic.MAX_WEAR_COMPARE_USES) {
                    lifespan = UNKNOWN;
                    return;
                }
                ItemStack next = ToolLogic.useTool(current, kind);
                simulated++;
                if (next == null) {
                    lifespan = simulated;
                    current = null;
                    return;
                }
                current = next;
                if (simulated % BLOCK == 0L) {
                    checkpoints.add(current.copy());
                }
            }
        }

        long remaining() {
            if (lifespan == -2L) {
                simulateUntil(Long.MAX_VALUE);
            }
            return lifespan == UNKNOWN ? UNKNOWN : lifespan;
        }

        ItemStack stateAt(long uses) {
            simulateUntil(uses);
            int checkpoint = (int) (uses / BLOCK);
            long base = (long) checkpoint * BLOCK;
            ItemStack state = checkpoints.get(checkpoint)
                .copy();
            for (long i = base; i < uses; i++) {
                ItemStack next = ToolLogic.useTool(state, kind);
                if (next == null) {
                    return null;
                }
                state = next;
            }
            return state;
        }
    }
}
