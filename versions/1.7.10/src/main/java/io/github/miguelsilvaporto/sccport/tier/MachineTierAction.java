package io.github.miguelsilvaporto.sccport.tier;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.controller.ControllerStorage;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Server-side action for the per-machine upgrade tab: computes missing stones and consumes them
 * from network storage when an upgrade is applied in place.
 */
public final class MachineTierAction {

    public enum Result {
        OK,
        MISSING,
        WRONG_TIER,
        NO_TARGET
    }

    private MachineTierAction() {}

    public static Map<Item, Integer> stonesFor(SccTier now, SccTier target, int multiplier) {
        if (now == null || target == null || target.ordinal() <= now.ordinal()) {
            return Collections.emptyMap();
        }
        return TierUpgrades.stones(now, target, Math.max(1, multiplier));
    }

    /**
     * Try to consume the stones needed to upgrade {@code now -> target} from storage. On success
     * the stones are removed and {@link Result#OK} is returned. On failure no stones are removed.
     */
    public static Result consumeStones(SccTier now, SccTier target, int multiplier, ControllerStorage storage) {
        if (now == null || target == null || target.ordinal() <= now.ordinal()) {
            return Result.NO_TARGET;
        }
        Map<Item, Integer> stones = stonesFor(now, target, multiplier);
        if (stones.isEmpty()) {
            return Result.NO_TARGET;
        }
        // Check first.
        for (Map.Entry<Item, Integer> entry : stones.entrySet()) {
            ItemKey key = ItemKey.of(new ItemStack(entry.getKey(), 1, 0));
            long need = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (need <= 0L) {
                continue;
            }
            if (storage == null || storage.count(key) < need) {
                return Result.MISSING;
            }
        }
        // Consume. If a take fails mid-way (should not happen after check), give back.
        Map<ItemKey, Long> taken = new LinkedHashMap<ItemKey, Long>();
        for (Map.Entry<Item, Integer> entry : stones.entrySet()) {
            ItemKey key = ItemKey.of(new ItemStack(entry.getKey(), 1, 0));
            long need = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (need <= 0L) {
                continue;
            }
            if (!storage.take(key, need)) {
                // rollback
                for (Map.Entry<ItemKey, Long> back : taken.entrySet()) {
                    storage.give(
                        back.getKey(),
                        back.getValue()
                            .longValue());
                }
                return Result.MISSING;
            }
            taken.put(key, Long.valueOf(need));
        }
        return Result.OK;
    }
}
