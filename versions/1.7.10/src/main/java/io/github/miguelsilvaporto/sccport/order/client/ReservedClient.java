package io.github.miguelsilvaporto.sccport.order.client;

import java.util.Collections;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** What running orders keep back in the network of the open terminal. */
public final class ReservedClient {

    private static volatile Map<ItemKey, Long> amounts = Collections.emptyMap();
    private static volatile int x;
    private static volatile int y;
    private static volatile int z;

    private ReservedClient() {}

    public static void accept(int terminalX, int terminalY, int terminalZ, Map<ItemKey, Long> reserved) {
        amounts = Collections.emptyMap();
        x = terminalX;
        y = terminalY;
        z = terminalZ;
        amounts = reserved;
    }

    public static long amount(int terminalX, int terminalY, int terminalZ, ItemKey key) {
        Long amount = terminalX == x && terminalY == y && terminalZ == z ? amounts.get(key) : null;
        return amount == null ? 0L : amount.longValue();
    }
}
